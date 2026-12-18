package dev.voicejournal.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioWaveformExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `downsampleLiveSamples produces 64 bounded values and distinguishes silence from speech`() {
        val samples = MutableList(128) { idx ->
            if (idx < 64) 0.0f else 0.75f
        }
        val result = AudioWaveformExtractor.downsampleLiveSamples(samples, 64)

        assertEquals(64, result.size)
        assertTrue(result.all { it in 10..100 })
        val firstHalfAvg = result.take(32).map { it.toInt() }.average()
        val secondHalfAvg = result.drop(32).map { it.toInt() }.average()
        assertTrue("Expected loud second half ($secondHalfAvg) > silent first half ($firstHalfAvg)", secondHalfAvg > firstHalfAvg + 40.0)
    }

    @Test
    fun `extractWav parses valid PCM wav and preserves dynamic contour`() {
        val wavFile = tempFolder.newFile("sample.wav")
        writeTestWav(wavFile, totalSamples = 16000)

        val result = AudioWaveformExtractor.extractWav(wavFile, 64)

        assertEquals(64, result.size)
        assertTrue(result.all { it in 10..100 })
        val quietStart = result.take(16).map { it.toInt() }.average()
        val loudEnd = result.takeLast(16).map { it.toInt() }.average()
        assertTrue("Expected loud end ($loudEnd) > quiet start ($quietStart)", loudEnd > quietStart + 30.0)
    }

    @Test
    fun `normalizePcmRmsToBytes preserves dynamic valleys on high-floor signals`() {
        val highFloor = FloatArray(64) { idx ->
            if (idx % 4 == 0) 0.65f else 0.35f
        }
        val result = AudioWaveformExtractor.normalizePcmRmsToBytes(highFloor)

        assertEquals(64, result.size)
        val minVal = result.minOrNull()?.toInt() ?: 100
        val maxVal = result.maxOrNull()?.toInt() ?: 0
        assertTrue("Expected dynamic valley ($minVal) < 30", minVal < 30)
        assertTrue("Expected dynamic peak ($maxVal) > 85", maxVal > 85)
    }

    @Test
    fun `needsDynamicReextract flags empty or saturated waveforms`() {
        assertTrue(AudioWaveformExtractor.needsDynamicReextract(emptyList()))
        assertTrue(AudioWaveformExtractor.needsDynamicReextract(List(64) { 75.toByte() }))
        assertTrue(!AudioWaveformExtractor.needsDynamicReextract(List(64) { idx -> if (idx % 2 == 0) 15 else 90 }))
    }

    @Test
    fun `fillEmptyBuckets interpolates sparse frames cleanly`() {
        val rms = floatArrayOf(0.2f, 0f, 0.8f, 0f)
        val counts = longArrayOf(10L, 0L, 10L, 0L)
        val filled = AudioWaveformExtractor.fillEmptyBuckets(rms, counts)

        assertEquals(0.2f, filled[0], 0.001f)
        assertEquals(0.5f, filled[1], 0.001f)
        assertEquals(0.8f, filled[2], 0.001f)
        assertEquals(0.8f, filled[3], 0.001f)
    }

    @Test
    fun `extractWav returns empty list on missing or corrupt file`() {
        val missing = File(tempFolder.root, "does_not_exist.wav")
        assertTrue(AudioWaveformExtractor.extractWav(missing, 64).isEmpty())

        val corrupt = tempFolder.newFile("corrupt.wav")
        corrupt.writeText("NOT_A_WAV")
        assertTrue(AudioWaveformExtractor.extractWav(corrupt, 64).isEmpty())
    }

    private fun writeTestWav(file: File, totalSamples: Int) {
        val dataSize = totalSamples * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // mono
            putInt(16000) // sample rate
            putInt(32000) // byte rate
            putShort(2) // block align
            putShort(16) // bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmOut = ByteArrayOutputStream(dataSize)
        val sampleBuf = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            val amplitude = if (i < totalSamples / 2) 0 else ((i % 40) * 600).coerceAtMost(24000)
            sampleBuf.clear()
            sampleBuf.putShort(amplitude.toShort())
            pcmOut.write(sampleBuf.array())
        }

        file.writeBytes(header + pcmOut.toByteArray())
    }
}
