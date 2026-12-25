package dev.voicejournal.domain.model

import androidx.compose.runtime.Immutable
import java.util.UUID

@Immutable
data class EntryImage(
    val id: Long = 0,
    val entryId: Long,
    val imagePath: String,
    val displayOrder: Int,
    val uuid: String = UUID.randomUUID().toString(),
    val mediaType: String = MEDIA_TYPE_IMAGE,
    val durationMs: Long? = null,
    val thumbnailPath: String? = null
) {
    val isVideo: Boolean get() = mediaType == MEDIA_TYPE_VIDEO

    companion object {
        const val MEDIA_TYPE_IMAGE = "image"
        const val MEDIA_TYPE_VIDEO = "video"
    }
}
