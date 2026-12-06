package dev.voicejournal.transcription.model

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Two-tier on-device Whisper model catalog.
 *
 * - [SMALL_Q5_1]: Fast multilingual model safe for virtually all Android 10+ devices.
 * - [LARGE_V3_TURBO_Q5_0]: High-accuracy multilingual model recommended for 6 GB+ RAM arm64-v8a devices.
 */
enum class WhisperModelSpec(
    val id: String,
    val fileName: String,
    val displayName: String,
    val sizeBytes: Long,
    val sha256: String,
    val downloadUrls: List<String>,
    val minRecommendedRamBytes: Long,
    val version: String
) {
    SMALL_Q5_1(
        id = "small-q5_1",
        fileName = "ggml-small-q5_1.bin",
        displayName = "Whisper Small (Q5)",
        sizeBytes = 190_085_487L,
        sha256 = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
        downloadUrls = listOf(
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin"
        ),
        minRecommendedRamBytes = 3_000_000_000L,
        version = "1.0-small-q5_1"
    ),
    LARGE_V3_TURBO_Q5_0(
        id = "large-v3-turbo-q5_0",
        fileName = "ggml-large-v3-turbo-q5_0.bin",
        displayName = "Whisper Large v3 Turbo (Q5)",
        sizeBytes = 574_041_195L,
        sha256 = "394221709cd5ad1f40c46e6031ca61bce88931e6e088c188294c6d5a55ffa7e2",
        downloadUrls = listOf(
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo-q5_0.bin"
        ),
        minRecommendedRamBytes = 5_500_000_000L,
        version = "1.0-large-v3-turbo-q5_0"
    );

    val expectedSizeBytes: Long
        get() = sizeBytes

    val minValidSizeBytes: Long
        get() = MIN_VALID_MODEL_BYTES

    companion object {
        const val MIN_VALID_MODEL_BYTES = 100_000_000L

        fun fromId(id: String?): WhisperModelSpec? {
            if (id.isNullOrBlank()) return null
            val normalized = id.trim()
            return entries.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
        }
    }
}

/**
 * Recommends the safest default Whisper model for the host device's RAM and CPU ABI,
 * and flags potentially unstable model selections on constrained hardware.
 */
object DeviceCapabilityAdvisor {
    const val LARGE_MODEL_RECOMMENDED_RAM_BYTES = 5_500_000_000L
    const val LOW_MEMORY_WARNING_RAM_BYTES = 4_500_000_000L
    private const val ARM64_ABI = "arm64-v8a"
    private const val ARM32_ABI = "armeabi-v7a"

    fun recommendedModel(totalMemBytes: Long, supportedAbis: List<String>): WhisperModelSpec {
        val hasArm64 = supportedAbis.any { it.equals(ARM64_ABI, ignoreCase = true) }
        return if (hasArm64 && totalMemBytes >= LARGE_MODEL_RECOMMENDED_RAM_BYTES) {
            WhisperModelSpec.LARGE_V3_TURBO_Q5_0
        } else {
            WhisperModelSpec.SMALL_Q5_1
        }
    }

    fun isLowMemoryWarning(
        spec: WhisperModelSpec,
        totalMemBytes: Long,
        supportedAbis: List<String>
    ): Boolean {
        if (spec != WhisperModelSpec.LARGE_V3_TURBO_Q5_0) return false
        val hasArm64 = supportedAbis.any { it.equals(ARM64_ABI, ignoreCase = true) }
        val is32BitOnly = !hasArm64 || supportedAbis.firstOrNull()?.equals(ARM32_ABI, ignoreCase = true) == true
        return totalMemBytes < LOW_MEMORY_WARNING_RAM_BYTES || is32BitOnly
    }

    fun getTotalRamBytes(context: Context): Long {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return 0L
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        return memInfo.totalMem.coerceAtLeast(0L)
    }

    fun getSupportedAbis(): List<String> = Build.SUPPORTED_ABIS?.toList() ?: emptyList()

    fun recommendedModel(context: Context): WhisperModelSpec =
        recommendedModel(getTotalRamBytes(context), getSupportedAbis())

    fun isLowMemoryWarning(context: Context, spec: WhisperModelSpec): Boolean =
        isLowMemoryWarning(spec, getTotalRamBytes(context), getSupportedAbis())
}
