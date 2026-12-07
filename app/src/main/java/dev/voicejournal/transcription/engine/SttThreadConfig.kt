package dev.voicejournal.transcription.engine

import java.io.File

/**
 * Computes optimal CPU thread counts for on-device sherpa-onnx inference.
 */
object SttThreadConfig {
    private val CPU_DIR_REGEX = Regex("^cpu\\d+$")

    fun calculateNumThreads(availableProcessors: Int = Runtime.getRuntime().availableProcessors()): Int {
        val perfCores = countPerformanceAndMidCores()
        val rawThreads = perfCores ?: availableProcessors
        return rawThreads.coerceIn(2, 6)
    }

    private fun countPerformanceAndMidCores(): Int? {
        return try {
            val cpuRoot = File("/sys/devices/system/cpu")
            if (!cpuRoot.exists() || !cpuRoot.isDirectory) return null
            val freqs = cpuRoot.listFiles { file ->
                file.isDirectory && CPU_DIR_REGEX.matches(file.name)
            }?.mapNotNull { cpuDir ->
                val freqFile = File(cpuDir, "cpufreq/cpuinfo_max_freq")
                if (freqFile.exists() && freqFile.canRead()) {
                    freqFile.readText().trim().toLongOrNull()
                } else {
                    null
                }
            } ?: return null

            if (freqs.size < 2) return null
            val minFreq = freqs.min()
            val maxFreq = freqs.max()
            if (maxFreq > minFreq) {
                freqs.count { it > minFreq }
            } else {
                freqs.size
            }
        } catch (_: Throwable) {
            null
        }
    }
}
