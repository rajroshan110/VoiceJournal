package dev.voicejournal.ui.journal

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.data.backup.ImportManager
import dev.voicejournal.data.backup.v1.BackupDeserializer
import dev.voicejournal.data.backup.v1.BackupSerializer
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.entity.JournalEntryEntity
import dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.repository.JournalRepository
import dev.voicejournal.domain.usecase.DeleteEntryUseCase
import dev.voicejournal.domain.usecase.ExtractUnifiedTagsUseCase
import dev.voicejournal.domain.usecase.GetAllEntriesUseCase
import dev.voicejournal.domain.usecase.GetAllTagsUseCase
import dev.voicejournal.ui.journal.components.JournalReorderState
import dev.voicejournal.ui.journal.components.SortOption
import dev.voicejournal.ui.journal.components.clampSectionBounds
import dev.voicejournal.ui.journal.components.computeEdgeScrollSpeed
import dev.voicejournal.ui.journal.components.moveEntryWithinSection
import dev.voicejournal.ui.journal.components.resolveFinalSectionIndex
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import org.junit.Assert.assertNull
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class JournalManualSortTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var entriesFlow: MutableStateFlow<List<JournalEntry>>
    private lateinit var userPreferencesManager: UserPreferencesManager
    private lateinit var journalRepository: JournalRepository
    private lateinit var viewModel: JournalViewModel

    private fun entry(
        id: Long,
        createdAt: Long = id * 1000L,
        updatedAt: Long = id * 1000L,
        isPinned: Boolean = false,
        manualOrder: Long? = null,
        title: String? = "Note $id"
    ) = JournalEntry(
        id = id,
        createdAt = createdAt,
        updatedAt = updatedAt,
        title = title,
        isPinned = isPinned,
        manualOrder = manualOrder
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        entriesFlow = MutableStateFlow(emptyList())
        val mockContext = mockk<Context>(relaxed = true) {
            every { filesDir } returns File("/tmp/mock_files_dir")
            every { cacheDir } returns File("/tmp/mock_cache_dir")
        }
        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true) {
            every { playbackState } returns MutableStateFlow<PlayerState>(PlayerState.Idle)
        }
        userPreferencesManager = mockk(relaxed = true) {
            every { timeFormat } returns flowOf(TimeFormat.SYSTEM_DEFAULT)
            every { isFolderEnabledState } returns MutableStateFlow(true)
            every { isNotesOrganisationEnabledState } returns MutableStateFlow(true)
            every { isTopicsEnabledState } returns MutableStateFlow(true)
            every { isPeopleEnabledState } returns MutableStateFlow(true)
            every { isMoodEnabledState } returns MutableStateFlow(true)
            every { isFolderEnabled } returns flowOf(true)
            every { isNotesOrganisationEnabled } returns flowOf(true)
            every { isTopicsEnabled } returns flowOf(true)
            every { isPeopleEnabled } returns flowOf(true)
            every { isMoodEnabled } returns flowOf(true)
            every { journalFeedStyle } returns flowOf(JournalFeedStyle.EDITORIAL)
            every { sortOption } returns flowOf(SortOption.MODIFIED_DESC)
        }
        val getAllEntriesUseCase = mockk<GetAllEntriesUseCase>(relaxed = true) {
            every { this@mockk.invoke() } returns entriesFlow
        }
        val getAllTagsUseCase = mockk<GetAllTagsUseCase>(relaxed = true) {
            every { this@mockk.invoke() } returns flowOf(emptyList())
        }
        val deleteEntryUseCase = mockk<DeleteEntryUseCase>(relaxed = true)
        journalRepository = mockk(relaxed = true)
        val importManager = mockk<ImportManager>(relaxed = true)

        viewModel = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = getAllEntriesUseCase,
            getAllTagsUseCase = getAllTagsUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            extractUnifiedTagsUseCase = ExtractUnifiedTagsUseCase(),
            journalRepository = journalRepository,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = userPreferencesManager,
            importManager = importManager,
            defaultDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sortEntries_manualPlacesPinnedFirstNullsAtTopAndOrdersAscending() {
        val entries = listOf(
            entry(id = 1, createdAt = 100L, isPinned = false, manualOrder = 2L),
            entry(id = 2, createdAt = 200L, isPinned = false, manualOrder = 0L),
            entry(id = 3, createdAt = 300L, isPinned = false, manualOrder = null),
            entry(id = 4, createdAt = 400L, isPinned = false, manualOrder = null),
            entry(id = 5, createdAt = 150L, isPinned = true, manualOrder = 1L),
            entry(id = 6, createdAt = 120L, isPinned = true, manualOrder = 0L),
            entry(id = 7, createdAt = 500L, isPinned = true, manualOrder = null)
        )

        val sorted = sortEntries(entries, SortOption.MANUAL).map { it.id }

        // Pinned: null(7), 0(6), 1(5)
        // All: null newest-first(4, 3), 0(2), 2(1)
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L, 2L, 1L), sorted)
    }

    @Test
    fun buildSectionOrderMap_assignsIndependentSequentialRanksPerSection() {
        val entries = listOf(
            entry(id = 10, isPinned = true),
            entry(id = 20, isPinned = true),
            entry(id = 30, isPinned = false),
            entry(id = 40, isPinned = false),
            entry(id = 50, isPinned = false)
        )

        val orderMap = buildSectionOrderMap(entries)

        assertEquals(
            mapOf(10L to 0L, 20L to 1L, 30L to 0L, 40L to 1L, 50L to 2L),
            orderMap
        )
    }

    @Test
    fun moveEntryWithinSection_reordersInsideSectionAndBlocksCrossSectionMoves() {
        val p1 = entry(id = 1, isPinned = true)
        val p2 = entry(id = 2, isPinned = true)
        val a1 = entry(id = 3, isPinned = false)
        val a2 = entry(id = 4, isPinned = false)
        val list = listOf(p1, p2, a1, a2)

        val reorderedAll = moveEntryWithinSection(list, fromEntryId = 4L, toEntryId = 3L, sectionIsPinned = false)
        assertEquals(listOf(1L, 2L, 4L, 3L), reorderedAll.map { it.id })

        val crossSectionBlocked = moveEntryWithinSection(list, fromEntryId = 3L, toEntryId = 1L, sectionIsPinned = false)
        assertEquals(listOf(1L, 2L, 3L, 4L), crossSectionBlocked.map { it.id })
    }

    @Test
    fun setSortOptionManual_seedsFullListOnFirstUseEvenWhenFiltered() {
        entriesFlow.value = listOf(
            entry(id = 1, updatedAt = 100L, title = "Alpha"),
            entry(id = 2, updatedAt = 300L, title = "Beta"),
            entry(id = 3, updatedAt = 200L, title = "Alpha Two", isPinned = true)
        )
        testDispatcher.scheduler.advanceUntilIdle()

        // Apply search query hiding "Beta"
        viewModel.updateSearchQuery("Alpha")
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.setSortOption(SortOption.MANUAL)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) {
            journalRepository.updateManualOrders(
                mapOf(
                    3L to 0L, // Pinned
                    2L to 0L, // All (updatedAt 300)
                    1L to 1L  // All (updatedAt 100)
                )
            )
        }
        coVerify(exactly = 1) { userPreferencesManager.setSortOption(SortOption.MANUAL) }
    }

    @Test
    fun setSortOptionManual_doesNotOverwriteExistingManualOrder() {
        entriesFlow.value = listOf(
            entry(id = 1, manualOrder = 5L),
            entry(id = 2, manualOrder = 1L)
        )
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.setSortOption(SortOption.MANUAL)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { journalRepository.updateManualOrders(any()) }
        coVerify(exactly = 1) { userPreferencesManager.setSortOption(SortOption.MANUAL) }
    }

    @Test
    fun reorderEntriesInSection_persistsSequentialRanksForTargetSectionOnly() {
        viewModel.reorderEntriesInSection(isPinnedSection = false, orderedEntryIds = listOf(9L, 4L, 7L))
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) {
            journalRepository.updateManualOrders(mapOf(9L to 0L, 4L to 1L, 7L to 2L))
        }
    }

    @Test
    fun moveEntryByStep_clampsAtSectionBoundaries() {
        entriesFlow.value = listOf(
            entry(id = 1, isPinned = true, manualOrder = 0L),
            entry(id = 2, isPinned = true, manualOrder = 1L),
            entry(id = 3, isPinned = false, manualOrder = 0L),
            entry(id = 4, isPinned = false, manualOrder = 1L)
        )
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.setSortOption(SortOption.MANUAL)
        testDispatcher.scheduler.advanceUntilIdle()

        // Trying to move first unpinned entry up should be a no-op (cannot enter Pinned)
        viewModel.moveEntryByStep(entryId = 3L, isPinnedSection = false, delta = -1)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 0) { journalRepository.updateManualOrders(any()) }

        // Moving first unpinned entry down swaps 3 and 4
        viewModel.moveEntryByStep(entryId = 3L, isPinnedSection = false, delta = 1)
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 1) {
            journalRepository.updateManualOrders(mapOf(4L to 0L, 3L to 1L))
        }
    }

    @Test
    fun backupSerializeAndDeserialize_preservesManualOrderAndIsPinned() {
        val serializer = BackupSerializer()
        val deserializer = BackupDeserializer()

        val e1 = EntryWithTagsAndImages(
            entry = JournalEntryEntity(
                id = 1L,
                uuid = "11111111-1111-1111-1111-111111111111",
                createdAt = 1000L,
                updatedAt = 2000L,
                audioPath = "",
                audioFormat = "WAV_16KHZ",
                duration = 0L,
                isPinned = true,
                manualOrder = -2L
            ),
            tags = emptyList(),
            images = emptyList()
        )
        val e2 = EntryWithTagsAndImages(
            entry = JournalEntryEntity(
                id = 2L,
                uuid = "22222222-2222-2222-2222-222222222222",
                createdAt = 1000L,
                updatedAt = 2000L,
                audioPath = "",
                audioFormat = "WAV_16KHZ",
                duration = 0L,
                isPinned = false,
                manualOrder = null
            ),
            tags = emptyList(),
            images = emptyList()
        )

        val json = serializer.serializeEntries(listOf(e1, e2), emptyMap())
        val parsed = deserializer.parseEntries(json)

        assertEquals(2, parsed.size)
        assertEquals(true, parsed[0].extensions["is_pinned"])
        assertEquals(-2L, (parsed[0].extensions["manual_order"] as? Number)?.toLong())
        assertNull(parsed[1].extensions["manual_order"])
    }

    @Test
    fun reorderState_clearsPendingCommitWhenSectionMembershipChanges() {
        val state = JournalReorderState(
            listState = LazyListState(),
            hapticFeedback = mockk<HapticFeedback>(relaxed = true),
            edgeThresholdPx = 100f,
            baseScrollSpeedPxPerSec = 420f,
            maxScrollSpeedPxPerSec = 680f,
            handleHitSlopPx = 6f,
            onCommitOrder = { _, _ -> }
        )
        val initial = listOf(entry(id = 1), entry(id = 2), entry(id = 3))
        state.startDrag(entryId = 1L, isPinned = false, currentEntries = initial, pointerRootY = 0f)
        state.endDrag() // no change -> no pending commit
        assertNull(state.pendingCommit)

        // Simulate a concurrent membership change (entry 3 deleted while reorderState could hold preview)
        val afterDelete = listOf(entry(id = 1), entry(id = 2))
        assertEquals(listOf(1L, 2L), state.displayEntries(afterDelete).map { it.id })
    }

    @Test
    fun clampSectionBounds_preventsEmptyRangeAndStaysWithinViewport() {
        // Normal case: All section below Pinned header
        assertEquals(260f to 900f, clampSectionBounds(minTop = 260f, maxBottom = 900f, viewportStart = 0f, viewportEnd = 1000f))
        // Pinned section clamped above All header
        assertEquals(40f to 220f, clampSectionBounds(minTop = 40f, maxBottom = 220f, viewportStart = 0f, viewportEnd = 1000f))
        // Inverted/tight bounds never produce empty range
        assertEquals(500f to 500f, clampSectionBounds(minTop = 500f, maxBottom = 300f, viewportStart = 0f, viewportEnd = 1000f))
        // Out-of-viewport values clamp into [viewportStart, viewportEnd]
        assertEquals(0f to 1000f, clampSectionBounds(minTop = -50f, maxBottom = 1400f, viewportStart = 0f, viewportEnd = 1000f))
    }

    @Test
    fun resolveFinalSectionIndex_movesAccuratelyInBothDirections() {
        // Section size 5: indices 0..4
        // Moving index 4 (bottom) before index 0 (top) -> lands at 0
        assertEquals(0, resolveFinalSectionIndex(originalIndex = 4, insertBeforeIndex = 0, sectionSize = 5))
        // Moving index 0 (top) before index 5 (past bottom) -> lands at 4
        assertEquals(4, resolveFinalSectionIndex(originalIndex = 0, insertBeforeIndex = 5, sectionSize = 5))
        // Moving index 1 before index 3 -> lands at 2
        assertEquals(2, resolveFinalSectionIndex(originalIndex = 1, insertBeforeIndex = 3, sectionSize = 5))
        // Moving index 3 before index 1 -> lands at 1
        assertEquals(1, resolveFinalSectionIndex(originalIndex = 3, insertBeforeIndex = 1, sectionSize = 5))
        // Dropping before self or right after self -> unchanged
        assertEquals(2, resolveFinalSectionIndex(originalIndex = 2, insertBeforeIndex = 2, sectionSize = 5))
        assertEquals(2, resolveFinalSectionIndex(originalIndex = 2, insertBeforeIndex = 3, sectionSize = 5))
    }

    @Test
    fun coldStart_waitsForPersistedSortOptionBeforeEmittingFeed() {
        val sortFlow = MutableStateFlow<SortOption?>(null)
        val localEntriesFlow = MutableStateFlow(
            listOf(
                entry(id = 1, updatedAt = 100L, manualOrder = 0L),
                entry(id = 2, updatedAt = 500L, manualOrder = 1L)
            )
        )
        val localPrefs = mockk<UserPreferencesManager>(relaxed = true) {
            every { timeFormat } returns flowOf(TimeFormat.SYSTEM_DEFAULT)
            every { isFolderEnabledState } returns MutableStateFlow(true)
            every { isNotesOrganisationEnabledState } returns MutableStateFlow(true)
            every { isTopicsEnabledState } returns MutableStateFlow(true)
            every { isPeopleEnabledState } returns MutableStateFlow(true)
            every { isMoodEnabledState } returns MutableStateFlow(true)
            every { isFolderEnabled } returns flowOf(true)
            every { isNotesOrganisationEnabled } returns flowOf(true)
            every { isTopicsEnabled } returns flowOf(true)
            every { isPeopleEnabled } returns flowOf(true)
            every { isMoodEnabled } returns flowOf(true)
            every { journalFeedStyle } returns flowOf(JournalFeedStyle.EDITORIAL)
            every { sortOption } returns kotlinx.coroutines.flow.flow {
                val value = sortFlow.first { it != null }!!
                emit(value)
            }
        }
        val localVm = JournalViewModel(
            context = mockk(relaxed = true) {
                every { filesDir } returns File("/tmp/mock_files_dir")
                every { cacheDir } returns File("/tmp/mock_cache_dir")
            },
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = mockk(relaxed = true) { every { this@mockk.invoke() } returns localEntriesFlow },
            getAllTagsUseCase = mockk(relaxed = true) { every { this@mockk.invoke() } returns flowOf(emptyList()) },
            deleteEntryUseCase = mockk(relaxed = true),
            extractUnifiedTagsUseCase = ExtractUnifiedTagsUseCase(),
            journalRepository = mockk(relaxed = true),
            audioPlayerManager = mockk(relaxed = true) {
                every { playbackState } returns MutableStateFlow<PlayerState>(PlayerState.Idle)
            },
            userPreferencesManager = localPrefs,
            importManager = mockk(relaxed = true),
            defaultDispatcher = testDispatcher
        )

        // Room already emitted entries, but DataStore has NOT emitted yet -> must stay Loading (not MODIFIED_DESC!)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(FeedState.Loading, localVm.uiState.value.feedState)

        // Now DataStore emits MANUAL -> renders directly in MANUAL order ([1, 2], NOT [2, 1])
        sortFlow.value = SortOption.MANUAL
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(SortOption.MANUAL, localVm.uiState.value.sortOption)
        assertEquals(listOf(1L, 2L), localVm.uiState.value.entries.map { it.id })
    }

    @Test
    fun computeEdgeScrollSpeed_rampsSmoothlyAndCapsAtMaxSpeed() {
        val base = 680f
        val max = 1150f
        assertEquals(0f, computeEdgeScrollSpeed(0f, base, max), 0.01f)
        // Halfway into edge zone: linear ease = 0.5 * 680 = 340
        assertEquals(340f, computeEdgeScrollSpeed(0.5f, base, max), 0.01f)
        // Right at viewport edge: base speed
        assertEquals(base, computeEdgeScrollSpeed(1f, base, max), 0.01f)
        // Over header/bottom bar: capped at maxSpeed
        assertEquals(max, computeEdgeScrollSpeed(1.5f, base, max), 0.01f)
        assertEquals(max, computeEdgeScrollSpeed(3.0f, base, max), 0.01f)
    }
}
