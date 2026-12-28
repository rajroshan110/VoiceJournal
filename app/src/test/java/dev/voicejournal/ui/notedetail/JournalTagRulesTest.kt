package dev.voicejournal.ui.notedetail

import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.notedetail.components.JournalTagRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalTagRulesTest {

    @Test
    fun normalize_stripsPrefixesAndWhitespace() {
        assertEquals("Work", JournalTagRules.normalize("  #Work  "))
        assertEquals("Alex", JournalTagRules.normalize("@@Alex"))
        assertEquals("Travel", JournalTagRules.normalize("Travel"))
        assertEquals("", JournalTagRules.normalize("  #@  "))
    }

    @Test
    fun isDuplicate_matchesCaseAndPrefixInsensitivelyWithinSameCategory() {
        val existing = listOf(
            Tag(id = 1, name = "#Work", type = TagType.TOPIC),
            Tag(id = 2, name = "@Alex", type = TagType.PERSON)
        )

        assertTrue(JournalTagRules.isDuplicate(existing, "work", TagType.TOPIC))
        assertTrue(JournalTagRules.isDuplicate(existing, "#WORK", TagType.TOPIC))
        assertTrue(JournalTagRules.isDuplicate(existing, "alex", TagType.PERSON))
        assertFalse(JournalTagRules.isDuplicate(existing, "   ", TagType.TOPIC))
    }

    @Test
    fun isDuplicate_allowsSameNameAcrossDifferentCategories() {
        val existing = listOf(
            Tag(id = 1, name = "@Alex", type = TagType.PERSON),
            Tag(id = 2, name = "Travel", type = TagType.FOLDER)
        )

        assertFalse(JournalTagRules.isDuplicate(existing, "Alex", TagType.TOPIC))
        assertFalse(JournalTagRules.isDuplicate(existing, "Travel", TagType.TOPIC))
        assertFalse(JournalTagRules.isDuplicate(existing, "Travel", TagType.PERSON))
    }

    @Test
    fun filterCategoryTags_separatesAttachedAndAvailableWithPrefixFirstRanking() {
        val assigned = listOf(
            Tag(id = 1, name = "#Journal", type = TagType.TOPIC),
            Tag(id = 2, name = "@Jordan", type = TagType.PERSON)
        )
        val all = listOf(
            Tag(id = 1, name = "#Journal", type = TagType.TOPIC),
            Tag(id = 3, name = "journal", type = TagType.TOPIC),
            Tag(id = 4, name = "#MyArt", type = TagType.TOPIC),
            Tag(id = 5, name = "#Art", type = TagType.TOPIC),
            Tag(id = 6, name = "#Article", type = TagType.TOPIC),
            Tag(id = 7, name = "Happy", type = TagType.MOOD)
        )

        val matches = JournalTagRules.filterCategoryTags(
            allAvailableTags = all,
            assignedTags = assigned,
            queryRaw = "art",
            activeCategory = TagType.TOPIC,
            isTopicsEnabled = true,
            isPeopleEnabled = true,
            isFolderEnabled = true
        )

        assertTrue(matches.attached.isEmpty())
        assertEquals(listOf("#Art", "#Article", "#MyArt"), matches.available.map { it.name })
        assertNotNull(matches.exactMatchAvailable)
        assertEquals("#Art", matches.exactMatchAvailable?.name)
    }

    @Test
    fun filterCategoryTags_excludesDisabledCategoryAndMood() {
        val all = listOf(
            Tag(id = 1, name = "#Work", type = TagType.TOPIC),
            Tag(id = 2, name = "Happy", type = TagType.MOOD)
        )

        val disabled = JournalTagRules.filterCategoryTags(
            allAvailableTags = all,
            assignedTags = emptyList(),
            queryRaw = "",
            activeCategory = TagType.TOPIC,
            isTopicsEnabled = false,
            isPeopleEnabled = true,
            isFolderEnabled = true
        )
        val mood = JournalTagRules.filterCategoryTags(
            allAvailableTags = all,
            assignedTags = emptyList(),
            queryRaw = "",
            activeCategory = TagType.MOOD,
            isTopicsEnabled = true,
            isPeopleEnabled = true,
            isFolderEnabled = true
        )

        assertTrue(disabled.attached.isEmpty() && disabled.available.isEmpty())
        assertTrue(mood.attached.isEmpty() && mood.available.isEmpty())
        assertNull(disabled.exactMatchAvailable)
    }

    @Test
    fun removeTag_onlyRemovesMatchingCategoryAndNormalizedName() {
        val existing = listOf(
            Tag(id = 1, name = "#Alex", type = TagType.TOPIC),
            Tag(id = 2, name = "@Alex", type = TagType.PERSON),
            Tag(id = 3, name = "#Work", type = TagType.TOPIC)
        )

        val updated = JournalTagRules.removeTag(existing, Tag(name = "alex", type = TagType.TOPIC))
        assertEquals(listOf("@Alex", "#Work"), updated.map { it.name })
    }

    @Test
    fun counts_deduplicateAndRespectEnabledFlags() {
        val existing = listOf(
            Tag(id = 1, name = "#Work", type = TagType.TOPIC),
            Tag(id = 2, name = "work", type = TagType.TOPIC),
            Tag(id = 3, name = "@Alex", type = TagType.PERSON),
            Tag(id = 4, name = "Personal", type = TagType.FOLDER),
            Tag(id = 5, name = "Happy", type = TagType.MOOD)
        )

        assertEquals(1, JournalTagRules.countForCategory(existing, TagType.TOPIC))
        assertEquals(1, JournalTagRules.countForCategory(existing, TagType.PERSON))
        assertEquals(1, JournalTagRules.countForCategory(existing, TagType.FOLDER))
        assertEquals(
            2,
            JournalTagRules.visibleAssignedCount(
                tags = existing,
                isTopicsEnabled = true,
                isPeopleEnabled = true,
                isFolderEnabled = false
            )
        )
    }
}
