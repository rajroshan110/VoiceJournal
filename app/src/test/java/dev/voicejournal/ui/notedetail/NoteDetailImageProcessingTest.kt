package dev.voicejournal.ui.notedetail

import android.content.Context
import android.graphics.Bitmap
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.TimeFormat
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
    }

    private fun createViewModel(imageDecoder: ImageDecoder): NoteDetailViewModel {
        val prefs = mockk<UserPreferencesManager>(relaxed = true)
        every { prefs.timeFormat } returns flowOf(TimeFormat.SYSTEM_DEFAULT)
        every { prefs.isFolderEnabledState } returns MutableStateFlow(true)
        every { prefs.isTopicsEnabledState } returns MutableStateFlow(true)
        every { prefs.isPeopleEnabledState } returns MutableStateFlow(true)
        every { prefs.isMoodEnabledState } returns MutableStateFlow(true)
        val audioPlayerManager = mockk<AudioPlayerManager>(relaxed = true)
        every { audioPlayerManager.playbackState } returns MutableStateFlow(dev.voicejournal.audio.PlayerState.Idle)

        return NoteDetailViewModel(
            context = mockContext,
            getEntryByIdUseCase = mockk(relaxed = true),
            saveEntryUseCase = mockk(relaxed = true),
            deleteEntryUseCase = mockk(relaxed = true),
            getAllTagsUseCase = mockk(relaxed = true),
            audioRecorderManager = mockk(relaxed = true),
            audioPlayerManager = audioPlayerManager,
            userPreferencesManager = prefs,
            speechToTextEngine = mockk(relaxed = true),
            generateTranscriptUseCase = mockk(relaxed = true),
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
}
