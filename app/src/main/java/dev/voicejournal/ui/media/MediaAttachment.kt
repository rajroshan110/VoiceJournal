package dev.voicejournal.ui.media

import androidx.compose.runtime.Immutable
import dev.voicejournal.data.storage.MediaStorageManager
import java.io.File

/**
 * Supported media attachment types rendered by [MediaViewerDialog].
 * Kept extensible so future attachment types (e.g. VIDEO, DOCUMENT) can
 * plug into the viewer contract without refactoring callers.
 */
enum class MediaType {
    IMAGE
}

@Immutable
data class MediaAttachment(
    val id: String,
    val uri: String,
    val type: MediaType = MediaType.IMAGE,
    val displayName: String? = null,
    val placeholderCacheKey: String? = null
)

@Immutable
data class MediaMetadata(
    val fileName: String,
    val mimeType: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val sizeBytes: Long?,
    val lastModifiedMs: Long?,
    val isInternalStorage: Boolean,
    val exists: Boolean
)

@Immutable
data class MediaViewerState(
    val items: List<MediaAttachment>,
    val initialIndex: Int = 0,
    val noteTitle: String? = null,
    val noteTimestampMs: Long? = null,
    val canEdit: Boolean = false
)

fun List<String>.toMediaAttachments(): List<MediaAttachment> {
    return map { path ->
        val fileName = if (path.contains("/")) File(path).name else path
        MediaAttachment(
            id = path,
            uri = path,
            type = MediaType.IMAGE,
            displayName = fileName.takeIf { it.isNotBlank() },
            placeholderCacheKey = MediaStorageManager.mediaMemoryCacheKey(path)
        )
    }
}
