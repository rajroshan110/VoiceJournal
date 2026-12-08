package dev.voicejournal.ui.notedetail.share

import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.notedetail.editor.serializer.RichTextHtmlSerializer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ShareDeliveryMode {
    MESSAGE_TEXT,
    TEXT_FILE
}

data class ShareNoteOptions(
    val deliveryMode: ShareDeliveryMode = ShareDeliveryMode.MESSAGE_TEXT,
    val includeMetadata: Boolean = true,
    val includeBodyText: Boolean = true,
    val includeTranscripts: Boolean = true,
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
                val formattedTags = tags.joinToString(" ") { tag ->
                    val raw = tag.name.trim()
                    when (tag.type) {
                        TagType.FOLDER -> "[${raw.removePrefix("#").removePrefix("@").trim()}]"
                        TagType.PERSON -> "@${raw.removePrefix("@").removePrefix("#").trim()}"
                        else -> "#${raw.removePrefix("#").removePrefix("@").trim()}"
                    }
                }
                if (formattedTags.isNotBlank()) {
                    metaLines += formattedTags
                }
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
                    if (text.isNullOrEmpty()) null else (index + 1) to text
                }
            if (nonBlankTracks.size == 1) {
                sections += "Transcript:\n${nonBlankTracks.first().second}"
            } else if (nonBlankTracks.size > 1) {
                val transcriptBlock = nonBlankTracks.joinToString("\n\n") { (trackNum, text) ->
                    "Transcript (Track $trackNum):\n$text"
                }
                sections += transcriptBlock
            }
        }

        return sections.joinToString("\n\n").trim()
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
