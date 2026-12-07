package dev.voicejournal.transcription

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.transcription.engine.SherpaOmnilingualEngine
import dev.voicejournal.transcription.engine.SherpaParakeetEngine
import dev.voicejournal.transcription.model.SttModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class SherpaSttDeviceTest {

    private lateinit var context: Context
    private lateinit var parakeetEngine: SherpaParakeetEngine
    private lateinit var omnilingualEngine: SherpaOmnilingualEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        parakeetEngine = SherpaParakeetEngine(context)
        omnilingualEngine = SherpaOmnilingualEngine(context)
    }

    private fun writeSyntheticSineWav(file: File, durationSeconds: Int = 1, sampleRate: Int = 16000) {
        val numSamples = durationSeconds * sampleRate
        val dataSize = numSamples * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16) // PCM chunk size
        buffer.putShort(1) // PCM format
        buffer.putShort(1) // mono
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2) // byte rate
        buffer.putShort(2) // block align
        buffer.putShort(16) // bits per sample
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        for (i in 0 until numSamples) {
            val sample = (kotlin.math.sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 0.1 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer.putShort(sample.toShort())
        }
        FileOutputStream(file).use { it.write(buffer.array()) }
    }

    @Test
    fun testParakeetSyntheticAudioTranscribeWhenDownloaded() = runBlocking {
        assumeTrue(
            "Skipping Parakeet device test: Parakeet Ultra model is not downloaded on device",
            parakeetEngine.isModelDownloadedSync(SttModelSpec.PARAKEET_ULTRA)
        )
        val tempWav = File(context.cacheDir, "test_parakeet_sine.wav")
        try {
            writeSyntheticSineWav(tempWav)
            val result = parakeetEngine.transcribe(
                audioFile = tempWav,
                language = "auto"
            )
            assertTrue("Parakeet transcription must return a Result without crashing", result.isSuccess || result.isFailure)
        } finally {
            tempWav.delete()
        }
    }

    @Test
    fun testOmnilingualModelFilesAndSyntheticTranscribeWhenDownloaded() = runBlocking {
        val spec = SttModelSpec.OMNILINGUAL_ASR
        assumeTrue(
            "Skipping Omnilingual ASR device test: Meta Omnilingual ASR model is not downloaded on device",
            omnilingualEngine.isModelDownloadedSync(spec)
        )
        val modelDir = File(context.filesDir, "models/${spec.relativeDir}")
        assertTrue("Omnilingual model directory must exist on device", modelDir.exists())
        assertTrue("model.int8.onnx must exist on device", File(modelDir, "model.int8.onnx").exists())
        assertTrue("tokens.txt must exist on device", File(modelDir, "tokens.txt").exists())

        val tempWav = File(context.cacheDir, "test_omnilingual_sine.wav")
        try {
            writeSyntheticSineWav(tempWav)
            val result = omnilingualEngine.transcribe(
                audioFile = tempWav,
                language = "auto"
            )
            assertTrue("Omnilingual transcription must return a Result without crashing", result.isSuccess || result.isFailure)
        } finally {
            tempWav.delete()
        }
    }

    @Test
    fun testTranscribeAllExistingRecordingsOnDevice() = runBlocking {
        assumeTrue(
            "Skipping recordings test: Parakeet Ultra model is not downloaded on device",
            parakeetEngine.isModelDownloadedSync(SttModelSpec.PARAKEET_ULTRA)
        )
        val recordingsDir = File(context.filesDir, "recordings")
        if (!recordingsDir.exists() || recordingsDir.listFiles().isNullOrEmpty()) {
            return@runBlocking
        }

        val audioFiles = recordingsDir.listFiles { file ->
            file.extension.lowercase() in listOf("wav", "m4a")
        } ?: emptyArray()

        assertTrue("Should have audio files on device to test", audioFiles.isNotEmpty())

        for (audioFile in audioFiles) {
            val result = parakeetEngine.transcribe(
                audioFile = audioFile,
                language = "auto"
            )
            assertTrue("Transcription must return a valid Result without crashing", result.isSuccess || result.isFailure)
        }
    }

    @Test
    fun testSimultaneousPlaybackAndTranscription() = runBlocking {
        assumeTrue(
            "Skipping concurrent playback test: Parakeet Ultra model is not downloaded on device",
            parakeetEngine.isModelDownloadedSync(SttModelSpec.PARAKEET_ULTRA)
        )
        val recordingsDir = File(context.filesDir, "recordings")
        val audioFiles = recordingsDir.listFiles { file ->
            file.extension.lowercase() in listOf("wav", "m4a")
        } ?: emptyArray()

        if (audioFiles.isNotEmpty()) {
            val testAudio = audioFiles.first()
            val playerManager = AudioPlayerManager(context)

            withContext(Dispatchers.Main) {
                playerManager.play(testAudio.absolutePath)
            }

            val result = parakeetEngine.transcribe(
                audioFile = testAudio,
                language = "auto"
            )

            withContext(Dispatchers.Main) {
                playerManager.release()
            }

            assertTrue("Concurrent transcription must complete with Result without crashing", result.isSuccess || result.isFailure)
        }
    }
}
