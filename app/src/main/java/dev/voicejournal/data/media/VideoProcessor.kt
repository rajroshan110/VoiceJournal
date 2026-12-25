package dev.voicejournal.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dev.voicejournal.data.storage.MediaStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface VideoProcessResult {
    data class Success(
        val videoPath: String,
        val thumbnailPath: String?,
        val durationMs: Long,
        val sizeBytes: Long
    ) : VideoProcessResult

    data class TooLong(
        val durationMs: Long,
        val maxDurationMs: Long = VideoProcessor.MAX_VIDEO_DURATION_MS
    ) : VideoProcessResult

    data class InsufficientStorage(
        val requiredBytes: Long,
        val availableBytes: Long
    ) : VideoProcessResult

    data class Error(val message: String) : VideoProcessResult
}

data class VideoProbeInfo(
    val durationMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDegrees: Int,
    val sizeBytes: Long,
    val mimeType: String?
)

@androidx.annotation.OptIn(UnstableApi::class)
object VideoProcessor {

    const val MAX_VIDEO_DURATION_MS = 60_000L
    const val DURATION_TOLERANCE_MS = 500L
    const val MAX_VIDEO_FILE_SIZE_BYTES = 50L * 1024L * 1024L
    const val TARGET_SHORT_SIDE_PX = 720
    private const val MIN_REQUIRED_FREE_BYTES = 100L * 1024L * 1024L
    private const val THUMB_MAX_DIM_PX = 800

    /**
     * Pure validation helper (unit-testable).
     */
    fun isDurationAllowed(durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        return durationMs <= MAX_VIDEO_DURATION_MS + DURATION_TOLERANCE_MS
    }

    /**
     * Pure compression decision helper (unit-testable).
     */
    fun shouldCompress(sizeBytes: Long, mimeType: String?): Boolean {
        val isMp4 = mimeType.equals("video/mp4", ignoreCase = true)
        return sizeBytes > MAX_VIDEO_FILE_SIZE_BYTES || !isMp4
    }

    fun formatDurationShort(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    suspend fun processVideo(
        context: Context,
        uriString: String,
        onProgress: (label: String, progress: Float?) -> Unit = { _, _ -> }
    ): VideoProcessResult {
        val probe = withContext(Dispatchers.IO) { probeVideo(context, uriString) }
            ?: return VideoProcessResult.Error("Could not read video metadata.")

        if (probe.durationMs > MAX_VIDEO_DURATION_MS + DURATION_TOLERANCE_MS) {
            return VideoProcessResult.TooLong(probe.durationMs, MAX_VIDEO_DURATION_MS)
        }

        val requiredBytes = max(probe.sizeBytes * 2L, MIN_REQUIRED_FREE_BYTES)
        val availableBytes = withContext(Dispatchers.IO) { getAvailableBytes(context.filesDir) }
        if (availableBytes in 1L until requiredBytes) {
            return VideoProcessResult.InsufficientStorage(requiredBytes, availableBytes)
        }

        val outputFile = withContext(Dispatchers.IO) { MediaStorageManager.generateVideoFile(context, "mp4") }
        val needsCompression = shouldCompress(probe.sizeBytes, probe.mimeType)

        try {
            if (needsCompression) {
                onProgress("Optimizing video…", 0f)
                val effectiveW = if (probe.rotationDegrees % 180 != 0) probe.heightPx else probe.widthPx
                val effectiveH = if (probe.rotationDegrees % 180 != 0) probe.widthPx else probe.heightPx
                val shortSide = min(effectiveW, effectiveH)
                val targetHeight = if (effectiveH > effectiveW) {
                    // Portrait clip: keep width ~720px (height up to 1280px)
                    (TARGET_SHORT_SIDE_PX * effectiveH.toFloat() / effectiveW.coerceAtLeast(1).toFloat()).roundToInt().coerceAtMost(1280)
                } else {
                    TARGET_SHORT_SIDE_PX
                }
                val transcodeError = transcodeToMp4(
                    context = context,
                    uriString = uriString,
                    outputFile = outputFile,
                    targetHeightPx = if (shortSide > TARGET_SHORT_SIDE_PX) targetHeight else null,
                    onProgress = { pct -> onProgress("Optimizing video…", pct) }
                )
                if (transcodeError != null) {
                    // If compression failed on an already-playable source file, try direct copy as fallback
                    safeDelete(outputFile)
                    if (probe.sizeBytes in 1L..MAX_VIDEO_FILE_SIZE_BYTES) {
                        onProgress("Saving video…", null)
                        val copied = withContext(Dispatchers.IO) { copyToFile(context, uriString, outputFile) }
                        if (!copied) {
                            safeDelete(outputFile)
                            return VideoProcessResult.Error(transcodeError)
                        }
                    } else {
                        return VideoProcessResult.Error(transcodeError)
                    }
                }
            } else {
                onProgress("Adding video…", null)
                val copied = withContext(Dispatchers.IO) { copyToFile(context, uriString, outputFile) }
                if (!copied) {
                    safeDelete(outputFile)
                    return VideoProcessResult.Error("Could not copy video file.")
                }
            }

            if (!outputFile.exists() || outputFile.length() == 0L) {
                safeDelete(outputFile)
                return VideoProcessResult.Error("Video processing produced an empty file.")
            }

            val thumbnailPath = withContext(Dispatchers.IO) {
                extractAndSaveThumbnail(context, outputFile.absolutePath)
            }
            val finalDuration = withContext(Dispatchers.IO) {
                probeVideo(context, outputFile.absolutePath)?.durationMs ?: probe.durationMs
            }

            return VideoProcessResult.Success(
                videoPath = outputFile.absolutePath,
                thumbnailPath = thumbnailPath,
                durationMs = finalDuration,
                sizeBytes = outputFile.length()
            )
        } catch (ce: CancellationException) {
            safeDelete(outputFile)
            throw ce
        } catch (e: Exception) {
            safeDelete(outputFile)
            return VideoProcessResult.Error(e.message ?: "Failed to process video.")
        }
    }

    /**
     * Generates a cached poster thumbnail for an existing internal video file if missing.
     */
    suspend fun ensureThumbnail(context: Context, videoPath: String): String? = withContext(Dispatchers.IO) {
        val videoFile = MediaStorageManager.resolveVideoFile(context, videoPath) ?: return@withContext null
        val candidate = MediaStorageManager.generateThumbnailFile(context, videoFile.nameWithoutExtension)
        if (candidate.exists() && candidate.length() > 0L) {
            return@withContext candidate.absolutePath
        }
        extractAndSaveThumbnail(context, videoFile.absolutePath)
    }

    private suspend fun transcodeToMp4(
        context: Context,
        uriString: String,
        outputFile: File,
        targetHeightPx: Int?,
        onProgress: (Float) -> Unit
    ): String? = withContext(Dispatchers.Main) {
        val inputUri = if (uriString.startsWith("/")) Uri.fromFile(File(uriString)) else Uri.parse(uriString)
        val mediaItem = MediaItem.fromUri(inputUri)
        val effects = if (targetHeightPx != null) {
            Effects(
                emptyList(),
                listOf(Presentation.createForHeight(targetHeightPx))
            )
        } else {
            Effects.EMPTY
        }
        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(effects)
            .build()

        suspendCancellableCoroutine { cont ->
            var progressJob: kotlinx.coroutines.Job? = null
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        progressJob?.cancel()
                        onProgress(1f)
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        progressJob?.cancel()
                        if (cont.isActive) {
                            cont.resume(exportException.message ?: "Failed to optimize video.")
                        }
                    }
                })
                .build()

