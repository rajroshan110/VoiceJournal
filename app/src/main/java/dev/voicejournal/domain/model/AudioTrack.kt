package dev.voicejournal.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class AudioTrack(
    val id: String = java.util.UUID.randomUUID().toString(),
    val path: String,
    val durationMs: Long = 0L,
    val transcript: String? = null,
    val transcriptCreatedAt: Long? = null,
    val transcriptModel: String? = null,
    val transcriptLanguage: String? = null,
    val transcriptVersion: String? = null,
    val isTranscriptionFailed: Boolean = false,
    val rawWaveformAmplitudes: List<Byte> = emptyList()
) {
    val uuid: String get() = id

    val waveformAmplitudes: List<Byte> by lazy {
        when {
            rawWaveformAmplitudes.size == 64 -> rawWaveformAmplitudes
            rawWaveformAmplitudes.isNotEmpty() -> {
                val targetCount = 64
                List(targetCount) { idx ->
                    val srcIdx = (idx * rawWaveformAmplitudes.size) / targetCount
                    rawWaveformAmplitudes[srcIdx]
                }
            }
            else -> {
                // Quiet neutral contour while real amplitudes are extracted lazily
                List(64) { i ->
                    val subtle = kotlin.math.sin((i + id.hashCode()).toDouble() * 0.45) * 6 + 22
                    subtle.coerceIn(14.0, 32.0).toInt().toByte()
                }
            }
        }
    }
}
