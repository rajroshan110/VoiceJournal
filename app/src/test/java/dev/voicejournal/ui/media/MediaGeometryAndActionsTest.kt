package dev.voicejournal.ui.media

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import dev.voicejournal.data.local.db.entity.EntryImageEntity
import dev.voicejournal.data.local.db.entity.JournalEntryEntity
import dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages
import dev.voicejournal.data.mapper.toDomain
import dev.voicejournal.data.storage.MediaStorageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaGeometryAndActionsTest {

    @Test
    fun `computeFittedImageSize fits landscape image inside portrait container`() {
        val container = Size(1000f, 2000f)
        val fitted = MediaGeometry.computeFittedImageSize(container, 4000f, 2000f)
        assertEquals(1000f, fitted.width, 0.01f)
        assertEquals(500f, fitted.height, 0.01f)
    }

    @Test
    fun `computeFittedImageSize fits portrait image inside landscape container`() {
        val container = Size(2000f, 1000f)
        val fitted = MediaGeometry.computeFittedImageSize(container, 1000f, 2000f)
        assertEquals(500f, fitted.width, 0.01f)
        assertEquals(1000f, fitted.height, 0.01f)
    }

    @Test
    fun `clampPanOffset prevents panning vertically into letterbox void when scaled height fits`() {
        val container = Size(1000f, 2000f)
        val fitted = Size(1000f, 500f) // landscape image letterboxed vertically
        val clamped = MediaGeometry.clampPanOffset(
            offset = Offset(9999f, 500f),
            containerSize = container,
            fittedImageSize = fitted,
            scale = 2f // scaled is 2000x1000 -> horizontal maxPan=500, vertical maxPan=0
        )
        assertEquals(500f, clamped.x, 0.01f)
        assertEquals(0f, clamped.y, 0.01f)
    }

    @Test
    fun `computeDoubleTapOffset zooms toward tapped quadrant and clamps`() {
        val container = Size(1000f, 1000f)
        val fitted = Size(1000f, 1000f)
        val tapTopLeft = Offset(100f, 100f)
        val target = MediaGeometry.computeDoubleTapOffset(tapTopLeft, container, fitted, targetScale = 2.5f)
        // Center is (500,500), raw is (400,400)*1.5=(600,600), maxPan=(2500-1000)/2=750
        assertEquals(600f, target.x, 0.01f)
        assertEquals(600f, target.y, 0.01f)

        val reset = MediaGeometry.computeDoubleTapOffset(tapTopLeft, container, fitted, targetScale = 1f)
        assertEquals(Offset.Zero, reset)
    }

    @Test
    fun `dismiss alpha and scale decrease smoothly with vertical drag`() {
        val threshold = 300f
        assertEquals(0.96f, MediaGeometry.computeDismissScrimAlpha(0f, threshold), 0.001f)
        assertEquals(1f, MediaGeometry.computeDismissScale(0f, threshold), 0.001f)
        assertTrue(MediaGeometry.computeDismissScrimAlpha(threshold, threshold) < 0.7f)
        assertTrue(MediaGeometry.computeDismissScale(threshold, threshold) < 0.96f)
        assertEquals(0.25f, MediaGeometry.computeDismissScrimAlpha(5000f, threshold), 0.001f)
        assertEquals(0.86f, MediaGeometry.computeDismissScale(5000f, threshold), 0.001f)
    }

    @Test
    fun `formatFileSize and formatAspectRatio format common values`() {
        assertEquals("512 B", MediaFileActions.formatFileSize(512L))
        assertEquals("2.0 KB", MediaFileActions.formatFileSize(2048L))
        assertEquals("1.50 MB", MediaFileActions.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("16:9", MediaFileActions.formatAspectRatio(1920, 1080))
        assertEquals("4:3", MediaFileActions.formatAspectRatio(4000, 3000))
        assertEquals("1:1", MediaFileActions.formatAspectRatio(1080, 1080))
        assertEquals("png", MediaFileActions.extensionForMime("image/png"))
        assertEquals("webp", MediaFileActions.extensionForMime("image/webp"))
        assertEquals("jpg", MediaFileActions.extensionForMime("image/jpeg"))
    }

    @Test
    fun `EntryMapper sorts images deterministically by displayOrder`() {
        val relation = EntryWithTagsAndImages(
            entry = JournalEntryEntity(
                id = 1L,
                createdAt = 1000L,
                updatedAt = 2000L,
                title = "Test",
                audioPath = "",
                audioFormat = "m4a",
                duration = 0L,
                transcript = null,
                userText = "body",
                moodEmoji = null,
                hasTranscript = false
            ),
            tags = emptyList(),
            images = listOf(
                EntryImageEntity(id = 3L, entryId = 1L, imagePath = "/c.jpg", displayOrder = 2, uuid = "u3"),
                EntryImageEntity(id = 1L, entryId = 1L, imagePath = "/a.jpg", displayOrder = 0, uuid = "u1"),
                EntryImageEntity(id = 2L, entryId = 1L, imagePath = "/b.jpg", displayOrder = 1, uuid = "u2")
            )
        )

        val domain = relation.toDomain()
        assertEquals(listOf("/a.jpg", "/b.jpg", "/c.jpg"), domain.images.map { it.imagePath })
        assertEquals(listOf("u1", "u2", "u3"), domain.images.map { it.uuid })
    }

    @Test
    fun `toMediaAttachments preserves order and builds shared memory cache keys`() {
        val paths = listOf("/files/images/one.jpg", "/files/images/two.png")
        val attachments = paths.toMediaAttachments()
        assertEquals(2, attachments.size)
        assertEquals("one.jpg", attachments[0].displayName)
        assertEquals(MediaStorageManager.mediaMemoryCacheKey("/files/images/one.jpg"), attachments[0].placeholderCacheKey)
        assertEquals(MediaType.IMAGE, attachments[1].type)
    }
}
