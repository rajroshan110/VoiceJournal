package dev.voicejournal.transcription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class AudioResamplerTest {

    private fun rms(samples: FloatArray, start: Int = 0, end: Int = samples.size): Double {
        if (end <= start) return 0.0
        var sumSq = 0.0
        for (i in start until end) {
            sumSq += samples[i].toDouble() * samples[i].toDouble()
        }
        return sqrt(sumSq / (end - start).toDouble())
    }

    @Test
    fun passthroughAt16kHz_returnsExactArrayInstance() {
        val input = floatArrayOf(0.1f, -0.2f, 0.3f, 0.4f)
        val result = AudioResampler.resampleTo16kHz(input, 16000)
        assertSame(input, result)
    }

    @Test
    fun emptyOrInvalidInputs_returnEmptyArray() {
        val empty = FloatArray(0)
        assertSame(empty, AudioResampler.resampleTo16kHz(empty, 16000))
        assertEquals(0, AudioResampler.resampleTo16kHz(empty, 48000).size)
        assertEquals(0, AudioResampler.resampleTo16kHz(floatArrayOf(0.5f, 0.5f), 0).size)
        assertEquals(0, AudioResampler.resampleTo16kHz(floatArrayOf(0.5f, 0.5f), -44100).size)
    }

    @Test
    fun downsampling44100And48000To16kHz_producesAccurateLengths() {
        val samples48k = FloatArray(48000) { 0.0f } // 1.0 s at 48 kHz
        val outFrom48k = AudioResampler.resampleTo16kHz(samples48k, 48000)
        assertEquals(16000, outFrom48k.size)

        val samples44k = FloatArray(44100) { 0.0f } // 1.0 s at 44.1 kHz
        val outFrom44k = AudioResampler.resampleTo16kHz(samples44k, 44100)
        assertEquals(16000, outFrom44k.size)
    }

    @Test
    fun dcConstantSignal_isPreservedWithinTightTolerance() {
        val dcValue = 0.75f
        for (srcRate in listOf(44100, 48000)) {
            val input = FloatArray(srcRate) { dcValue }
            val output = AudioResampler.resampleTo16kHz(input, srcRate)
            assertEquals(16000, output.size)
            for (i in 100 until output.size - 100) {
                assertTrue(
                    "DC drift at index $i for ${srcRate}Hz: ${output[i]}",
                    abs(output[i] - dcValue) < 1e-4f
                )
            }
        }
    }

    @Test
    fun lowFrequencySine440Hz_isPreservedWithMinimalAttenuation() {
        val srcRate = 48000
        val freq = 440.0
        val input = FloatArray(srcRate) { i ->
            sin(2.0 * PI * freq * i / srcRate).toFloat()
        }

        val output = AudioResampler.resampleTo16kHz(input, srcRate)
        assertEquals(16000, output.size)

        // Compare RMS in steady-state interior (skipping boundary filter transient)
        val inputRms = rms(input, 600, srcRate - 600)
        val outputRms = rms(output, 200, output.size - 200)
        val ratio = outputRms / inputRms

        assertTrue("440Hz tone should be preserved (ratio=$ratio)", ratio > 0.95 && ratio < 1.05)
    }

    @Test
    fun highFrequencyTone12kHzAt48kHz_isStronglyAttenuatedAgainstAliasing() {
        val srcRate = 48000
        val highFreq = 12000.0 // Above 16kHz target Nyquist (8kHz)
        val input = FloatArray(srcRate) { i ->
            sin(2.0 * PI * highFreq * i / srcRate).toFloat()
        }

        val output = AudioResampler.resampleTo16kHz(input, srcRate)
        assertEquals(16000, output.size)

        val inputRms = rms(input, 600, srcRate - 600)
        val outputRms = rms(output, 200, output.size - 200)
        val attenuationRatio = outputRms / inputRms

        assertTrue(
            "12kHz tone above 8kHz Nyquist must be strongly attenuated (ratio=$attenuationRatio)",
            attenuationRatio < 0.05
        )
    }
}
