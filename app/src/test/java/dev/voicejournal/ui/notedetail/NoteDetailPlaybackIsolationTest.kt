package dev.voicejournal.ui.notedetail

import android.content.Context
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.usecase.GenerateTranscriptUseCase
import dev.voicejournal.domain.usecase.GetAllTagsUseCase
import dev.voicejournal.domain.usecase.GetEntryByIdUseCase
import dev.voicejournal.domain.usecase.SaveEntryUseCase
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class NoteDetailPlaybackIsolationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        audioPlayerManager: AudioPlayerManager,
        getEntryByIdUseCase: GetEntryByIdUseCase = mockk(relaxed = true)
    ): NoteDetailViewModel {
        val mockContext = mockk<Context>(relaxed = true)
        every { mockContext.filesDir } returns tempFolder.root

        val prefs = mockk<UserPreferencesManager>(relaxed = true)
        every { prefs.timeFormat } returns flowOf(TimeFormat.SYSTEM_DEFAULT)
        every { prefs.isMarkdownEnabled } returns flowOf(false)
        every { prefs.audioFormat } returns flowOf(AudioFormat.M4A_AAC_128KBPS)
        every { prefs.isSpeechToTextEnabled } returns flowOf(true)
        every { prefs.isInternetAccessEnabled } returns flowOf(true)
        every { prefs.isFolderEnabled } returns flowOf(true)
        every { prefs.isTopicsEnabled } returns flowOf(true)
        every { prefs.isPeopleEnabled } returns flowOf(true)
        every { prefs.isMoodEnabled } returns flowOf(true)
        every { prefs.isFolderEnabledState } returns MutableStateFlow(true)
        every { prefs.isTopicsEnabledState } returns MutableStateFlow(true)
        every { prefs.isPeopleEnabledState } returns MutableStateFlow(true)
        every { prefs.isMoodEnabledState } returns MutableStateFlow(true)

        val audioRecorderManager = mockk<AudioRecorderManager>(relaxed = true)
        every { audioRecorderManager.state } returns MutableStateFlow(RecordingState.Idle)
        every { audioRecorderManager.externalStopRequests } returns kotlinx.coroutines.flow.MutableSharedFlow()

        val sttEngine = mockk<SpeechToTextEngine>(relaxed = true)
        every { sttEngine.selectedModel } returns MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
        every { sttEngine.downloadedModels } returns MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
        every { sttEngine.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)
        every { sttEngine.downloadedIndicVariants } returns MutableStateFlow(emptySet())
        every { sttEngine.isModelDownloaded } returns MutableStateFlow(true)
        every { sttEngine.downloadProgress } returns MutableStateFlow(null)

        val getAllTagsUseCase = mockk<GetAllTagsUseCase>(relaxed = true)
        every { getAllTagsUseCase.invoke() } returns flowOf(emptyList())

        val generateTranscriptUseCase = mockk<GenerateTranscriptUseCase>(relaxed = true)
        every { generateTranscriptUseCase.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)

        return NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = getEntryByIdUseCase,
            saveEntryUseCase = mockk<SaveEntryUseCase>(relaxed = true),
            deleteEntryUseCase = mockk(relaxed = true),
            getAllTagsUseCase = getAllTagsUseCase,
            audioRecorderManager = audioRecorderManager,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = prefs,
            speechToTextEngine = sttEngine,
            generateTranscriptUseCase = generateTranscriptUseCase,
            ioDispatcher = testDispatcher
        )
    }

    @Test
    fun `cyclePlaybackSpeed isolates speed per track`() = runTest(testDispatcher) {
        val playbackStateFlow = MutableStateFlow<PlayerState>(PlayerState.Idle)
        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true)
        every { audioPlayerManager.playbackState } returns playbackStateFlow

        val vm = createViewModel(audioPlayerManager)
        val track1 = AudioTrack(id = "t1", path = "/tmp/1.m4a", durationMs = 20_000L)
        val track2 = AudioTrack(id = "t2", path = "/tmp/2.m4a", durationMs = 20_000L)

        vm.cyclePlaybackSpeed(track1)
        assertEquals(1.25f, vm.uiState.value.speedForTrack("t1"), 0.001f)
        assertEquals(1.0f, vm.uiState.value.speedForTrack("t2"), 0.001f)

        vm.cyclePlaybackSpeed(track1)
        assertEquals(1.5f, vm.uiState.value.speedForTrack("t1"), 0.001f)
        assertEquals(1.0f, vm.uiState.value.speedForTrack("t2"), 0.001f)

        vm.cyclePlaybackSpeed(track1)
        assertEquals(1.75f, vm.uiState.value.speedForTrack("t1"), 0.001f)
        assertEquals(1.0f, vm.uiState.value.speedForTrack("t2"), 0.001f)

        vm.cyclePlaybackSpeed(track1)
        assertEquals(2.0f, vm.uiState.value.speedForTrack("t1"), 0.001f)
        assertEquals(1.0f, vm.uiState.value.speedForTrack("t2"), 0.001f)

        vm.cyclePlaybackSpeed(track1)
        assertEquals(1.0f, vm.uiState.value.speedForTrack("t1"), 0.001f)
    }

    @Test
    fun `seekTrackToFraction on idle track pre-seeks silently without calling play`() = runTest(testDispatcher) {
        val playbackStateFlow = MutableStateFlow<PlayerState>(PlayerState.Idle)
        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true)
        every { audioPlayerManager.playbackState } returns playbackStateFlow

        val vm = createViewModel(audioPlayerManager)
        val file = File(tempFolder.root, "audio.m4a").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val track = AudioTrack(id = "t1", path = file.absolutePath, durationMs = 20_000L)

        vm.seekTrackToFraction(track, 0.5f)
        advanceUntilIdle()

        assertEquals(10_000L, vm.uiState.value.displayPositionForTrack("t1"))
        verify(exactly = 0) { audioPlayerManager.play(any(), any(), any(), any(), any()) }

        // Tapping play starts right from the pre-seeked offset (10_000L)
        vm.togglePlaybackForTrack(track)
        advanceUntilIdle()

        verify(exactly = 1) {
            audioPlayerManager.play(
                audioPath = file.absolutePath,
                title = "Voice Note",
                entryId = any(),
                initialSeekMs = 10_000L,
                playbackSpeed = 1.0f
            )
        }
    }

    @Test
    fun `switching between tracks preserves paused positions and resets on leave or completion`() = runTest(testDispatcher) {
        val playbackStateFlow = MutableStateFlow<PlayerState>(PlayerState.Idle)
        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true)
        every { audioPlayerManager.playbackState } returns playbackStateFlow

        val file1 = File(tempFolder.root, "t1.m4a").apply { writeBytes(byteArrayOf(1, 2)) }
        val file2 = File(tempFolder.root, "t2.m4a").apply { writeBytes(byteArrayOf(3, 4)) }
        val track1 = AudioTrack(id = "t1", path = file1.absolutePath, durationMs = 30_000L, rawWaveformAmplitudes = List(64) { 40.toByte() })
        val track2 = AudioTrack(id = "t2", path = file2.absolutePath, durationMs = 30_000L, rawWaveformAmplitudes = List(64) { 40.toByte() })
        val entry = JournalEntry(id = 1L, audioTracks = listOf(track1, track2))

        val getEntryByIdUseCase = mockk<GetEntryByIdUseCase>(relaxed = true)
        every { getEntryByIdUseCase.invoke(1L) } returns flowOf(entry)

        val vm = createViewModel(audioPlayerManager, getEntryByIdUseCase)
        vm.loadEntry(1L)
        advanceUntilIdle()

        // Play track 1 and pause midway at 12_000L
        vm.togglePlaybackForTrack(track1)
        advanceUntilIdle()
        playbackStateFlow.value = PlayerState.Playing(entryId = 1L, currentPosition = 12_000L, totalDuration = 30_000L, audioPath = file1.absolutePath)
        advanceUntilIdle()
        vm.togglePlaybackForTrack(track1)
        playbackStateFlow.value = PlayerState.Paused(entryId = 1L, currentPosition = 12_000L, totalDuration = 30_000L, audioPath = file1.absolutePath)
        advanceUntilIdle()

        // Play track 2 and pause midway at 8_000L
        vm.togglePlaybackForTrack(track2)
        advanceUntilIdle()
        playbackStateFlow.value = PlayerState.Playing(entryId = 1L, currentPosition = 8_000L, totalDuration = 30_000L, audioPath = file2.absolutePath)
        advanceUntilIdle()
        vm.togglePlaybackForTrack(track2)
        playbackStateFlow.value = PlayerState.Paused(entryId = 1L, currentPosition = 8_000L, totalDuration = 30_000L, audioPath = file2.absolutePath)
        advanceUntilIdle()

        assertEquals(12_000L, vm.uiState.value.displayPositionForTrack("t1"))
        assertEquals(8_000L, vm.uiState.value.displayPositionForTrack("t2"))

        // Switch back to track 1 -> resumes from 12_000L, while track 2 retains 8_000L
        vm.togglePlaybackForTrack(track1)
        advanceUntilIdle()

        verify(exactly = 1) {
            audioPlayerManager.play(
                audioPath = file1.absolutePath,
                title = "Voice Note",
                entryId = 1L,
                initialSeekMs = 12_000L,
                playbackSpeed = 1.0f
            )
        }
        assertEquals(8_000L, vm.uiState.value.displayPositionForTrack("t2"))

        // Completing track 1 resets track 1 to 0L
        playbackStateFlow.value = PlayerState.Ended
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.displayPositionForTrack("t1"))
        assertEquals(8_000L, vm.uiState.value.displayPositionForTrack("t2"))

        // Leaving screen clears all saved positions
        vm.onLeaveScreen()
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.displayPositionForTrack("t2"))
    }

    @Test
    fun `default skip forward and backward use 5 seconds`() = runTest(testDispatcher) {
        val playbackStateFlow = MutableStateFlow<PlayerState>(PlayerState.Idle)
        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true)
        every { audioPlayerManager.playbackState } returns playbackStateFlow
        every { audioPlayerManager.skipForward(5_000L, any()) } returns 15_000L
        every { audioPlayerManager.skipBackward(5_000L) } returns 10_000L

        val file = File(tempFolder.root, "skip.m4a").apply { writeBytes(byteArrayOf(1, 2)) }
        val track = AudioTrack(id = "t1", path = file.absolutePath, durationMs = 30_000L, rawWaveformAmplitudes = List(64) { 40.toByte() })
        val entry = JournalEntry(id = 1L, audioTracks = listOf(track))
        val getEntryByIdUseCase = mockk<GetEntryByIdUseCase>(relaxed = true)
        every { getEntryByIdUseCase.invoke(1L) } returns flowOf(entry)

        val vm = createViewModel(audioPlayerManager, getEntryByIdUseCase)
        vm.loadEntry(1L)
        advanceUntilIdle()

        vm.togglePlaybackForTrack(track)
        advanceUntilIdle()
        playbackStateFlow.value = PlayerState.Playing(entryId = 1L, currentPosition = 10_000L, totalDuration = 30_000L, audioPath = file.absolutePath)
        advanceUntilIdle()

        vm.skipTrackForward(track)
        assertEquals(15_000L, vm.uiState.value.displayPositionForTrack("t1"))
        verify(exactly = 1) { audioPlayerManager.skipForward(5_000L, 30_000L) }

        vm.skipTrackBackward(track)
        assertEquals(10_000L, vm.uiState.value.displayPositionForTrack("t1"))
        verify(exactly = 1) { audioPlayerManager.skipBackward(5_000L) }

        // Duration syncs with PlayerState.totalDuration when media reports different length
        playbackStateFlow.value = PlayerState.Playing(entryId = 1L, currentPosition = 10_000L, totalDuration = 28_500L, audioPath = file.absolutePath)
        advanceUntilIdle()
        assertEquals(28_500L, vm.uiState.value.effectiveDurationForTrack(track))
    }
}
