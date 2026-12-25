package dev.voicejournal.ui.notedetail

import android.content.Context
import android.graphics.Bitmap
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.usecase.GenerateTranscriptUseCase
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

@OptIn(ExperimentalCoroutinesApi::class)
class NoteDetailImageProcessingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var mockContext: Context

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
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

    private fun createViewModel(imageDecoder: ImageDecoder): NoteDetailViewModel {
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

        val sttEngine = mockk<SpeechToTextEngine>(relaxed = true)
        every { sttEngine.selectedModel } returns MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
        every { sttEngine.downloadedModels } returns MutableStateFlow(setOf(SttModelSpec.PARAKEET_ULTRA))
        every { sttEngine.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)
        every { sttEngine.downloadedIndicVariants } returns MutableStateFlow(emptySet())
        every { sttEngine.isModelDownloaded } returns MutableStateFlow(true)
        every { sttEngine.downloadProgress } returns MutableStateFlow(null)

        val generateTranscriptUseCase = mockk<GenerateTranscriptUseCase>(relaxed = true)
        every { generateTranscriptUseCase.selectedIndicVariant } returns MutableStateFlow(IndicConformerVariant.HI)

        return NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = mockk(relaxed = true),
            saveEntryUseCase = mockk(relaxed = true),
            deleteEntryUseCase = mockk(relaxed = true),
            getAllTagsUseCase = mockk(relaxed = true),
            audioRecorderManager = audioRecorderManager,
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = prefs,
            speechToTextEngine = sttEngine,
            generateTranscriptUseCase = generateTranscriptUseCase,
            ioDispatcher = testDispatcher,
            imageDecoder = imageDecoder
        )
    }

    @Test
    fun `addImage succeeds for gallery uri when bounds decode returns dimensions`() {
        val uriString = "content://media/picker/0/com.android.providers.media.photopicker/media/100"
        val decodedBitmap = mockk<Bitmap>(relaxed = true) {
            every { width } returns 2000
            every { height } returns 1500
            every { compress(Bitmap.CompressFormat.JPEG, 85, any()) } answers {
                val out = thirdArg<java.io.OutputStream>()
                out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
                true
            }
        }
        val fakeDecoder = object : ImageDecoder {
            override fun openStream(context: Context, uriString: String): InputStream {
                return ByteArrayInputStream(byteArrayOf(1, 2, 3, 4))
            }

            override fun decodeBounds(stream: InputStream): Pair<Int, Int> = 4000 to 3000

            override fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap = decodedBitmap
        }

        val viewModel = createViewModel(fakeDecoder)
        viewModel.addImage(uriString)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(1, viewModel.uiState.value.attachedImages.size)
        assertTrue(File(viewModel.uiState.value.attachedImages.first()).exists())
    }

    @Test
    fun `addImage succeeds for internal camera file within max dimensions`() {
        val imagesDir = File(filesDir, "images").apply { mkdirs() }
        val cameraFile = File(imagesDir, "image_camera_test.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01))
        }

        val fakeDecoder = object : ImageDecoder {
            override fun openStream(context: Context, uriString: String): InputStream? {
                return File(uriString).takeIf { it.exists() }?.inputStream()
            }

            override fun decodeBounds(stream: InputStream): Pair<Int, Int> = 1080 to 1920

            override fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap? = null
        }

        val viewModel = createViewModel(fakeDecoder)
        viewModel.addImage(cameraFile.absolutePath)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(listOf(cameraFile.absolutePath), viewModel.uiState.value.attachedImages)
    }

    @Test
    fun `addImage sets errorMessage when stream cannot be opened`() {
        val uriString = "content://media/external/images/media/9999"
        val fakeDecoder = object : ImageDecoder {
            override fun openStream(context: Context, uriString: String): InputStream? = null
            override fun decodeBounds(stream: InputStream): Pair<Int, Int> = 0 to 0
            override fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap? = null
        }

        val viewModel = createViewModel(fakeDecoder)
        viewModel.addImage(uriString)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.attachedImages.isEmpty())
        assertEquals(
            "Failed to add image. The selected image could not be processed.",
            viewModel.uiState.value.errorMessage
        )
    }

    @Test
    fun `MAX_ATTACHED_IMAGES is 10 and enforced on addImage`() {
        val imagesDir = File(filesDir, "images").apply { mkdirs() }
        val files = (1..12).map { idx ->
            File(imagesDir, "img_$idx.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), idx.toByte()))
            }
        }
        val fakeDecoder = object : ImageDecoder {
            override fun openStream(context: Context, uriString: String): InputStream? =
                File(uriString).takeIf { it.exists() }?.inputStream()

            override fun decodeBounds(stream: InputStream): Pair<Int, Int> = 800 to 600
            override fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap? = null
        }

        val viewModel = createViewModel(fakeDecoder)
        files.forEach { file ->
            viewModel.addImage(file.absolutePath)
            testDispatcher.scheduler.advanceUntilIdle()
        }

        assertEquals(10, NoteDetailViewModel.MAX_ATTACHED_IMAGES)
        assertEquals(10, viewModel.uiState.value.attachedImages.size)
        assertEquals(files.take(10).map { it.absolutePath }, viewModel.uiState.value.attachedImages)
    }

    @Test
    fun `setCoverImage moves image to front and undo restores removed photo to original index`() {
        val imagesDir = File(filesDir, "images").apply { mkdirs() }
        val imgA = File(imagesDir, "a.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val imgB = File(imagesDir, "b.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val imgC = File(imagesDir, "c.jpg").apply { writeBytes(byteArrayOf(7, 8, 9)) }

        val fakeDecoder = object : ImageDecoder {
            override fun openStream(context: Context, uriString: String): InputStream? =
                File(uriString).takeIf { it.exists() }?.inputStream()

            override fun decodeBounds(stream: InputStream): Pair<Int, Int> = 800 to 600
            override fun decodeSampled(stream: InputStream, inSampleSize: Int): Bitmap? = null
        }

        val viewModel = createViewModel(fakeDecoder)
        listOf(imgA, imgB, imgC).forEach { file ->
            viewModel.addImage(file.absolutePath)
            testDispatcher.scheduler.advanceUntilIdle()
        }

        viewModel.setCoverImage(imgC.absolutePath)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(
            listOf(imgC.absolutePath, imgA.absolutePath, imgB.absolutePath),
            viewModel.uiState.value.attachedImages
        )

        // Delete middle item and undo -> must return to index 1, not appended to end
        val initialUndoId = viewModel.uiState.value.lastRemovedMediaUndoId
        viewModel.deleteSingleImage(imgA.absolutePath)
        testDispatcher.scheduler.advanceUntilIdle()
        val firstDeleteUndoId = viewModel.uiState.value.lastRemovedMediaUndoId
        assertTrue(firstDeleteUndoId > initialUndoId)
        assertEquals(
            listOf(imgC.absolutePath, imgB.absolutePath),
            viewModel.uiState.value.attachedImages
        )

        viewModel.undoLastMediaRemoval()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(
            listOf(imgC.absolutePath, imgA.absolutePath, imgB.absolutePath),
            viewModel.uiState.value.attachedImages
        )

        // Consecutive delete increments undo id again so in-viewer timer resets reliably
        viewModel.deleteSingleImage(imgB.absolutePath)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.lastRemovedMediaUndoId > firstDeleteUndoId)
    }
}
