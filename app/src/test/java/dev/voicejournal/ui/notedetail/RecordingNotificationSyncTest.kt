package dev.voicejournal.ui.notedetail

import android.content.Context
import android.util.Log
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.usecase.GenerateTranscriptUseCase
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.notedetail.components.MicFabState
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingNotificationSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var mockContext: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0

        mockContext = mockk(relaxed = true)
        every { mockContext.filesDir } returns tempFolder.newFolder("files")
        every { mockContext.cacheDir } returns tempFolder.newFolder("cache")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun `notification pause and resume updates in-app micFabState icon state`() = runTest(testDispatcher) {
        val recorderState = MutableStateFlow<RecordingState>(RecordingState.Idle)
        val recorder = mockk<AudioRecorderManager>(relaxed = true)
        every { recorder.state } returns recorderState
        every { recorder.externalStopRequests } returns MutableSharedFlow()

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

        val generate = mockk<GenerateTranscriptUseCase>(relaxed = true)
        every { generate.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)

        val vm = NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = mockk(relaxed = true),
            saveEntryUseCase = mockk(relaxed = true),
            deleteEntryUseCase = mockk(relaxed = true),
            getAllTagsUseCase = mockk(relaxed = true),
            audioRecorderManager = recorder,
            audioPlayerManager = player,
            userPreferencesManager = prefs,
            speechToTextEngine = stt,
            generateTranscriptUseCase = generate,
            ioDispatcher = testDispatcher
        )

        vm.startRecordingTrack {}
        advanceUntilIdle()
        assertEquals(MicFabState.RECORDING, vm.uiState.value.micFabState)

        // Simulate tapping Pause from the notification shade
        recorderState.value = RecordingState.Recording(durationMs = 5_200L, amplitude = 0f, isPaused = true)
        advanceUntilIdle()
        assertEquals(MicFabState.PAUSED, vm.uiState.value.micFabState)
        assertEquals(5_200L, vm.uiState.value.recordingDurationMs)

        // Simulate tapping Resume from the notification shade
        recorderState.value = RecordingState.Recording(durationMs = 5_400L, amplitude = 0.2f, isPaused = false)
        advanceUntilIdle()
        assertEquals(MicFabState.RECORDING, vm.uiState.value.micFabState)
        assertEquals(5_400L, vm.uiState.value.recordingDurationMs)
    }
}
