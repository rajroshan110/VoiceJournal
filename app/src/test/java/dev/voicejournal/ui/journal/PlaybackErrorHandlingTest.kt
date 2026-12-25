package dev.voicejournal.ui.journal

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.backup.ImportManager
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.repository.JournalRepository
import dev.voicejournal.domain.usecase.*
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.notedetail.NoteDetailViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackErrorHandlingTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var mockContext: Context
    private lateinit var audioPlayerManager: AudioPlayerManager
    private lateinit var userPreferencesManager: UserPreferencesManager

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
            every { isMarkdownEnabled } returns flowOf(false)
            every { isSpeechToTextEnabled } returns flowOf(true)
            every { isInternetAccessEnabled } returns flowOf(true)
            every { journalFeedStyle } returns flowOf(JournalFeedStyle.EDITORIAL)
            every { isFolderEnabledState } returns MutableStateFlow(true)
            every { isTopicsEnabledState } returns MutableStateFlow(true)
            every { isPeopleEnabledState } returns MutableStateFlow(true)
            every { isMoodEnabledState } returns MutableStateFlow(true)
            every { isFolderEnabled } returns flowOf(true)
            every { isTopicsEnabled } returns flowOf(true)
            every { isPeopleEnabled } returns flowOf(true)
            every { isMoodEnabled } returns flowOf(true)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun createNoteDetailViewModel(
        getEntryByIdUseCase: GetEntryByIdUseCase = mockk(relaxed = true),
        playerManager: AudioPlayerManager = audioPlayerManager
    ): NoteDetailViewModel {
        val recorderManager = mockk<AudioRecorderManager>(relaxed = true) {
            every { state } returns MutableStateFlow(RecordingState.Idle)
            every { externalStopRequests } returns kotlinx.coroutines.flow.MutableSharedFlow()
        }
        val sttEngine = mockk<SpeechToTextEngine>(relaxed = true) {
            every { selectedModel } returns MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
            every { downloadedModels } returns MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
            every { selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)
            every { downloadedIndicVariants } returns MutableStateFlow(emptySet())
            every { isModelDownloaded } returns MutableStateFlow(true)
            every { downloadProgress } returns MutableStateFlow(null)
        }
        val generateTranscriptUseCase = mockk<GenerateTranscriptUseCase>(relaxed = true) {
            every { selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)
        }
        return NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = getEntryByIdUseCase,
            saveEntryUseCase = mockk(relaxed = true),
            deleteEntryUseCase = mockk(relaxed = true),
            getAllTagsUseCase = mockk(relaxed = true),
            audioRecorderManager = recorderManager,
            audioPlayerManager = playerManager,
            userPreferencesManager = userPreferencesManager,
            speechToTextEngine = sttEngine,
            generateTranscriptUseCase = generateTranscriptUseCase,
            ioDispatcher = testDispatcher
        )
    }

    @Test
    fun testJournalViewModelClearPlaybackError() {
        val viewModel = JournalViewModel(
            context = mockContext,
            savedStateHandle = SavedStateHandle(),
            getAllEntriesUseCase = mockk(relaxed = true),
            getAllTagsUseCase = mockk(relaxed = true),
            deleteEntryUseCase = mockk(relaxed = true),
            extractUnifiedTagsUseCase = mockk(relaxed = true),
            journalRepository = mockk(relaxed = true),
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = userPreferencesManager,
            importManager = mockk(relaxed = true),
            defaultDispatcher = testDispatcher,
            ioDispatcher = testDispatcher
        )

        // Attempt playback on a non-existent audio track
        val entry = JournalEntry(id = 100L, audioPath = "")
        val nonExistentTrack = AudioTrack(id = "track_1", path = "/non/existent/path/record.wav")
        viewModel.playTrack(entry, nonExistentTrack)
        testDispatcher.scheduler.advanceUntilIdle()

        val errorState = viewModel.cardPlaybackState.value
        assertEquals(PlaybackStatus.Error, errorState.status)
        assertEquals("Audio track file unavailable", errorState.errorMessage)

        // Clear playback error (simulating footer tab swipe or dialog dismissal)
        viewModel.clearPlaybackError()

        val clearedState = viewModel.cardPlaybackState.value
        assertEquals(PlaybackStatus.Idle, clearedState.status)
        assertNull(clearedState.errorMessage)
    }

    @Test
    fun testNoteDetailViewModelReportsErrorWhenTrackUnavailable() {
        val noteDetailViewModel = createNoteDetailViewModel()

        val nonExistentTrack = AudioTrack(id = "missing_track", path = "/non/existent/track.m4a")
        noteDetailViewModel.togglePlaybackForTrack(nonExistentTrack)
        testDispatcher.scheduler.advanceUntilIdle()

        val uiState = noteDetailViewModel.uiState.value
        assertEquals("Audio track file unavailable", uiState.errorMessage)
        assertFalse(uiState.isPlaying)

        // Clear error message (simulating dialog dismissal)
        noteDetailViewModel.clearErrorMessage()
        assertNull(noteDetailViewModel.uiState.value.errorMessage)
    }

    @Test
    fun testSwitchingAudioTracksImmediatelyResetsPlaybackPosition() {
        val tempFile1 = File.createTempFile("track1_", ".m4a").apply { writeBytes(ByteArray(100)) }
        val tempFile2 = File.createTempFile("track2_", ".m4a").apply { writeBytes(ByteArray(100)) }

        try {
            val playbackFlow = MutableStateFlow<PlayerState>(PlayerState.Idle)
            val mockPlayerManager = mockk<AudioPlayerManager>(relaxed = true) {
                every { playbackState } returns playbackFlow
            }

            val track1 = AudioTrack(id = "track_1", path = tempFile1.absolutePath, durationMs = 10000L)
            val track2 = AudioTrack(id = "track_2", path = tempFile2.absolutePath, durationMs = 15000L)

            val mockGetEntryByIdUseCase = mockk<GetEntryByIdUseCase>()
            every { mockGetEntryByIdUseCase(1L) } returns flowOf(
                JournalEntry(
                    id = 1L,
                    title = "Test Note",
                    userText = "",
                    audioTracks = listOf(track1, track2)
                )
            )

            val noteDetailViewModel = createNoteDetailViewModel(
                getEntryByIdUseCase = mockGetEntryByIdUseCase,
                playerManager = mockPlayerManager
            )

            noteDetailViewModel.loadEntry(1L)
            testDispatcher.scheduler.advanceUntilIdle()

            // Start track 1 and simulate it being played/paused at 5000ms
            noteDetailViewModel.togglePlaybackForTrack(track1)
            testDispatcher.scheduler.advanceUntilIdle()
            playbackFlow.value = PlayerState.Paused(1L, 5000L, 10000L, tempFile1.absolutePath)
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals("track_1", noteDetailViewModel.uiState.value.playingTrackId)
            assertEquals(5000L, noteDetailViewModel.uiState.value.currentPositionMs)

            // Now switch to track 2
            noteDetailViewModel.togglePlaybackForTrack(track2)
            testDispatcher.scheduler.advanceUntilIdle()

            // Verify track 2 immediately starts at 0ms with zero residual "shadow" from track 1
            val stateAfterSwitch = noteDetailViewModel.uiState.value
            assertEquals("track_2", stateAfterSwitch.playingTrackId)
            assertEquals(0L, stateAfterSwitch.currentPositionMs)
            assertTrue(stateAfterSwitch.isPlaying)
        } finally {
            tempFile1.delete()
            tempFile2.delete()
        }
    }

    @Test
    fun testAddImageSurfacesErrorInsteadOfRawContentUriOnFailure() {
        val mockResolver = mockk<android.content.ContentResolver>(relaxed = true) {
            every { openInputStream(any()) } throws SecurityException("Access denied")
        }
        every { mockContext.contentResolver } returns mockResolver

        val noteDetailViewModel = createNoteDetailViewModel()

        noteDetailViewModel.addImage("content://media/external/images/media/9999")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(noteDetailViewModel.uiState.value.attachedImages.isEmpty())
        assertFalse(noteDetailViewModel.uiState.value.errorMessage.isNullOrBlank())
    }
}
