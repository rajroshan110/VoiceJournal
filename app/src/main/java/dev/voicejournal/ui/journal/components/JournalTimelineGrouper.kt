package dev.voicejournal.ui.journal.components

import dev.voicejournal.domain.model.JournalEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface JournalFeedItem {
    val key: String

    data class SectionHeader(
        val title: String,
        val count: Int,
        override val key: String = "hdr_$title"
    ) : JournalFeedItem

    data class EntryItem(
        val entry: JournalEntry,
        override val key: String = "entry_${entry.id}"
    ) : JournalFeedItem
}

object JournalTimelineGrouper {
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    fun groupEntries(
        entries: List<JournalEntry>,
        sortOption: SortOption,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<JournalFeedItem> {
        if (entries.isEmpty()) return emptyList()

        val result = mutableListOf<JournalFeedItem>()
        val pinned = entries.filter { it.isPinned }
        val unpinned = entries.filterNot { it.isPinned }

        if (pinned.isNotEmpty()) {
            result.add(JournalFeedItem.SectionHeader(title = "Pinned", count = pinned.size))
            pinned.forEach { result.add(JournalFeedItem.EntryItem(it)) }
        }

        val groupedUnpinned = linkedMapOf<String, MutableList<JournalEntry>>()
        unpinned.forEach { entry ->
            val timestamp = when (sortOption) {
                SortOption.CREATED_DESC, SortOption.CREATED_ASC -> entry.createdAt
                SortOption.MODIFIED_DESC, SortOption.MODIFIED_ASC -> entry.updatedAt
            }
            val date = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
            val label = bucketLabelForDate(date, today)
            groupedUnpinned.getOrPut(label) { mutableListOf() }.add(entry)
        }

        groupedUnpinned.forEach { (title, bucketEntries) ->
            result.add(JournalFeedItem.SectionHeader(title = title, count = bucketEntries.size))
            bucketEntries.forEach { result.add(JournalFeedItem.EntryItem(it)) }
        }

        return result
    }

    internal fun bucketLabelForDate(date: LocalDate, today: LocalDate): String {
        val yesterday = today.minusDays(1)
        val weekStart = today.minusDays(6)
        return when {
            date == today -> "Today"
            date == yesterday -> "Yesterday"
            !date.isBefore(weekStart) && !date.isAfter(today) -> "This Week"
            date.year == today.year && date.month == today.month -> "Earlier This Month"
            else -> date.format(monthYearFormatter)
        }
    }
}
