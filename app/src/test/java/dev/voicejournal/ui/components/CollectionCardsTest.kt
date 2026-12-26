package dev.voicejournal.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class CollectionCardsTest {

    private data class SampleCollection(
        val name: String,
        val count: Int,
        val latestDateMillis: Long
    )

    @Test
    fun `formatNoteCountLabel handles singular plural and zero`() {
        assertEquals("0 notes", formatNoteCountLabel(0, Locale.US))
        assertEquals("1 note", formatNoteCountLabel(1, Locale.US))
        assertEquals("3 notes", formatNoteCountLabel(3, Locale.US))
    }

    @Test
    fun `formatNoteCountLabel formats multi-digit counts cleanly`() {
        assertEquals("42 notes", formatNoteCountLabel(42, Locale.US))
        assertEquals("1,240 notes", formatNoteCountLabel(1240, Locale.US))
        assertEquals("1,240", formatNoteCountNumber(1240, Locale.US))
    }

    @Test
    fun `sortCollectionItems sorts by name count and recency`() {
        val items = listOf(
            SampleCollection("Work", count = 5, latestDateMillis = 100L),
            SampleCollection("alpha", count = 1, latestDateMillis = 300L),
            SampleCollection("Journal", count = 5, latestDateMillis = 200L)
        )

        val byName = sortCollectionItems(
            items = items,
            sortOption = CollectionSortOption.NAME_ASC,
            nameSelector = { it.name },
            countSelector = { it.count },
            latestDateSelector = { it.latestDateMillis }
        )
        assertEquals(listOf("alpha", "Journal", "Work"), byName.map { it.name })

        val byCount = sortCollectionItems(
            items = items,
            sortOption = CollectionSortOption.MOST_NOTES,
            nameSelector = { it.name },
            countSelector = { it.count },
            latestDateSelector = { it.latestDateMillis }
        )
        assertEquals(listOf("Journal", "Work", "alpha"), byCount.map { it.name })

        val byRecent = sortCollectionItems(
            items = items,
            sortOption = CollectionSortOption.RECENT,
            nameSelector = { it.name },
            countSelector = { it.count },
            latestDateSelector = { it.latestDateMillis }
        )
        assertEquals(listOf("alpha", "Journal", "Work"), byRecent.map { it.name })
    }
}
