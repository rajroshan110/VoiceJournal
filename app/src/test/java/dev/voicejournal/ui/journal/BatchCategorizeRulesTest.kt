package dev.voicejournal.ui.journal

import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.journal.components.BatchCategorizeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchCategorizeRulesTest {

    @Test
    fun summarizeEntries_separatesCommonAndPartialPerCategoryWithoutCollisions() {
        val note1 = listOf(
            Tag(id = 1, name = "#Alex", type = TagType.TOPIC),
            Tag(id = 2, name = "#Work", type = TagType.TOPIC),
            Tag(id = 3, name = "Travel", type = TagType.FOLDER)
        )
        val note2 = listOf(
            Tag(id = 4, name = "@Alex", type = TagType.PERSON),
            Tag(id = 5, name = "work", type = TagType.TOPIC),
            Tag(id = 6, name = "Personal", type = TagType.FOLDER)
        )

        val summary = BatchCategorizeRules.summarizeEntries(listOf(note1, note2))

        // Topic "Work" is common across both notes despite prefix/case differences
        assertEquals(setOf("Work"), summary.commonTopics)
        // Topic "Alex" and Person "Alex" do NOT collide across categories
        assertEquals(mapOf("alex" to 1), summary.partialTopicCounts)
        assertTrue(summary.commonPeople.isEmpty())
        assertEquals(mapOf("alex" to 1), summary.partialPersonCounts)
        // Folders differ across notes, so commonFolder must be null (no fallback to first note!)
        assertNull(summary.commonFolder)
        assertEquals(mapOf("travel" to 1, "personal" to 1), summary.partialFolderCounts)
    }

    @Test
    fun computeDiff_safeRevertOnPartialTagNeverRemovesFromExistingNote() {
        val initialCommonTopics = setOf("Work")
        // User taps partial "Travel" ON -> then taps "Travel" OFF -> only "Work" remains
        val diff = BatchCategorizeRules.computeDiff(
            isFolderEnabled = true,
            isTopicsEnabled = true,
            isPeopleEnabled = true,
            initialCommonFolder = null,
            selectedFolder = null,
            initialCommonTopics = initialCommonTopics,
            selectedTopics = listOf("Work"),
            initialCommonPeople = emptySet(),
            selectedPeople = emptyList()
        )

        assertFalse(diff.hasChanges)
        assertTrue(diff.tagsToAssign.isEmpty())
        assertTrue(diff.tagsToRemove.isEmpty())
        assertNull(diff.targetFolder)
        assertNull(diff.folderToRemove)
    }

    @Test
    fun computeDiff_assignsNewAndRemovesDeselectedCommon() {
        val diff = BatchCategorizeRules.computeDiff(
            isFolderEnabled = true,
            isTopicsEnabled = true,
            isPeopleEnabled = true,
            initialCommonFolder = "Work",
            selectedFolder = "Ideas",
            initialCommonTopics = setOf("Focus", "Daily"),
            selectedTopics = listOf("Focus", "DeepWork"),
            initialCommonPeople = setOf("Sam"),
            selectedPeople = listOf("Sam", "Maya")
        )

        assertTrue(diff.hasChanges)
        assertEquals("Ideas", diff.targetFolder)
        assertEquals("Work", diff.folderToRemove)
        assertEquals(listOf("DeepWork", "Maya"), diff.tagsToAssign.map { it.name })
        assertEquals(listOf("Daily"), diff.tagsToRemove.map { it.name })
    }

    @Test
    fun computeDiff_ignoresDisabledCategories() {
        val diff = BatchCategorizeRules.computeDiff(
            isFolderEnabled = false,
            isTopicsEnabled = false,
            isPeopleEnabled = true,
            initialCommonFolder = "Work",
            selectedFolder = "Travel",
            initialCommonTopics = setOf("Old"),
            selectedTopics = listOf("New"),
            initialCommonPeople = setOf("Sam"),
            selectedPeople = emptyList()
        )

        assertTrue(diff.hasChanges)
        assertNull(diff.targetFolder)
        assertNull(diff.folderToRemove)
        assertTrue(diff.tagsToAssign.isEmpty())
        assertEquals(listOf(TagType.PERSON), diff.tagsToRemove.map { it.type })
        assertEquals(listOf("Sam"), diff.tagsToRemove.map { it.name })
    }

    @Test
    fun filterAndSplit_keepsSelectedAndRanksPrefixMatchesFirst() {
        val (selected, available) = BatchCategorizeRules.filterAndSplit(
            availableNames = listOf("#MyArt", "Art", "Article", "Work"),
            selectedNames = listOf("Art"),
            queryRaw = "ar"
        )

        assertEquals(listOf("Art"), selected)
        assertEquals(listOf("Article", "MyArt"), available)
    }

    @Test
    fun computeDiff_partialFolderRevertedProducesNoChange() {
        val diff = BatchCategorizeRules.computeDiff(
            isFolderEnabled = true,
            isTopicsEnabled = true,
            isPeopleEnabled = true,
            initialCommonFolder = null,
            selectedFolder = null,
            initialCommonTopics = emptySet(),
            selectedTopics = emptyList(),
            initialCommonPeople = emptySet(),
            selectedPeople = emptyList()
        )

        assertFalse(diff.hasChanges)
    }
}
