package dev.voicejournal.ui.notedetail.share

import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.notedetail.editor.serializer.RichTextHtmlSerializer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ShareNoteOptions(
    val includeMetadata: Boolean = false,
    val includeBodyText: Boolean = true,
    val includeTranscripts: Boolean = false,
    val includeImages: Boolean = true,
    val includeAudio: Boolean = true
)

object NoteShareFormatter {

    fun hasShareableTextContent(
        title: String?,
        userHtml: String,
        audioTracks: List<AudioTrack>,
        tags: List<Tag>,
        options: ShareNoteOptions
    ): Boolean {
        if (options.includeMetadata && (!title.isNullOrBlank() || tags.isNotEmpty())) return true
        if (options.includeBodyText && extractPlainBodyText(userHtml).isNotBlank()) return true
        if (options.includeTranscripts && audioTracks.any { !it.transcript.isNullOrBlank() }) return true
        return false
    }

    fun extractPlainBodyText(userHtml: String): String {
        if (userHtml.isBlank()) return ""
        return RichTextHtmlSerializer.toPlainText(
            RichTextHtmlSerializer.fromHtml(userHtml)
        ).trim()
    }

    fun formatNoteText(
        title: String?,
        formattedDate: String?,
        formattedModifiedDate: String? = null,
        mood: String?,
        tags: List<Tag>,
        userHtml: String,
        audioTracks: List<AudioTrack>,
        options: ShareNoteOptions
    ): String {
        val sections = mutableListOf<String>()

        if (options.includeMetadata) {
            val cleanTitle = title?.trim().orEmpty()
            if (cleanTitle.isNotEmpty()) {
                sections += cleanTitle
            }

            val metaLines = mutableListOf<String>()
            if (!formattedDate.isNullOrBlank()) {
                metaLines += "Created: $formattedDate"
            }
            if (!formattedModifiedDate.isNullOrBlank()) {
                metaLines += "Last Modified: $formattedModifiedDate"
            }
            if (!mood.isNullOrBlank()) {
                metaLines += "Mood: $mood"
            }

            if (tags.isNotEmpty()) {
                val folders = tags.filter { it.type == TagType.FOLDER }
                    .map { Tag.sanitizeName(it.name) }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                val topics = tags.filter { it.type == TagType.TOPIC }
                    .map { Tag.sanitizeName(it.name) }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                val people = tags.filter { it.type == TagType.PERSON }
                    .map { Tag.sanitizeName(it.name) }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                if (folders.isNotEmpty()) metaLines += "Folders: ${folders.joinToString(", ")}"
                if (topics.isNotEmpty()) metaLines += "Topics: ${topics.joinToString(", ")}"
                if (people.isNotEmpty()) metaLines += "People: ${people.joinToString(", ")}"
            }

            if (metaLines.isNotEmpty()) {
                sections += metaLines.joinToString("\n")
            }
        }

        if (options.includeBodyText) {
            val plainBody = extractPlainBodyText(userHtml)
            if (plainBody.isNotEmpty()) {
                sections += plainBody
            }
        }

        if (options.includeTranscripts) {
            val nonBlankTracks = audioTracks
                .mapIndexedNotNull { index, track ->
                    val text = track.transcript?.trim()
                    if (text.isNullOrEmpty()) null else (index + 1) to track
                }
            if (nonBlankTracks.isNotEmpty()) {
                val transcriptBlock = nonBlankTracks.joinToString("\n\n") { (trackNum, track) ->
                    val header = buildTranscriptHeader(trackNum, track)
                    "$header:\n${track.transcript!!.trim()}"
                }
                sections += transcriptBlock
            }
        }

        return sections.joinToString("\n\n").trim()
    }

    private fun buildTranscriptHeader(trackNum: Int, track: AudioTrack): String {
        val details = mutableListOf<String>()
        if (track.durationMs > 0L) {
            details += "${formatTrackDuration(track.durationMs)} Audio"
        }
        val lang = track.transcriptLanguage?.trim()?.uppercase(Locale.US)
        if (!lang.isNullOrEmpty()) {
            details += lang
        }
        return if (details.isNotEmpty()) {
            "Track $trackNum Transcription (${details.joinToString(" • ")})"
        } else {
            "Track $trackNum Transcription"
        }
    }

    private fun formatTrackDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun buildSubject(title: String?, formattedDate: String?): String {
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isNotEmpty()) return cleanTitle
        if (!formattedDate.isNullOrBlank()) return "Voice Journal Note ($formattedDate)"
        return "Voice Journal Note"
    }

    fun buildTextFileName(title: String?, createdAtMs: Long): String {
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(createdAtMs))
        val sanitizedTitle = title
            ?.trim()
            ?.replace(Regex("[^A-Za-z0-9._ -]"), "_")
            ?.replace(Regex("\\s+"), "_")
            ?.trim('_')
            ?.take(40)
            .orEmpty()
        val baseName = if (sanitizedTitle.isNotEmpty()) sanitizedTitle else "VoiceNote"
        return "${baseName}_$dateStamp.txt"
    }
}
