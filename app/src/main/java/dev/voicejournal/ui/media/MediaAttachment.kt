package dev.voicejournal.ui.media

import androidx.compose.runtime.Immutable
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.domain.model.EntryImage
import java.io.File

/**
 * Supported media attachment types rendered by [MediaViewerDialog].
 */
enum class MediaType {
    IMAGE,
    VIDEO
}

@Immutable
data class MediaAttachment(
    val id: String,
    val uri: String,
    val type: MediaType = MediaType.IMAGE,
    val displayName: String? = null,
    val placeholderCacheKey: String? = null,
    val durationMs: Long? = null,
    val thumbnailUri: String? = null
) {
    val isVideo: Boolean get() = type == MediaType.VIDEO
    val previewUri: String get() = thumbnailUri?.takeIf { it.isNotBlank() } ?: uri
}

@Immutable
data class MediaMetadata(
    val fileName: String,
    val mimeType: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val sizeBytes: Long?,
    val lastModifiedMs: Long?,
    val isInternalStorage: Boolean,
    val exists: Boolean,
    val durationMs: Long? = null
)

@Immutable
data class MediaViewerState(
    val items: List<MediaAttachment>,
    val initialIndex: Int = 0,
    val noteTitle: String? = null,
    val noteTimestampMs: Long? = null,
    val canEdit: Boolean = false
)

fun List<EntryImage>.toMediaAttachments(): List<MediaAttachment> {
    return map { item ->
        val isVideo = item.isVideo || MediaStorageManager.isVideoPath(item.imagePath)
        val fileName = if (item.imagePath.contains("/")) File(item.imagePath).name else item.imagePath
        val preview = item.thumbnailPath?.takeIf { it.isNotBlank() } ?: item.imagePath
        MediaAttachment(
            id = item.uuid.ifBlank { item.imagePath },
            uri = item.imagePath,
            type = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
            displayName = fileName.takeIf { it.isNotBlank() },
            placeholderCacheKey = MediaStorageManager.mediaMemoryCacheKey(preview),
            durationMs = item.durationMs,
            thumbnailUri = item.thumbnailPath
        )
    }
}

@JvmName("stringPathsToMediaAttachments")
fun List<String>.toMediaAttachments(): List<MediaAttachment> {
    return map { path ->
        val isVideo = MediaStorageManager.isVideoPath(path)
        val fileName = if (path.contains("/")) File(path).name else path
        MediaAttachment(
            id = path,
            uri = path,
            type = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
            displayName = fileName.takeIf { it.isNotBlank() },
            placeholderCacheKey = MediaStorageManager.mediaMemoryCacheKey(path)
        )
    }
}
