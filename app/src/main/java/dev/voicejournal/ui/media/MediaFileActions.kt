package dev.voicejournal.ui.media

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.ui.util.AppLockStateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Centralized, IO-safe file actions for attached photo and video items.
 * All external intent launches notify [AppLockStateManager] so returning
 * from a share sheet or external viewer does not spuriously engage App Lock.
 */
object MediaFileActions {

    private const val IMAGE_GALLERY_RELATIVE_PATH = "Pictures/VoiceJournal"
    private const val VIDEO_GALLERY_RELATIVE_PATH = "Movies/VoiceJournal"

    fun shareMedia(context: Context, attachment: MediaAttachment): Boolean {
        val resolved = resolveShareableUriAndMime(context, attachment) ?: run {
            Toast.makeText(context, "Unable to access this media file", Toast.LENGTH_SHORT).show()
            return false
        }
        val (uri, mimeType) = resolved
        val label = attachment.displayName ?: if (attachment.isVideo) "Shared video" else "Shared photo"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, label, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            AppLockStateManager.notifySystemPickerLaunched()
            context.startActivity(
                Intent.createChooser(intent, if (attachment.isVideo) "Share Video" else "Share Photo")
            )
            true
        } catch (_: Exception) {
            AppLockStateManager.clearTransientPicker()
            Toast.makeText(context, "Unable to open share menu", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun openExternally(context: Context, attachment: MediaAttachment): Boolean {
        val resolved = resolveShareableUriAndMime(context, attachment) ?: run {
            Toast.makeText(context, "Unable to access this media file", Toast.LENGTH_SHORT).show()
            return false
        }
        val (uri, mimeType) = resolved
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            AppLockStateManager.notifySystemPickerLaunched()
            context.startActivity(Intent.createChooser(intent, "Open with"))
            true
        } catch (_: Exception) {
            AppLockStateManager.clearTransientPicker()
            Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
            false
        }
    }

    suspend fun saveImageToGallery(
        context: Context,
        attachment: MediaAttachment
    ): Result<String> = saveMediaToGallery(context, attachment)

    suspend fun saveMediaToGallery(
        context: Context,
        attachment: MediaAttachment
    ): Result<String> = withContext(Dispatchers.IO) {
        if (attachment.isVideo) {
            saveVideoToGalleryInternal(context, attachment)
        } else {
            saveImageToGalleryInternal(context, attachment)
        }
    }

    private fun saveImageToGalleryInternal(
        context: Context,
        attachment: MediaAttachment
    ): Result<String> = runCatching {
        val file = MediaStorageManager.resolveImageFile(context, attachment.uri)
        val mimeType = file?.let { MediaStorageManager.resolveImageMimeType(it) } ?: "image/jpeg"
        val ext = extensionForMime(mimeType)
        val rawName = attachment.displayName
            ?.takeIf { it.isNotBlank() }
            ?.substringBeforeLast('.')
            ?.ifBlank { null }
            ?: "VoiceJournal_${System.currentTimeMillis()}"
        val displayName = "${rawName}.$ext"

        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/VoiceJournal")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val insertedUri = resolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ) ?: error("Could not create gallery entry")

        try {
            val inputStream = file?.inputStream()
                ?: resolver.openInputStream(Uri.parse(attachment.uri))
                ?: error("Source photo file is missing")

            inputStream.use { input ->
                val output = resolver.openOutputStream(insertedUri)
                    ?: error("Could not open gallery output stream")
                output.use { out ->
                    input.copyTo(out)
                }
            }

            contentValues.clear()
            contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(insertedUri, contentValues, null, null)
            IMAGE_GALLERY_RELATIVE_PATH
        } catch (e: Exception) {
            resolver.delete(insertedUri, null, null)
            throw e
        }
    }

    private fun saveVideoToGalleryInternal(
        context: Context,
        attachment: MediaAttachment
    ): Result<String> = runCatching {
        val file = MediaStorageManager.resolveVideoFile(context, attachment.uri)
        val mimeType = file?.let { MediaStorageManager.resolveVideoMimeType(it) } ?: "video/mp4"
        val ext = extensionForMime(mimeType)
        val rawName = attachment.displayName
            ?.takeIf { it.isNotBlank() }
            ?.substringBeforeLast('.')
            ?.ifBlank { null }
            ?: "VoiceJournal_${System.currentTimeMillis()}"
        val displayName = "${rawName}.$ext"

        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType)
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VoiceJournal")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val insertedUri = resolver.insert(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ) ?: error("Could not create video gallery entry")

        try {
            val inputStream = file?.inputStream()
                ?: resolver.openInputStream(Uri.parse(attachment.uri))
                ?: error("Source video file is missing")

            inputStream.use { input ->
                val output = resolver.openOutputStream(insertedUri)
                    ?: error("Could not open video output stream")
                output.use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }

            contentValues.clear()
            contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(insertedUri, contentValues, null, null)
            VIDEO_GALLERY_RELATIVE_PATH
        } catch (e: Exception) {
            resolver.delete(insertedUri, null, null)
            throw e
        }
    }

