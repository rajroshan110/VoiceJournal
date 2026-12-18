package dev.voicejournal.ui.journal.components

import dev.voicejournal.domain.model.JournalEntry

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
    fun groupEntries(entries: List<JournalEntry>): List<JournalFeedItem> {
        if (entries.isEmpty()) return emptyList()

        val result = mutableListOf<JournalFeedItem>()
        val pinned = entries.filter { it.isPinned }
        val unpinned = entries.filterNot { it.isPinned }

        if (pinned.isNotEmpty()) {
            result.add(JournalFeedItem.SectionHeader(title = "Pinned", count = pinned.size))
            pinned.forEach { result.add(JournalFeedItem.EntryItem(it)) }
        }

        if (unpinned.isNotEmpty()) {
            result.add(JournalFeedItem.SectionHeader(title = "All", count = unpinned.size))
            unpinned.forEach { result.add(JournalFeedItem.EntryItem(it)) }
        }

        return result
    }
}
