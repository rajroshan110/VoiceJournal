package dev.voicejournal.data.media

import dev.voicejournal.data.local.db.entity.EntryImageEntity
import dev.voicejournal.data.mapper.toDomain
import dev.voicejournal.data.mapper.toEntity
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.domain.model.EntryImage
import dev.voicejournal.ui.media.MediaFileActions
import dev.voicejournal.ui.media.MediaType
import dev.voicejournal.ui.media.toMediaAttachments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VideoAttachmentTest {

    @Test
    fun `isDurationAllowed enforces 60s cap with 500ms tolerance`() {
        assertFalse(VideoProcessor.isDurationAllowed(0L))
        assertFalse(VideoProcessor.isDurationAllowed(-100L))
        assertTrue(VideoProcessor.isDurationAllowed(15_000L))
        assertTrue(VideoProcessor.isDurationAllowed(60_000L))
        assertTrue(VideoProcessor.isDurationAllowed(60_500L))
        assertFalse(VideoProcessor.isDurationAllowed(60_501L))
        assertFalse(VideoProcessor.isDurationAllowed(90_000L))
    }

    @Test
    fun `shouldCompress triggers for oversized MP4 or non-MP4 containers`() {
        val fiftyMb = 50L * 1024L * 1024L
        assertFalse(VideoProcessor.shouldCompress(12L * 1024L * 1024L, "video/mp4"))
        assertFalse(VideoProcessor.shouldCompress(fiftyMb, "video/mp4"))
        assertTrue(VideoProcessor.shouldCompress(fiftyMb + 1L, "video/mp4"))
        assertTrue(VideoProcessor.shouldCompress(10L * 1024L * 1024L, "video/quicktime"))
        assertTrue(VideoProcessor.shouldCompress(10L * 1024L * 1024L, "video/webm"))
    }

    @Test
    fun `formatDurationShort renders mm ss`() {
        assertEquals("0:00", VideoProcessor.formatDurationShort(0L))
        assertEquals("0:09", VideoProcessor.formatDurationShort(9_000L))
        assertEquals("0:45", VideoProcessor.formatDurationShort(45_200L))
        assertEquals("1:00", VideoProcessor.formatDurationShort(60_000L))
        assertEquals("1:24", VideoProcessor.formatDurationShort(84_000L))
    }

    @Test
    fun `MediaStorageManager recognizes video extensions and MIME types`() {
        assertTrue(MediaStorageManager.isVideoPath("/files/videos/clip.mp4"))
        assertTrue(MediaStorageManager.isVideoPath("/files/videos/clip.MOV"))
        assertTrue(MediaStorageManager.isVideoPath("/files/videos/clip.webm"))
        assertTrue(MediaStorageManager.isVideoPath("/files/videos/clip.mkv"))
        assertFalse(MediaStorageManager.isVideoPath("/files/images/photo.jpg"))
        assertFalse(MediaStorageManager.isVideoPath("/files/images/photo.png"))

        assertEquals("video/mp4", MediaStorageManager.resolveVideoMimeType(File("a.mp4")))
        assertEquals("video/quicktime", MediaStorageManager.resolveVideoMimeType(File("a.mov")))
        assertEquals("video/webm", MediaStorageManager.resolveVideoMimeType(File("a.webm")))
        assertEquals("video/x-matroska", MediaStorageManager.resolveVideoMimeType(File("a.mkv")))

        assertEquals("mp4", MediaFileActions.extensionForMime("video/mp4"))
        assertEquals("mov", MediaFileActions.extensionForMime("video/quicktime"))
        assertEquals("webm", MediaFileActions.extensionForMime("video/webm"))
    }

    @Test
    fun `EntryMapper round-trips video metadata fields`() {
        val entity = EntryImageEntity(
            id = 5L,
            entryId = 2L,
            imagePath = "/files/videos/v1.mp4",
            displayOrder = 1,
            uuid = "11111111-1111-1111-1111-111111111111",
            mediaType = "video",
            durationMs = 24_500L,
            thumbnailPath = "/files/media_thumbs/v1_thumb.jpg"
        )
        val domain = entity.toDomain()
        assertTrue(domain.isVideo)
        assertEquals(24_500L, domain.durationMs)
        assertEquals("/files/media_thumbs/v1_thumb.jpg", domain.thumbnailPath)

        val back = domain.toEntity(2L)
        assertEquals("video", back.mediaType)
        assertEquals(24_500L, back.durationMs)
        assertEquals("/files/media_thumbs/v1_thumb.jpg", back.thumbnailPath)
    }

    @Test
    fun `EntryImage list maps to MediaAttachment using thumbnail for video preview`() {
        val items = listOf(
            EntryImage(
                entryId = 1L,
                imagePath = "/files/images/p1.jpg",
                displayOrder = 0,
                uuid = "u-img",
                mediaType = EntryImage.MEDIA_TYPE_IMAGE
            ),
            EntryImage(
                entryId = 1L,
                imagePath = "/files/videos/v1.mp4",
                displayOrder = 1,
                uuid = "u-vid",
                mediaType = EntryImage.MEDIA_TYPE_VIDEO,
                durationMs = 12_000L,
                thumbnailPath = "/files/media_thumbs/v1_thumb.jpg"
            )
        )

        val attachments = items.toMediaAttachments()
        assertEquals(MediaType.IMAGE, attachments[0].type)
        assertEquals("/files/images/p1.jpg", attachments[0].previewUri)

        assertEquals(MediaType.VIDEO, attachments[1].type)
        assertEquals(12_000L, attachments[1].durationMs)
        assertEquals("/files/media_thumbs/v1_thumb.jpg", attachments[1].previewUri)
        assertEquals(
            MediaStorageManager.mediaMemoryCacheKey("/files/media_thumbs/v1_thumb.jpg"),
            attachments[1].placeholderCacheKey
        )
    }
}
