package dev.voicejournal.audio

import java.io.File
import java.io.FileInputStream

/**
 * Encodes a finalized 16kHz 16-bit mono PCM WAV file into an M4A (AAC 128kbps) file
 * atomically via a temporary file so the source WAV stays intact if encoding is interrupted.
 */
object WavToM4aConverter {
    private const val WAV_HEADER_SIZE = 44L
    private const val BUFFER_SIZE = 8192

    fun convert(wavFile: File, targetM4aFile: File): Boolean {
        if (!wavFile.exists() || wavFile.length() <= WAV_HEADER_SIZE) return false
        val tempFile = File(targetM4aFile.parentFile, "${targetM4aFile.name}.tmp")
        var encoder: M4aEncoder? = null
        return try {
            if (tempFile.exists()) tempFile.delete()
            encoder = M4aEncoder().apply { start(tempFile) }
            FileInputStream(wavFile).use { input ->
                var skipped = 0L
                while (skipped < WAV_HEADER_SIZE) {
                    val s = input.skip(WAV_HEADER_SIZE - skipped)
                    if (s <= 0) return false
                    skipped += s
                }
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    // Ensure even byte count for 16-bit PCM frames
                    val aligned = read and 1.inv()
                    if (aligned > 0) {
                        encoder.encodePcmChunk(buffer, aligned)
                    }
                }
            }
            encoder.finish()
            encoder = null

            if (!tempFile.exists() || tempFile.length() == 0L) {
                tempFile.delete()
                return false
            }
            if (targetM4aFile.exists()) targetM4aFile.delete()
            val renamed = tempFile.renameTo(targetM4aFile)
            if (!renamed) {
                tempFile.copyTo(targetM4aFile, overwrite = true)
                tempFile.delete()
            }
            targetM4aFile.exists() && targetM4aFile.length() > 0L
        } catch (_: Exception) {
            try { encoder?.finish() } catch (_: Exception) {}
            try { tempFile.delete() } catch (_: Exception) {}
            false
        }
    }
}
