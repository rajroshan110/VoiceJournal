package dev.voicejournal.audio

import android.content.Context
import dev.voicejournal.domain.model.AudioFormat
import org.json.JSONObject
import java.io.File

/**
 * Atomic on-disk marker tracking an in-progress voice recording so that if the process
 * is killed or the device loses power mid-recording, the raw PCM WAV capture can be
 * repaired and re-attached to its parent note on next launch.
 */
data class ActiveRecordingMarker(
    val entryId: Long,
    val entryUuid: String,
    val wavFilePath: String,
    val requestedFormat: AudioFormat,
    val startedAtMs: Long,
    val isNewEntry: Boolean = false
)

object ActiveRecordingTracker {
    internal const val MARKER_FILE_NAME = "active_recording.json"
    private const val TMP_SUFFIX = ".tmp"

    @Volatile
    private var activeInProcessPath: String? = null

    fun markActiveInProcess(wavFilePath: String?) {
        activeInProcessPath = wavFilePath
    }

    fun isCurrentlyRecordingInProcess(wavFilePath: String): Boolean {
        val active = activeInProcessPath ?: return false
        return active == wavFilePath || File(active).name == File(wavFilePath).name
    }

    private fun markerFile(filesDir: File): File = File(filesDir, MARKER_FILE_NAME)

    fun save(context: Context, marker: ActiveRecordingMarker) {
        save(context.filesDir, marker)
    }

    internal fun save(filesDir: File, marker: ActiveRecordingMarker) {
        try {
            if (!filesDir.exists()) filesDir.mkdirs()
            val json = JSONObject().apply {
                put("entryId", marker.entryId)
                put("entryUuid", marker.entryUuid)
                put("wavFilePath", marker.wavFilePath)
                put("requestedFormat", marker.requestedFormat.name)
                put("startedAtMs", marker.startedAtMs)
                put("isNewEntry", marker.isNewEntry)
            }.toString()

            val target = markerFile(filesDir)
            val tmp = File(filesDir, "$MARKER_FILE_NAME$TMP_SUFFIX")
            tmp.outputStream().use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (_: Exception) {
            // Best-effort marker write; never crash active recording
        }
    }

    fun read(context: Context): ActiveRecordingMarker? {
        return read(context.filesDir)
    }

    internal fun read(filesDir: File): ActiveRecordingMarker? {
        return try {
            val file = markerFile(filesDir)
            if (!file.exists() || file.length() == 0L) return null
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val path = obj.optString("wavFilePath", "")
            if (path.isBlank()) return null
            val formatName = obj.optString("requestedFormat", AudioFormat.WAV_16KHZ.name)
            val format = runCatching { AudioFormat.valueOf(formatName) }
                .getOrDefault(AudioFormat.WAV_16KHZ)
            ActiveRecordingMarker(
                entryId = obj.optLong("entryId", -1L),
                entryUuid = obj.optString("entryUuid", ""),
                wavFilePath = path,
                requestedFormat = format,
                startedAtMs = obj.optLong("startedAtMs", System.currentTimeMillis()),
                isNewEntry = obj.optBoolean("isNewEntry", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clear(context: Context) {
        clear(context.filesDir)
    }

    internal fun clear(filesDir: File) {
        try {
            val target = markerFile(filesDir)
            if (target.exists()) target.delete()
            val tmp = File(filesDir, "$MARKER_FILE_NAME$TMP_SUFFIX")
            if (tmp.exists()) tmp.delete()
        } catch (_: Exception) {}
    }
}
