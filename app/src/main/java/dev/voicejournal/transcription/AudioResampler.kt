package dev.voicejournal.transcription

import android.util.Log
import dev.voicejournal.BuildConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object AudioResampler {
    private const val TAG = "WhisperProfile"
    private const val TARGET_SAMPLE_RATE = 16000
    private const val KERNEL_HALF_WIDTH = 5 // 10-tap Hann-windowed sinc (scaled by 1/cutoff when downsampling)
    private const val TABLE_RESOLUTION = 512

    private val kernelTable: FloatArray by lazy {
        val size = KERNEL_HALF_WIDTH * TABLE_RESOLUTION + 2
        FloatArray(size) { idx ->
            val x = idx.toDouble() / TABLE_RESOLUTION.toDouble()
            if (x >= KERNEL_HALF_WIDTH.toDouble()) {
                0.0f
            } else if (x < 1e-8) {
                1.0f
            } else {
                val piX = PI * x
                val sinc = sin(piX) / piX
                val hann = 0.5 * (1.0 + cos(piX / KERNEL_HALF_WIDTH.toDouble()))
                (sinc * hann).toFloat()
            }
        }
    }

    private fun lookupKernel(dist: Double): Float {
        val tablePos = dist * TABLE_RESOLUTION.toDouble()
        val idx = tablePos.toInt()
        if (idx >= kernelTable.size - 1) return 0.0f
        val frac = (tablePos - idx).toFloat()
        return kernelTable[idx] + frac * (kernelTable[idx + 1] - kernelTable[idx])
    }

    /**
     * Anti-aliased Hann-windowed sinc resampler from [srcSampleRate] to 16000 Hz.
     * Whisper.cpp requires exactly 16000 Hz mono PCM float input.
     */
    fun resampleTo16kHz(samples: FloatArray, srcSampleRate: Int): FloatArray {
        val start = System.currentTimeMillis()
        if (srcSampleRate <= 0) return FloatArray(0)
        if (srcSampleRate == TARGET_SAMPLE_RATE || samples.isEmpty()) {
            logDebug("[Pipeline Profiler] Audio Resampling: 0ms (already 16000 Hz, ${samples.size} samples)")
            return samples
        }

        val ratio = srcSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val targetSize = (samples.size.toDouble() / ratio).toInt()
        if (targetSize <= 0) return FloatArray(0)

        // When downsampling (ratio > 1), scale the sinc filter cutoff to target Nyquist (8 kHz)
        val filterScale = if (ratio > 1.0) 1.0 / ratio else 1.0
        val halfSupport = ceil(KERNEL_HALF_WIDTH.toDouble() / filterScale).toInt()
        val lastSampleIndex = samples.size - 1

        // Force table initialization before entering hot loop
        kernelTable

        val resampled = FloatArray(targetSize)
        for (i in 0 until targetSize) {
            val center = i * ratio
            val centerFloor = floor(center).toInt()
            val jStart = max(0, centerFloor - halfSupport)
            val jEnd = min(lastSampleIndex, centerFloor + halfSupport + 1)

            var sum = 0.0f
            var weightSum = 0.0f
            for (j in jStart..jEnd) {
                val dist = abs(j - center) * filterScale
                if (dist < KERNEL_HALF_WIDTH) {
                    val w = lookupKernel(dist)
                    sum += samples[j] * w
                    weightSum += w
                }
            }
            resampled[i] = if (weightSum > 1e-6f) sum / weightSum else 0.0f
        }

        val duration = System.currentTimeMillis() - start
        logDebug("[Pipeline Profiler] Audio Resampling: ${duration}ms (windowed-sinc ${samples.size} @ ${srcSampleRate}Hz -> ${resampled.size} @ 16000Hz)")
        return resampled
    }

    private fun logDebug(message: String) {
        if (!BuildConfig.DEBUG) return
        try {
            Log.i(TAG, message)
        } catch (_: Throwable) {
            // Safe no-op in unmocked JVM unit tests
        }
    }
}
