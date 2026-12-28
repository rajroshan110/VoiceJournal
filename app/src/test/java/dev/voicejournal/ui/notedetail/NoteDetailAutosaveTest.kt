package dev.voicejournal.ui.notedetail

import android.content.Context
import android.util.Log
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.EntryImage
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.usecase.DeleteEntryUseCase
import dev.voicejournal.domain.usecase.GenerateTranscriptUseCase
import dev.voicejournal.domain.usecase.GetEntryByIdUseCase
import dev.voicejournal.domain.usecase.SaveEntryUseCase
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class NoteDetailAutosaveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var mockContext: Context
    private lateinit var filesDir: File
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0

        filesDir = tempFolder.newFolder("files")
        cacheDir = tempFolder.newFolder("cache")
        mockContext = mockk(relaxed = true)
        every { mockContext.filesDir } returns filesDir
        every { mockContext.cacheDir } returns cacheDir
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun createViewModel(
        getEntryByIdUseCase: GetEntryByIdUseCase = mockk(relaxed = true),
        saveEntryUseCase: SaveEntryUseCase = mockk(relaxed = true),
        deleteEntryUseCase: DeleteEntryUseCase = mockk(relaxed = true)
    ): NoteDetailViewModel {
        val prefs = mockk<UserPreferencesManager>(relaxed = true)
        every { prefs.timeFormat } returns flowOf(TimeFormat.SYSTEM_DEFAULT)
        every { prefs.audioFormat } returns flowOf(AudioFormat.WAV_16KHZ)
        every { prefs.isFolderEnabledState } returns MutableStateFlow(true)
        every { prefs.isTopicsEnabledState } returns MutableStateFlow(true)
        every { prefs.isPeopleEnabledState } returns MutableStateFlow(true)
        every { prefs.isMoodEnabledState } returns MutableStateFlow(true)
        every { prefs.isMarkdownEnabled } returns flowOf(true)
        every { prefs.isSpeechToTextEnabled } returns flowOf(true)
        every { prefs.isInternetAccessEnabled } returns flowOf(true)
        every { prefs.isFolderEnabled } returns flowOf(true)
        every { prefs.isTopicsEnabled } returns flowOf(true)
        every { prefs.isPeopleEnabled } returns flowOf(true)
        every { prefs.isMoodEnabled } returns flowOf(true)

        val recorder = mockk<AudioRecorderManager>(relaxed = true)
        every { recorder.state } returns MutableStateFlow(RecordingState.Idle)
        every { recorder.externalStopRequests } returns MutableSharedFlow()

        val player = mockk<AudioPlayerManager>(relaxed = true)
        every { player.playbackState } returns MutableStateFlow(PlayerState.Idle)
        every { player.playbackSpeed } returns MutableStateFlow(1.0f)

        val stt = mockk<SpeechToTextEngine>(relaxed = true)
        every { stt.selectedModel } returns MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
        every { stt.downloadedModels } returns MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
        every { stt.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)
        every { stt.downloadedIndicVariants } returns MutableStateFlow(emptySet())
        every { stt.isModelDownloaded } returns MutableStateFlow(true)
        every { stt.downloadProgress } returns MutableStateFlow(null)

        val generateTranscriptUseCase = mockk<GenerateTranscriptUseCase>(relaxed = true)
        every { generateTranscriptUseCase.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)

        return NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = getEntryByIdUseCase,
            saveEntryUseCase = saveEntryUseCase,
            deleteEntryUseCase = deleteEntryUseCase,
            getAllTagsUseCase = mockk(relaxed = true),
            audioRecorderManager = recorder,
            audioPlayerManager = player,
            userPreferencesManager = prefs,
            speechToTextEngine = stt,
            generateTranscriptUseCase = generateTranscriptUseCase,
            ioDispatcher = testDispatcher
        )
    }

    @Test
    fun `typing in new note debounces autosave and creates single entry then updates`() = runTest(testDispatcher) {
        val savedEntries = mutableListOf<JournalEntry>()
        val saveUseCase = mockk<SaveEntryUseCase>()
        coEvery { saveUseCase.invoke(any()) } coAnswers {
            val e = firstArg<JournalEntry>()
            savedEntries.add(e)
            if (e.id == 0L) 77L else e.id
        }

        val vm = createViewModel(saveEntryUseCase = saveUseCase)
        vm.resetNewEntryState()
        advanceUntilIdle()

        vm.setTitleText("A")
        vm.setTitleText("AB")
        advanceTimeBy(300L)
        assertEquals(0, savedEntries.size) // Still inside 500ms debounce window

        advanceTimeBy(250L)
        advanceUntilIdle()
        assertEquals(1, savedEntries.size)
        assertEquals(0L, savedEntries[0].id)
        assertEquals(77L, vm.uiState.value.entryId)
        val assignedUuid = savedEntries[0].uuid

        vm.setTitleText("ABC")
        advanceTimeBy(600L)
        advanceUntilIdle()
        assertEquals(2, savedEntries.size)
        assertEquals(77L, savedEntries[1].id) // Updated same row, no duplicate insert!
        assertEquals(assignedUuid, savedEntries[1].uuid) // UUID preserved!
    }

    @Test
    fun `loadEntry is one-shot and ignores later Room emissions`() = runTest(testDispatcher) {
        val entryFlow = MutableSharedFlow<JournalEntry?>(replay = 1)
        val original = JournalEntry(id = 12L, uuid = "uuid-12", title = "Original", userText = "Body")
        entryFlow.emit(original)

        val getUseCase = mockk<GetEntryByIdUseCase>()
        every { getUseCase.invoke(12L) } returns entryFlow

        val vm = createViewModel(getEntryByIdUseCase = getUseCase)
        vm.loadEntry(12L)
        advanceUntilIdle()

        assertEquals("Original", vm.uiState.value.titleText)
        vm.setTitleText("Edited locally")

        // Simulate a stale Room emission while user is actively editing
        entryFlow.emit(original.copy(title = "Stale DB Value"))
        advanceUntilIdle()

        assertEquals("Edited locally", vm.uiState.value.titleText)
    }

    @Test
    fun `toggleDraftStatus flips isDraft immediately and preserves uuid`() = runTest(testDispatcher) {
        val savedSlot = slot<JournalEntry>()
        val saveUseCase = mockk<SaveEntryUseCase>()
        coEvery { saveUseCase.invoke(capture(savedSlot)) } returns 5L

        val entry = JournalEntry(id = 5L, uuid = "fixed-uuid-5", title = "Hello", isDraft = false)
        val getUseCase = mockk<GetEntryByIdUseCase>()
        every { getUseCase.invoke(5L) } returns flowOf(entry)

        val vm = createViewModel(getEntryByIdUseCase = getUseCase, saveEntryUseCase = saveUseCase)
        vm.loadEntry(5L)
        advanceUntilIdle()

        var feedback = ""
        vm.toggleDraftStatus { feedback = it }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isDraft)
        assertTrue(savedSlot.captured.isDraft)
        assertEquals("fixed-uuid-5", savedSlot.captured.uuid)
        assertEquals("Moved to Drafts", feedback)

        vm.toggleDraftStatus { feedback = it }
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isDraft)
        assertFalse(savedSlot.captured.isDraft)
        assertEquals("fixed-uuid-5", savedSlot.captured.uuid)
        assertEquals("Published to Journal", feedback)
    }

    @Test
    fun `removing image defers file deletion and undo restores file cleanly`() = runTest(testDispatcher) {
        val imagesDir = File(filesDir, "images").apply { mkdirs() }
        val imgFile = File(imagesDir, "photo.jpg").apply { writeBytes(ByteArray(64) { 1 }) }

        val saveUseCase = mockk<SaveEntryUseCase>()
        coEvery { saveUseCase.invoke(any()) } returns 9L

        val entry = JournalEntry(
            id = 9L,
            uuid = "uuid-9",
            title = "With Photo",
            images = listOf(EntryImage(id = 1L, entryId = 9L, imagePath = imgFile.absolutePath, displayOrder = 0))
        )
        val getUseCase = mockk<GetEntryByIdUseCase>()
        every { getUseCase.invoke(9L) } returns flowOf(entry)

        val vm = createViewModel(getEntryByIdUseCase = getUseCase, saveEntryUseCase = saveUseCase)
        vm.loadEntry(9L)
        advanceUntilIdle()

        vm.removeImage(imgFile.absolutePath)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.attachedImages.isEmpty())
        assertTrue("File must remain on disk until screen exit so Undo works", imgFile.exists())
        assertEquals("Photo removed", vm.uiState.value.lastRemovedMediaUndoLabel)

        vm.undoLastMediaRemoval()
        advanceUntilIdle()

        assertEquals(listOf(imgFile.absolutePath), vm.uiState.value.attachedImages)
        vm.onLeaveScreen()
        advanceUntilIdle()

        assertTrue("Restored file must NOT be deleted on screen exit", imgFile.exists())
    }

    @Test
    fun `leaving empty brand-new note that was previously typed deletes empty row`() = runTest(testDispatcher) {
        val saveUseCase = mockk<SaveEntryUseCase>()
        coEvery { saveUseCase.invoke(any()) } returns 88L
        val deleteUseCase = mockk<DeleteEntryUseCase>(relaxed = true)

        val vm = createViewModel(saveEntryUseCase = saveUseCase, deleteEntryUseCase = deleteUseCase)
        vm.resetNewEntryState()
        advanceUntilIdle()

        vm.setTitleText("Temp")
        advanceTimeBy(600L)
        advanceUntilIdle()
        assertEquals(88L, vm.uiState.value.entryId)

        // Erase everything and leave
        vm.setTitleText("")
        vm.onLeaveScreen()
        advanceUntilIdle()

        coVerify(exactly = 1) { deleteUseCase.invoke(88L) }
    }

    @Test
    fun `onLeaveScreen flushes unsaved edits without deleting files`() = runTest(testDispatcher) {
        val recordingsDir = File(filesDir, "recordings").apply { mkdirs() }
        val audioFile = File(recordingsDir, "track.wav").apply { writeBytes(ByteArray(128) { 2 }) }
        val savedSlot = slot<JournalEntry>()
        val saveUseCase = mockk<SaveEntryUseCase>()
        coEvery { saveUseCase.invoke(capture(savedSlot)) } returns 33L

        val vm = createViewModel(saveEntryUseCase = saveUseCase)
        vm.resetNewEntryState()
        advanceUntilIdle()

        vm.setTitleText("Saved on AppLock stop")
        vm.onLeaveScreen()
        advanceUntilIdle()

        assertEquals("Saved on AppLock stop", savedSlot.captured.title)
        assertTrue(audioFile.exists())
    }

    @Test
    fun `editing rich text updates uiState userText so Share reflects latest content`() = runTest(testDispatcher) {
        val saveUseCase = mockk<SaveEntryUseCase>()
        coEvery { saveUseCase.invoke(any()) } returns 44L

        val vm = createViewModel(saveEntryUseCase = saveUseCase)
        vm.resetNewEntryState()
        advanceUntilIdle()

        vm.richTextState.onTextFieldValueChange(
            androidx.compose.ui.text.input.TextFieldValue(
                text = "Fresh note body",
                selection = androidx.compose.ui.text.TextRange(15)
            )
        )
        advanceUntilIdle()
        vm.flushAutosaveNow()
        advanceUntilIdle()

        assertEquals("Fresh note body", vm.uiState.value.userText)
    }

    @Test
    fun `journalEntry isEmpty checks plainUserText instead of raw HTML`() {
        assertTrue(JournalEntry(userText = "<b>   </b>").isEmpty)
        assertTrue(JournalEntry(userText = "<ul><li></li></ul>").isEmpty)
        assertTrue(JournalEntry(userText = "").isEmpty)
        assertFalse(JournalEntry(userText = "<b>Hi</b>").isEmpty)
    }
}