            try {
                transformer.start(editedMediaItem, outputFile.absolutePath)
            } catch (e: Exception) {
                if (cont.isActive) {
                    cont.resume(e.message ?: "Failed to start video optimizer.")
                }
                return@suspendCancellableCoroutine
            }

            val holder = ProgressHolder()
            progressJob = launch {
                while (isActive && cont.isActive) {
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    delay(120L)
                }
            }

            cont.invokeOnCancellation {
                progressJob?.cancel()
                try {
                    transformer.cancel()
                } catch (_: Exception) {}
                safeDelete(outputFile)
            }
        }
    }

    private fun probeVideo(context: Context, uriString: String): VideoProbeInfo? {
        val retriever = MediaMetadataRetriever()
        return try {
            val isFilePath = uriString.startsWith("/")
            val sizeBytes: Long
            val mimeType: String?
            if (isFilePath) {
                val file = File(uriString)
                if (!file.exists() || file.length() == 0L) return null
                retriever.setDataSource(file.absolutePath)
                sizeBytes = file.length()
                mimeType = MediaStorageManager.resolveVideoMimeType(file)
            } else {
                val uri = Uri.parse(uriString)
                retriever.setDataSource(context, uri)
                sizeBytes = queryUriSize(context, uri)
                mimeType = context.contentResolver.getType(uri)
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            VideoProbeInfo(
                durationMs = durationMs,
                widthPx = width,
                heightPx = height,
                rotationDegrees = rotation,
                sizeBytes = sizeBytes,
                mimeType = mimeType
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractAndSaveThumbnail(context: Context, videoPath: String): String? {
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            retriever.setDataSource(videoPath)
            frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null

            val longest = max(frame.width, frame.height)
            scaled = if (longest > THUMB_MAX_DIM_PX) {
                val ratio = THUMB_MAX_DIM_PX.toFloat() / longest.toFloat()
                val w = (frame.width * ratio).roundToInt().coerceAtLeast(1)
                val h = (frame.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(frame, w, h, true)
            } else {
                frame
            }

            val thumbFile = MediaStorageManager.generateThumbnailFile(context, File(videoPath).nameWithoutExtension)
            thumbFile.outputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)) {
                    safeDelete(thumbFile)
                    return null
                }
            }
            thumbFile.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            if (scaled !== frame) runCatching { scaled?.recycle() }
            runCatching { frame?.recycle() }
            runCatching { retriever.release() }
        }
    }

    private fun copyToFile(context: Context, uriString: String, destFile: File): Boolean {
        return try {
            val input = if (uriString.startsWith("/")) {
                val src = File(uriString)
                if (src.canonicalPath == destFile.canonicalPath) return true
                src.inputStream()
            } else {
                context.contentResolver.openInputStream(Uri.parse(uriString)) ?: return false
            }
            input.use { stream ->
                destFile.outputStream().use { out ->
                    stream.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun queryUriSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun getAvailableBytes(dir: File): Long {
        return runCatching {
            val stat = StatFs(dir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(Long.MAX_VALUE)
    }

    private fun safeDelete(file: File) {
        runCatching { if (file.exists()) file.delete() }
    }
}
