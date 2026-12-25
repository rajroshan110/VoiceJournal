package dev.voicejournal.ui.notedetail

import android.content.Context
import android.util.Log
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.usecase.GenerateTranscriptUseCase
import dev.voicejournal.domain.usecase.SaveEntryUseCase
import dev.voicejournal.transcription.AudioFileResolver
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class NoteDetailTranscriptionCancelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var mockContext: Context
    private lateinit var audioFile: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0

        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        audioFile = File(filesDir, "sample.wav").apply { writeBytes(ByteArray(128) { 1 }) }

        mockContext = mockk(relaxed = true)
        every { mockContext.filesDir } returns filesDir
        every { mockContext.cacheDir } returns cacheDir

        mockkObject(AudioFileResolver)
        every { AudioFileResolver.resolveAudioFile(any(), any()) } returns audioFile
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun createViewModel(
        generateTranscriptUseCase: GenerateTranscriptUseCase,
        saveEntryUseCase: SaveEntryUseCase = mockk(relaxed = true)
    ): NoteDetailViewModel {
        val prefs = mockk<UserPreferencesManager>(relaxed = true)
        every { prefs.timeFormat } returns flowOf(TimeFormat.SYSTEM_DEFAULT)
        every { prefs.isFolderEnabledState } returns MutableStateFlow(true)
        every { prefs.isTopicsEnabledState } returns MutableStateFlow(true)
        every { prefs.isPeopleEnabledState } returns MutableStateFlow(true)
        every { prefs.isMoodEnabledState } returns MutableStateFlow(true)
        every { prefs.isMarkdownEnabled } returns flowOf(false)
        every { prefs.isSpeechToTextEnabled } returns flowOf(true)
        every { prefs.isInternetAccessEnabled } returns flowOf(true)
        every { prefs.isFolderEnabled } returns flowOf(true)
        every { prefs.isTopicsEnabled } returns flowOf(true)
        every { prefs.isPeopleEnabled } returns flowOf(true)
        every { prefs.isMoodEnabled } returns flowOf(true)

        val audioRecorderManager = mockk<AudioRecorderManager>(relaxed = true)
        every { audioRecorderManager.state } returns MutableStateFlow(RecordingState.Idle)
        every { audioRecorderManager.externalStopRequests } returns kotlinx.coroutines.flow.MutableSharedFlow()

        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true)
        every { audioPlayerManager.playbackState } returns MutableStateFlow(PlayerState.Idle)
        every { audioPlayerManager.playbackSpeed } returns MutableStateFlow(1.0f)

        val sttEngine = mockk<SpeechToTextEngine>(relaxed = true)
        every { sttEngine.selectedModel } returns MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
        every { sttEngine.downloadedModels } returns MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
        every { sttEngine.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)
        every { sttEngine.downloadedIndicVariants } returns MutableStateFlow(emptySet())
        every { sttEngine.isModelDownloaded } returns MutableStateFlow(true)
        every { sttEngine.downloadProgress } returns MutableStateFlow(null)

        return NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = mockk(relaxed = true),
            saveEntryUseCase = saveEntryUseCase,
            deleteEntryUseCase = mockk(relaxed = true),
            getAllTagsUseCase = mockk(relaxed = true),
            audioRecorderManager = audioRecorderManager,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = prefs,
            speechToTextEngine = sttEngine,
            generateTranscriptUseCase = generateTranscriptUseCase,
            ioDispatcher = testDispatcher
        )
    }

    @Test
    fun cancelAfterPartialResultPreservesPartialTranscriptAndPersistsForExistingNote() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        var capturedPartialCallback: ((String) -> Unit)? = null
        val fakeEngine = object : SpeechToTextEngine {
            override val selectedModel = MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
            override val downloadedModels = MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
            override val downloadingModel = MutableStateFlow<SttModelSpec?>(null)
            override val downloadProgress = MutableStateFlow<Float?>(null)
            override val isModelDownloaded = MutableStateFlow(true)
            override suspend fun selectModel(spec: SttModelSpec) {}
            override fun resolveEffectiveModelForLanguage(languageCode: String?) = SttModelSpec.PARAKEET_ULTRA
            override fun isModelDownloadedSync(spec: SttModelSpec?) = true
            override suspend fun ensureModelDownloaded(spec: SttModelSpec?) = true
            override fun cancelDownload() {}
            override fun deleteModel(spec: SttModelSpec?) = false
            override suspend fun transcribe(
                audioFile: File,
                language: String?,
                onPartialResult: ((String) -> Unit)?
            ): Result<TranscriptResult> {
                capturedPartialCallback = onPartialResult
                onPartialResult?.invoke("Partial hello world")
                gate.await()
                return Result.success(TranscriptResult("Full text", 1L, "Parakeet", "auto", "v3"))
            }
        }
        val generateUseCase = GenerateTranscriptUseCase(fakeEngine)

        val saveUseCase = mockk<SaveEntryUseCase>(relaxed = true)
        coEvery { saveUseCase.invoke(any()) } returns 10L

        val vm = createViewModel(generateUseCase, saveUseCase)
        val track = AudioTrack(id = "t1", path = audioFile.absolutePath, durationMs = 5000L)
        vm.setAudioTracksForTest(entryId = 10L, tracks = listOf(track))

        vm.toggleAaTranscriptForTrack(track)
        advanceUntilIdle()

        assertEquals(true, vm.uiState.value.isTranscribing)
        assertEquals("Partial hello world", vm.uiState.value.audioTracks.first().transcript)

        vm.cancelTranscriptionForTrack("t1")
        // Late callback from winding-down chunk must be ignored
        capturedPartialCallback?.invoke("Stale late update")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isTranscribing)
        assertNull(state.transcribingTrackId)
        assertEquals("t1", state.expandedTrackId)
        assertEquals("Partial hello world", state.audioTracks.first().transcript)
        coVerify(atLeast = 1) { saveUseCase.invoke(match { it.audioTracks.first().transcript == "Partial hello world" }) }
    }

    @Test
    fun cancelBeforeFirstPartialOnRegeneratePreservesPreviousTranscript() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        val fakeEngine = object : SpeechToTextEngine {
            override val selectedModel = MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
            override val downloadedModels = MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
            override val downloadingModel = MutableStateFlow<SttModelSpec?>(null)
            override val downloadProgress = MutableStateFlow<Float?>(null)
            override val isModelDownloaded = MutableStateFlow(true)
            override suspend fun selectModel(spec: SttModelSpec) {}
            override fun resolveEffectiveModelForLanguage(languageCode: String?) = SttModelSpec.PARAKEET_ULTRA
            override fun isModelDownloadedSync(spec: SttModelSpec?) = true
            override suspend fun ensureModelDownloaded(spec: SttModelSpec?) = true
            override fun cancelDownload() {}
            override fun deleteModel(spec: SttModelSpec?) = false
            override suspend fun transcribe(
                audioFile: File,
                language: String?,
                onPartialResult: ((String) -> Unit)?
            ): Result<TranscriptResult> {
                gate.await()
                return Result.success(TranscriptResult("New text", 1L, "Parakeet", "auto", "v3"))
            }
        }
        val generateUseCase = GenerateTranscriptUseCase(fakeEngine)

        val vm = createViewModel(generateUseCase)
        val track = AudioTrack(id = "t1", path = audioFile.absolutePath, durationMs = 5000L, transcript = "Existing transcript")
        vm.setAudioTracksForTest(entryId = 10L, tracks = listOf(track))

        vm.regenerateTranscriptForTrack(track)
        advanceUntilIdle()

        vm.cancelTranscriptionForTrack("t1")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isTranscribing)
        assertEquals("Existing transcript", state.audioTracks.first().transcript)
        assertEquals("t1", state.expandedTrackId)
    }

    private fun NoteDetailViewModel.setAudioTracksForTest(entryId: Long, tracks: List<AudioTrack>) {
        val field = NoteDetailViewModel::class.java.getDeclaredField("_uiState")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val flow = field.get(this) as MutableStateFlow<NoteDetailUiState>
        flow.value = flow.value.copy(entryId = entryId, audioTracks = tracks)
    }
}
