package dev.voicejournal.ui.journal.components

import dev.voicejournal.domain.model.JournalEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class JournalTimelineGrouperTest {

    private val zone: ZoneId = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.of(2026, 12, 16)

    private fun entry(
        id: Long,
        createdDate: LocalDate,
        updatedDate: LocalDate = createdDate,
        isPinned: Boolean = false
    ): JournalEntry {
        return JournalEntry(
            id = id,
            createdAt = createdDate.atTime(10, 0).atZone(zone).toInstant().toEpochMilli(),
            updatedAt = updatedDate.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            isPinned = isPinned
        )
    }

    @Test
    fun `empty entries returns empty list`() {
        assertTrue(JournalTimelineGrouper.groupEntries(emptyList(), SortOption.CREATED_DESC, today, zone).isEmpty())
    }

    @Test
    fun `groups pinned first and buckets temporal sections accurately`() {
        val entries = listOf(
            entry(1L, today.minusMonths(2), isPinned = true),
            entry(2L, today),
            entry(3L, today.minusDays(1)),
            entry(4L, today.minusDays(4)),
            entry(5L, today.minusDays(10)),
            entry(6L, today.minusMonths(1))
        )

        val feed = JournalTimelineGrouper.groupEntries(entries, SortOption.CREATED_DESC, today, zone)
        val headers = feed.filterIsInstance<JournalFeedItem.SectionHeader>().map { it.title to it.count }

        assertEquals(
            listOf(
                "Pinned" to 1,
                "Today" to 1,
                "Yesterday" to 1,
                "This Week" to 1,
                "Earlier This Month" to 1,
                "November 2026" to 1
            ),
            headers
        )
    }

    @Test
    fun `uses updatedAt when SortOption is MODIFIED_DESC`() {
        val entries = listOf(
            entry(1L, createdDate = today.minusMonths(3), updatedDate = today)
        )

        val feed = JournalTimelineGrouper.groupEntries(entries, SortOption.MODIFIED_DESC, today, zone)
        val header = feed.filterIsInstance<JournalFeedItem.SectionHeader>().single()
        assertEquals("Today", header.title)
    }
}
