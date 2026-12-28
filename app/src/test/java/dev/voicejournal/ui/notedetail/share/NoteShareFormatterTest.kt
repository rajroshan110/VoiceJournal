package dev.voicejournal.ui.notedetail.share

import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteShareFormatterTest {

    @Test
    fun `formatNoteText converts rich HTML and formats all enabled sections`() {
        val tags = listOf(
            Tag(name = "Work", type = TagType.FOLDER),
            Tag(name = "#standup", type = TagType.TOPIC),
            Tag(name = "Alex", type = TagType.PERSON)
        )
        val tracks = listOf(
            AudioTrack(id = "t1", path = "/tmp/1.m4a", durationMs = 180_000L, transcriptLanguage = "en", transcript = "First recording transcript."),
            AudioTrack(id = "t2", path = "/tmp/2.m4a", durationMs = 65_000L, transcript = "Second recording transcript.")
        )

        val formatted = NoteShareFormatter.formatNoteText(
            title = "Morning Sync",
            formattedDate = "Dec 8, 2026 • 9:30 AM",
            formattedModifiedDate = "Dec 8, 2026 • 10:15 AM",
            mood = "😊",
            tags = tags,
            userHtml = "<b>Action items</b>: follow up with team.",
            audioTracks = tracks,
            options = ShareNoteOptions(
                includeMetadata = true,
                includeBodyText = true,
                includeTranscripts = true
            )
        )

        assertTrue(formatted.contains("Morning Sync"))
        assertTrue(formatted.contains("Created: Dec 8, 2026 • 9:30 AM"))
        assertTrue(formatted.contains("Last Modified: Dec 8, 2026 • 10:15 AM"))
        assertTrue(formatted.contains("Mood: 😊"))
        assertTrue(formatted.contains("Folders: Work"))
        assertTrue(formatted.contains("Topics: standup"))
        assertTrue(formatted.contains("People: Alex"))
        assertTrue(formatted.contains("Action items: follow up with team."))
        assertTrue(formatted.contains("Track 1 Transcription (03:00 Audio • EN):\nFirst recording transcript."))
        assertTrue(formatted.contains("Track 2 Transcription (01:05 Audio):\nSecond recording transcript."))
    }

    @Test
    fun `formatNoteText respects disabled content toggles`() {
        val tracks = listOf(
            AudioTrack(id = "t1", path = "/tmp/1.m4a", transcript = "Only transcript")
        )
        val formatted = NoteShareFormatter.formatNoteText(
            title = "Private Note",
            formattedDate = "Dec 8, 2026",
            mood = "😌",
            tags = listOf(Tag(name = "journal", type = TagType.TOPIC)),
            userHtml = "Body text here",
            audioTracks = tracks,
            options = ShareNoteOptions(
                includeMetadata = false,
                includeBodyText = false,
                includeTranscripts = true
            )
        )

        assertFalse(formatted.contains("Private Note"))
        assertFalse(formatted.contains("Dec 8, 2026"))
        assertFalse(formatted.contains("Topics: journal"))
        assertFalse(formatted.contains("Body text here"))
        assertEquals("Track 1 Transcription:\nOnly transcript", formatted)
    }

    @Test
    fun `formatNoteText returns empty when metadata body and transcripts are all unchecked`() {
        val formatted = NoteShareFormatter.formatNoteText(
            title = "My Photo Note",
            formattedDate = "Dec 8, 2026",
            mood = "😊",
            tags = listOf(Tag(name = "travel", type = TagType.TOPIC)),
            userHtml = "Some text",
            audioTracks = listOf(AudioTrack(id = "t1", path = "/tmp/1.m4a", transcript = "Audio words")),
            options = ShareNoteOptions(
                includeMetadata = false,
                includeBodyText = false,
                includeTranscripts = false,
                includeImages = true,
                includeAudio = false
            )
        )

        assertEquals("", formatted)
    }

    @Test
    fun `buildTextFileName sanitizes special characters and handles blank title`() {
        val timestamp = 1796731200000L // 2026-12-08 UTC
        val named = NoteShareFormatter.buildTextFileName("Project: Q4/Review!", timestamp)
        assertTrue(named.startsWith("Project__Q4_Review_"))
        assertTrue(named.endsWith(".txt"))

        val untitled = NoteShareFormatter.buildTextFileName("   ", timestamp)
        assertTrue(untitled.startsWith("VoiceNote_"))
        assertTrue(untitled.endsWith(".txt"))
    }
}
