package dev.voicejournal.ui.journal

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.data.backup.ImportManager
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.repository.JournalRepository
import dev.voicejournal.domain.usecase.DeleteEntryUseCase
import dev.voicejournal.domain.usecase.ExtractUnifiedTagsUseCase
import dev.voicejournal.domain.usecase.GetAllEntriesUseCase
import dev.voicejournal.domain.usecase.GetAllTagsUseCase
import dev.voicejournal.ui.journal.components.SortOption
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModelFilterTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var mockContext: Context
    private lateinit var audioPlayerManager: AudioPlayerManager
    private lateinit var userPreferencesManager: UserPreferencesManager
    private lateinit var getAllEntriesUseCase: GetAllEntriesUseCase
    private lateinit var getAllTagsUseCase: GetAllTagsUseCase
    private lateinit var deleteEntryUseCase: DeleteEntryUseCase
    private lateinit var extractUnifiedTagsUseCase: ExtractUnifiedTagsUseCase
    private lateinit var journalRepository: JournalRepository
    private lateinit var importManager: ImportManager
    private lateinit var viewModel: JournalViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockContext = mockk(relaxed = true) {
            every { filesDir } returns File("/tmp/mock_files_dir")
            every { cacheDir } returns File("/tmp/mock_cache_dir")
        }
        audioPlayerManager = mockk(relaxed = true) {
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
        getAllEntriesUseCase = mockk(relaxed = true) {
            every { this@mockk.invoke() } returns flowOf(emptyList())
        }
        getAllTagsUseCase = mockk(relaxed = true) {
            every { this@mockk.invoke() } returns flowOf(emptyList())
        }
        deleteEntryUseCase = mockk(relaxed = true)
        extractUnifiedTagsUseCase = ExtractUnifiedTagsUseCase()
        journalRepository = mockk(relaxed = true)
        importManager = mockk(relaxed = true)

        viewModel = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = getAllEntriesUseCase,
            getAllTagsUseCase = getAllTagsUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            extractUnifiedTagsUseCase = extractUnifiedTagsUseCase,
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
    fun testToggleTagFilterCaseInsensitive() {
        testDispatcher.scheduler.advanceUntilIdle()

        // Toggle "#Songs" (adds "Songs")
        viewModel.toggleTagFilter("#Songs")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(setOf("Songs"), viewModel.uiState.value.filterState.selectedTags)

        // Toggle "songs" (case-insensitive match, removes "Songs")
        viewModel.toggleTagFilter("songs")
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.filterState.selectedTags.isEmpty())

        // Toggle "ideas" (adds "ideas")
        viewModel.toggleTagFilter("ideas")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(setOf("ideas"), viewModel.uiState.value.filterState.selectedTags)

        // Toggle "#IDEAS" (case-insensitive match, removes "ideas")
        viewModel.toggleTagFilter("#IDEAS")
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.filterState.selectedTags.isEmpty())
    }

    @Test
    fun testTogglePersonFilterCaseInsensitive() {
        testDispatcher.scheduler.advanceUntilIdle()

        // Toggle "@Bob" (adds "Bob")
        viewModel.togglePersonFilter("@Bob")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(setOf("Bob"), viewModel.uiState.value.filterState.selectedPeople)

        // Toggle "bob" (case-insensitive match, removes "Bob")
        viewModel.togglePersonFilter("bob")
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.filterState.selectedPeople.isEmpty())
    }

    @Test
    fun testClearAllFiltersResetsSearchAndFilters() {
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.toggleTagFilter("music")
        viewModel.togglePersonFilter("alice")
        viewModel.updateSearchQuery("test query")
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.clearAllFilters()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.filterState.selectedTags.isEmpty())
        assertTrue(viewModel.uiState.value.filterState.selectedPeople.isEmpty())
        assertEquals("", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun testPlainTextSearchDoesNotMatchHtmlTagsOrAttributes() {
        val htmlEntry = JournalEntry(
            id = 42L,
            title = "Morning reflection",
            userText = "<p style=\"text-align:center\"><b>Grateful</b> for <a href=\"https://hidden-link.example\">sunshine</a></p>"
        )
        val entriesFlow = MutableStateFlow(listOf(htmlEntry))
        every { getAllEntriesUseCase.invoke() } returns entriesFlow

        val vm = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = getAllEntriesUseCase,
            getAllTagsUseCase = getAllTagsUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            extractUnifiedTagsUseCase = extractUnifiedTagsUseCase,
            journalRepository = journalRepository,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = userPreferencesManager,
            importManager = importManager,
            defaultDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        testDispatcher.scheduler.advanceUntilIdle()

        // Visible plain text matches
        vm.updateSearchQuery("Grateful")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.uiState.value.entries.size)

        vm.updateSearchQuery("sunshine")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, vm.uiState.value.entries.size)

        // HTML tags and href/style attributes must NOT match
        for (htmlToken in listOf("<b>", "href", "hidden-link.example", "text-align", "</b>")) {
            vm.updateSearchQuery(htmlToken)
            testDispatcher.scheduler.advanceUntilIdle()
            assertFalse("Query '$htmlToken' should not match HTML markup", vm.uiState.value.entries.isNotEmpty())
            assertTrue(vm.uiState.value.feedState is FeedState.EmptyFiltered)
        }
    }

    @Test
    fun testPinnedEntriesAlwaysStayAtTopAcrossSortOptions() {
        val olderPinned = JournalEntry(id = 1L, createdAt = 100L, updatedAt = 100L, title = "Old Pinned", isPinned = true)
        val newerUnpinned = JournalEntry(id = 2L, createdAt = 300L, updatedAt = 300L, title = "New Unpinned", isPinned = false)
        val middlePinned = JournalEntry(id = 3L, createdAt = 200L, updatedAt = 200L, title = "Mid Pinned", isPinned = true)
        every { getAllEntriesUseCase.invoke() } returns MutableStateFlow(listOf(olderPinned, newerUnpinned, middlePinned))

        val vm = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = getAllEntriesUseCase,
            getAllTagsUseCase = getAllTagsUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            extractUnifiedTagsUseCase = extractUnifiedTagsUseCase,
            journalRepository = journalRepository,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = userPreferencesManager,
            importManager = importManager,
            defaultDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        testDispatcher.scheduler.advanceUntilIdle()

        // Default MODIFIED_DESC: pinned sorted desc first, then unpinned
        assertEquals(listOf(3L, 1L, 2L), vm.uiState.value.entries.map { it.id })

        // CREATED_ASC: pinned sorted asc first, then unpinned
        vm.setSortOption(SortOption.CREATED_ASC)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(1L, 3L, 2L), vm.uiState.value.entries.map { it.id })
    }

    @Test
    fun testTogglePinSelectedEntriesPinsMixedAndUnpinsAllPinned() {
        val pinned = JournalEntry(id = 1L, title = "Pinned", isPinned = true)
        val unpinned = JournalEntry(id = 2L, title = "Unpinned", isPinned = false)
        every { getAllEntriesUseCase.invoke() } returns MutableStateFlow(listOf(pinned, unpinned))

        val vm = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = getAllEntriesUseCase,
            getAllTagsUseCase = getAllTagsUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            extractUnifiedTagsUseCase = extractUnifiedTagsUseCase,
            journalRepository = journalRepository,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = userPreferencesManager,
            importManager = importManager,
            defaultDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        testDispatcher.scheduler.advanceUntilIdle()

        // Mixed selection (1 pinned, 1 unpinned) -> should pin all and clear selection
        vm.toggleEntrySelection(1L)
        vm.toggleEntrySelection(2L)
        vm.togglePinSelectedEntries()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { journalRepository.setPinnedEntries(match { it.toSet() == setOf(1L, 2L) }, true) }
        assertFalse(vm.selectionState.value.isSelectionMode)

        // All-pinned selection -> should unpin and clear selection
        vm.toggleEntrySelection(1L)
        vm.togglePinSelectedEntries()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { journalRepository.setPinnedEntries(listOf(1L), false) }
        assertFalse(vm.selectionState.value.isSelectionMode)
    }

    @Test
    fun testDurationAndTitleSortOptionsKeepPinnedAtTop() {
        val shortUnpinned = JournalEntry(id = 1L, createdAt = 100L, updatedAt = 100L, title = "Beta", duration = 5_000L, isPinned = false)
        val longUnpinned = JournalEntry(id = 2L, createdAt = 200L, updatedAt = 200L, title = "Alpha", duration = 30_000L, isPinned = false)
        val textOnlyUnpinned = JournalEntry(id = 3L, createdAt = 300L, updatedAt = 300L, title = null, userText = "Gamma note", duration = 0L, isPinned = false)
        val pinnedShort = JournalEntry(id = 4L, createdAt = 50L, updatedAt = 50L, title = "Zulu", duration = 2_000L, isPinned = true)
        every { getAllEntriesUseCase.invoke() } returns MutableStateFlow(listOf(shortUnpinned, longUnpinned, textOnlyUnpinned, pinnedShort))

        val vm = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = getAllEntriesUseCase,
            getAllTagsUseCase = getAllTagsUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            extractUnifiedTagsUseCase = extractUnifiedTagsUseCase,
            journalRepository = journalRepository,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = userPreferencesManager,
            importManager = importManager,
            defaultDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.setSortOption(SortOption.DURATION_DESC)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(4L, 2L, 1L, 3L), vm.uiState.value.entries.map { it.id })

        vm.setSortOption(SortOption.DURATION_ASC)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(4L, 1L, 2L, 3L), vm.uiState.value.entries.map { it.id })

        vm.setSortOption(SortOption.TITLE_ASC)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(4L, 2L, 1L, 3L), vm.uiState.value.entries.map { it.id })

        vm.setSortOption(SortOption.TITLE_DESC)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(4L, 3L, 1L, 2L), vm.uiState.value.entries.map { it.id })
    }
}
