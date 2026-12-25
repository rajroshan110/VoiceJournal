package dev.voicejournal.audio

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.AppDatabase
import dev.voicejournal.data.local.db.dao.EntryImageDao
import dev.voicejournal.data.local.db.dao.JournalEntryDao
import dev.voicejournal.data.local.db.dao.TagDao
import dev.voicejournal.data.local.db.entity.JournalEntryEntity
import dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages
import dev.voicejournal.data.repository.JournalRepositoryImpl
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.domain.model.AudioFormat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ActiveRecordingRecoveryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var recordingsDir: File
    private lateinit var mockContext: Context

    @Before
    fun setUp() {
        ActiveRecordingTracker.markActiveInProcess(null)
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0

        filesDir = tempFolder.newFolder("files")
        cacheDir = tempFolder.newFolder("cache")
        recordingsDir = File(filesDir, "recordings").apply { mkdirs() }

        mockContext = mockk(relaxed = true) {
            every { this@mockk.filesDir } returns this@ActiveRecordingRecoveryTest.filesDir
            every { this@mockk.cacheDir } returns this@ActiveRecordingRecoveryTest.cacheDir
        }

        mockkObject(MediaStorageManager)
        every { MediaStorageManager.getAllAudioDirs(mockContext) } returns listOf(recordingsDir)
        every { MediaStorageManager.getTranscribeCacheDir(mockContext) } returns File(cacheDir, "audio_transcribe_cache").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        ActiveRecordingTracker.markActiveInProcess(null)
        unmockkAll()
    }

    private fun writeCorruptedWav(file: File, pcmSizeBytes: Int = 32000) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.write("RIFF".toByteArray())
            raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(36).array())
            raf.write("WAVEfmt ".toByteArray())
            raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(16).array())
            raf.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(1).array())
            raf.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(1).array())
            raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(16000).array())
            raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(32000).array())
            raf.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(2).array())
            raf.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(16).array())
            raf.write("data".toByteArray())
            raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array())
            raf.write(ByteArray(pcmSizeBytes) { 1 })
        }
    }

    @Test
    fun `ActiveRecordingTracker saves reads and clears atomically`() {
        val marker = ActiveRecordingMarker(
            entryId = 42L,
            entryUuid = "uuid-42",
            wavFilePath = "/tmp/sample.wav",
            requestedFormat = AudioFormat.M4A_AAC_128KBPS,
            startedAtMs = 123456L,
            isNewEntry = false
        )
        ActiveRecordingTracker.save(filesDir, marker)
        val loaded = ActiveRecordingTracker.read(filesDir)
        assertNotNull(loaded)
        assertEquals(marker, loaded)

        ActiveRecordingTracker.clear(filesDir)
        assertNull(ActiveRecordingTracker.read(filesDir))
    }

    @Test
    fun `refreshAndHealData repairs interrupted wav and attaches to existing note`() = runBlocking {
        mockkStatic("androidx.room.RoomDatabaseKt")
        val wavFile = File(recordingsDir, "crashed.wav")
        writeCorruptedWav(wavFile, pcmSizeBytes = 64000)

        ActiveRecordingTracker.save(
            filesDir,
            ActiveRecordingMarker(
                entryId = 10L,
                entryUuid = "uuid-10",
                wavFilePath = wavFile.absolutePath,
                requestedFormat = AudioFormat.M4A_AAC_128KBPS,
                startedAtMs = 1000L
            )
        )

        val existingEntity = JournalEntryEntity(
            id = 10L,
            uuid = "uuid-10",
            createdAt = 1000L,
            updatedAt = 1000L,
            title = "Interrupted Note",
            audioPath = "",
            audioFormat = "WAV_16KHZ",
            duration = 0L
        )
        val entryDao = mockk<JournalEntryDao>(relaxed = true)
        coEvery { entryDao.getEntryByIdSync(10L) } returns EntryWithTagsAndImages(existingEntity, emptyList(), emptyList())
        coEvery { entryDao.getAllRawEntriesSync() } returns emptyList()

        val appDatabase = mockk<AppDatabase>(relaxed = true)
        coEvery { appDatabase.withTransaction(any<suspend () -> Any?>()) } coAnswers {
            secondArg<suspend () -> Any?>()()
        }

        val repo = JournalRepositoryImpl(
            context = mockContext,
            journalEntryDao = entryDao,
            tagDao = mockk(relaxed = true),
            entryImageDao = mockk(relaxed = true),
            prefs = mockk<UserPreferencesManager>(relaxed = true),
            appDatabase = appDatabase
        )

        repo.refreshAndHealData()

        // Marker cleared, track attached to entry 10, WAV header repaired
        assertNull(ActiveRecordingTracker.read(filesDir))
        coVerify(exactly = 1) {
            entryDao.updateEntry(match { it.id == 10L && it.audioPath == wavFile.absolutePath && it.duration > 0L })
        }
        assertTrue(wavFile.length() == 44L + 64000L)
    }

    @Test
    fun `refreshAndHealData skips marker when recording is actively running in process`() = runBlocking {
        val wavFile = File(recordingsDir, "live.wav")
        writeCorruptedWav(wavFile, pcmSizeBytes = 32000)

        ActiveRecordingTracker.markActiveInProcess(wavFile.absolutePath)
        ActiveRecordingTracker.save(
            filesDir,
            ActiveRecordingMarker(
                entryId = 10L,
                entryUuid = "uuid-10",
                wavFilePath = wavFile.absolutePath,
                requestedFormat = AudioFormat.WAV_16KHZ,
                startedAtMs = 1000L
            )
        )

        val entryDao = mockk<JournalEntryDao>(relaxed = true)
        coEvery { entryDao.getAllRawEntriesSync() } returns emptyList()

        val repo = JournalRepositoryImpl(
            context = mockContext,
            journalEntryDao = entryDao,
            tagDao = mockk(relaxed = true),
            entryImageDao = mockk(relaxed = true),
            prefs = mockk<UserPreferencesManager>(relaxed = true),
            appDatabase = mockk(relaxed = true)
        )

        repo.refreshAndHealData()

        assertNotNull("Active in-process marker must NOT be cleared", ActiveRecordingTracker.read(filesDir))
        coVerify(exactly = 0) { entryDao.updateEntry(any()) }
    }
}
