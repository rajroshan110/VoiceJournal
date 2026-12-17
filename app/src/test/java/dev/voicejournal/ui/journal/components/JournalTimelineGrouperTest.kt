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
        createdDate: LocalDate = today,
        isPinned: Boolean = false
    ): JournalEntry {
        val millis = createdDate.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        return JournalEntry(
            id = id,
            createdAt = millis,
            updatedAt = millis,
            isPinned = isPinned
        )
    }

    @Test
    fun `empty entries returns empty list`() {
        assertTrue(JournalTimelineGrouper.groupEntries(emptyList()).isEmpty())
    }

    @Test
    fun `groups pinned entries under Pinned and unpinned entries under All`() {
        val entries = listOf(
            entry(1L, today.minusMonths(2), isPinned = true),
            entry(2L, today.minusDays(1), isPinned = true),
            entry(3L, today),
            entry(4L, today.minusDays(1)),
            entry(5L, today.minusDays(10))
        )

        val feed = JournalTimelineGrouper.groupEntries(entries)
        val headers = feed.filterIsInstance<JournalFeedItem.SectionHeader>().map { it.title to it.count }

        assertEquals(listOf("Pinned" to 2, "All" to 3), headers)
        assertEquals(
            listOf("hdr_Pinned", "entry_1", "entry_2", "hdr_All", "entry_3", "entry_4", "entry_5"),
            feed.map { it.key }
        )
    }

    @Test
    fun `all unpinned entries emit All header`() {
        val entries = listOf(
            entry(1L, today),
            entry(2L, today.minusDays(1))
        )

        val feed = JournalTimelineGrouper.groupEntries(entries)
        val headers = feed.filterIsInstance<JournalFeedItem.SectionHeader>().map { it.title to it.count }

        assertEquals(listOf("All" to 2), headers)
        assertEquals(listOf("hdr_All", "entry_1", "entry_2"), feed.map { it.key })
    }

    @Test
    fun `all pinned entries emit only Pinned header and entries`() {
        val entries = listOf(
            entry(1L, today, isPinned = true),
            entry(2L, today.minusDays(2), isPinned = true)
        )

        val feed = JournalTimelineGrouper.groupEntries(entries)
        val headers = feed.filterIsInstance<JournalFeedItem.SectionHeader>().map { it.title to it.count }

        assertEquals(listOf("Pinned" to 2), headers)
        assertEquals(listOf("hdr_Pinned", "entry_1", "entry_2"), feed.map { it.key })
    }
}