    suspend fun inspectMetadata(
        context: Context,
        attachment: MediaAttachment
    ): MediaMetadata = withContext(Dispatchers.IO) {
        if (attachment.isVideo) {
            inspectVideoMetadata(context, attachment)
        } else {
            inspectImageMetadata(context, attachment)
        }
    }

    private fun inspectVideoMetadata(
        context: Context,
        attachment: MediaAttachment
    ): MediaMetadata {
        val file = MediaStorageManager.resolveVideoFile(context, attachment.uri)
        val isInternal = MediaStorageManager.isInternalMedia(context, file?.absolutePath ?: attachment.uri)
        val retriever = MediaMetadataRetriever()
        return try {
            if (file != null && file.exists() && file.length() > 0L) {
                retriever.setDataSource(file.absolutePath)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: attachment.durationMs
                MediaMetadata(
                    fileName = attachment.displayName?.takeIf { it.isNotBlank() } ?: file.name,
                    mimeType = MediaStorageManager.resolveVideoMimeType(file),
                    widthPx = w,
                    heightPx = h,
                    sizeBytes = file.length(),
                    lastModifiedMs = file.lastModified().takeIf { it > 0L },
                    isInternalStorage = isInternal,
                    exists = true,
                    durationMs = dur
                )
            } else {
                MediaMetadata(
                    fileName = attachment.displayName ?: attachment.uri.substringAfterLast('/'),
                    mimeType = "video/mp4",
                    widthPx = null,
                    heightPx = null,
                    sizeBytes = null,
                    lastModifiedMs = null,
                    isInternalStorage = false,
                    exists = false,
                    durationMs = attachment.durationMs
                )
            }
        } catch (_: Exception) {
            MediaMetadata(
                fileName = attachment.displayName ?: attachment.uri.substringAfterLast('/'),
                mimeType = file?.let { MediaStorageManager.resolveVideoMimeType(it) } ?: "video/mp4",
                widthPx = null,
                heightPx = null,
                sizeBytes = file?.length(),
                lastModifiedMs = file?.lastModified()?.takeIf { it > 0L },
                isInternalStorage = isInternal,
                exists = file?.exists() == true,
                durationMs = attachment.durationMs
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun inspectImageMetadata(
        context: Context,
        attachment: MediaAttachment
    ): MediaMetadata {
        val file = MediaStorageManager.resolveImageFile(context, attachment.uri)
        val isInternal = MediaStorageManager.isInternalMedia(context, file?.absolutePath ?: attachment.uri)

        return if (file != null && file.exists() && file.length() > 0L) {
            val bounds = decodeImageBounds(file)
            MediaMetadata(
                fileName = attachment.displayName?.takeIf { it.isNotBlank() } ?: file.name,
                mimeType = MediaStorageManager.resolveImageMimeType(file),
                widthPx = bounds?.first,
                heightPx = bounds?.second,
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified().takeIf { it > 0L },
                isInternalStorage = isInternal,
                exists = true
            )
        } else {
            val uri = runCatching { Uri.parse(attachment.uri) }.getOrNull()
            val resolver = context.contentResolver
            val mime = uri?.let { runCatching { resolver.getType(it) }.getOrNull() } ?: "image/*"
            val bounds = uri?.let {
                runCatching {
                    resolver.openInputStream(it)?.use { stream ->
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeStream(stream, null, options)
                        if (options.outWidth > 0 && options.outHeight > 0) {
                            options.outWidth to options.outHeight
                        } else null
                    }
                }.getOrNull()
            }
            MediaMetadata(
                fileName = attachment.displayName ?: attachment.uri.substringAfterLast('/'),
                mimeType = mime,
                widthPx = bounds?.first,
                heightPx = bounds?.second,
                sizeBytes = null,
                lastModifiedMs = null,
                isInternalStorage = false,
                exists = bounds != null
            )
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "Unknown"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    fun formatAspectRatio(widthPx: Int, heightPx: Int): String? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val gcd = computeGcd(widthPx, heightPx)
        val rw = widthPx / gcd
        val rh = heightPx / gcd
        if (rw <= 32 && rh <= 32) {
            return "$rw:$rh"
        }
        val ratio = widthPx.toFloat() / heightPx.toFloat()
        return when {
            abs(ratio - 1f) < 0.03f -> "1:1"
            abs(ratio - 4f / 3f) < 0.05f -> "4:3"
            abs(ratio - 3f / 4f) < 0.05f -> "3:4"
            abs(ratio - 16f / 9f) < 0.05f -> "16:9"
            abs(ratio - 9f / 16f) < 0.05f -> "9:16"
            abs(ratio - 3f / 2f) < 0.05f -> "3:2"
            abs(ratio - 2f / 3f) < 0.05f -> "2:3"
            else -> String.format(Locale.US, "%.2f:1", ratio)
        }
    }

    internal fun extensionForMime(mimeType: String): String {
        return when (mimeType.lowercase(Locale.US)) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            "image/gif" -> "gif"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "video/3gpp" -> "3gp"
            "video/mp4" -> "mp4"
            else -> "jpg"
        }
    }

    private fun resolveShareableUriAndMime(context: Context, attachment: MediaAttachment): Pair<Uri, String>? {
        val file = if (attachment.isVideo) {
            MediaStorageManager.resolveVideoFile(context, attachment.uri)
        } else {
            MediaStorageManager.resolveImageFile(context, attachment.uri)
        }
        if (file != null) {
            val authority = "${context.packageName}.fileprovider"
            val uri = try {
                FileProvider.getUriForFile(context, authority, file)
            } catch (_: IllegalArgumentException) {
                return null
            }
            val mime = if (attachment.isVideo) {
                MediaStorageManager.resolveVideoMimeType(file)
            } else {
                MediaStorageManager.resolveImageMimeType(file)
            }
            return uri to mime
        }
        val parsed = runCatching { Uri.parse(attachment.uri) }.getOrNull() ?: return null
        if (parsed.scheme == "content") {
            val mime = context.contentResolver.getType(parsed) ?: if (attachment.isVideo) "video/*" else "image/*"
            return parsed to mime
        }
        return null
    }

    private fun decodeImageBounds(file: File): Pair<Int, Int>? {
        return runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            file.inputStream().use { BitmapFactory.decodeStream(it, null, options) }
            if (options.outWidth > 0 && options.outHeight > 0) {
                options.outWidth to options.outHeight
            } else {
                null
            }
        }.getOrNull()
    }

    private fun computeGcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x.coerceAtLeast(1)
    }
}
