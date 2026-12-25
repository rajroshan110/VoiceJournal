package dev.voicejournal.data.backup.v1

import dev.voicejournal.data.backup.v1.dto.AppearancePreferences
import dev.voicejournal.data.backup.v1.dto.BackupAttachment
import dev.voicejournal.data.backup.v1.dto.BackupEntry
import dev.voicejournal.data.backup.v1.dto.BackupMood
import dev.voicejournal.data.backup.v1.dto.BackupPreferences
import dev.voicejournal.data.backup.v1.dto.BackupTag
import dev.voicejournal.data.backup.v1.dto.DataManagementPreferences
import dev.voicejournal.data.backup.v1.dto.DisplayPreferences
import dev.voicejournal.data.backup.v1.dto.EditorPreferences
import dev.voicejournal.data.backup.v1.dto.NavigationBarPreferences
import dev.voicejournal.data.backup.v1.dto.RecordingPreferences
import dev.voicejournal.data.backup.v1.dto.SecurityPreferences
import dev.voicejournal.data.backup.v1.dto.TagOrganiserPreferences
import dev.voicejournal.data.backup.v1.dto.TranscriptionPreferences
import dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages
import dev.voicejournal.data.local.db.entity.TagEntity
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import org.json.JSONArray
import java.util.Locale

class BackupSerializer {

    fun serializeEntries(
        entries: List<EntryWithTagsAndImages>,
        attachmentsByEntryUuid: Map<String, List<BackupAttachment>>
    ): String {
        val jsonArray = JSONArray()
        entries.forEach { rel ->
            val e = rel.entry
            val entryUuid = e.uuid

            val status = when {
                e.deletedAt != null -> "trashed"
                e.isArchived -> "archived"
                e.isDraft -> "draft"
                else -> "active"
            }

            val userTextFormat = if (e.userText?.contains("<") == true) "html" else "plain"

            val mood = if (e.moodEmoji != null || e.moodLevel != null) {
                BackupMood(
                    emoji = e.moodEmoji,
                    level = e.moodLevel,
                    category = null
                )
            } else null

            val tagUuids = rel.tags.map { it.uuid }
            val attachmentUuids = attachmentsByEntryUuid[entryUuid]?.map { it.uuid } ?: emptyList()

            val backupEntry = BackupEntry(
                uuid = entryUuid,
                createdAt = e.createdAt,
                updatedAt = e.updatedAt,
                title = e.title,
                userText = e.userText,
                userTextFormat = userTextFormat,
                mood = mood,
                status = status,
                deletedAt = e.deletedAt,
                tagUuids = tagUuids,
                attachmentUuids = attachmentUuids,
                extensions = buildMap {
                    if (e.isPinned) put("is_pinned", true)
                    e.manualOrder?.let { put("manual_order", it) }
                }
            )

            jsonArray.put(backupEntry.toJson())
        }
        return jsonArray.toString()
    }

    fun serializeTags(tags: List<TagEntity>): String {
        val jsonArray = JSONArray()
        tags.forEach { t ->
            val tagType = try {
                TagType.valueOf(t.type.uppercase(Locale.ROOT))
            } catch (_: Exception) {
                TagType.TOPIC
            }
            val canonicalName = Tag.canonicalName(t.name, tagType).ifEmpty { t.name }
            val backupTag = BackupTag(
                uuid = t.uuid,
                name = canonicalName,
                type = tagType.name.lowercase(Locale.ROOT)
            )
            jsonArray.put(backupTag.toJson())
        }
        return jsonArray.toString()
    }

    fun serializeAttachments(attachments: List<BackupAttachment>): String {
        val jsonArray = JSONArray()
        attachments.forEach { a ->
            jsonArray.put(a.toJson())
        }
        return jsonArray.toString()
    }

    fun serializePreferences(
        audioFormat: String,
        sttModel: String = "parakeet-ultra-v3",
        themeMode: String,
        colorTheme: String,
        timeFormat: String,
        startOfWeek: String,
        appLockMode: String,
        appLockTimeout: String,
        insightDateRangeMode: String,
        autoTranscribe: Boolean,
        trashRetentionDays: Int,
        sortOption: String = "modified_desc",
        folderGridView: Boolean = true,
        tagGridView: Boolean = true,
        markdownEnabled: Boolean = false,
        screenPrivacyEnabled: Boolean = false,
        speechToTextEnabled: Boolean = true,
        isFolderEnabled: Boolean = false,
        isNotesOrganisationEnabled: Boolean = false,
        isTopicsEnabled: Boolean = true,
        isPeopleEnabled: Boolean = true,
        isMoodEnabled: Boolean = true,
        indicVariantCode: String = "hi",
        navigationBar: NavigationBarPreferences? = NavigationBarPreferences(),
        journalFeedStyle: String = "editorial"
    ): String {
        val prefs = BackupPreferences(
            schemaVersion = 1,
            recording = RecordingPreferences(
                audioFormat = audioFormat.lowercase(Locale.ROOT),
                autoTranscribe = autoTranscribe
            ),
            transcription = TranscriptionPreferences(
                sttModel = sttModel,
                speechToTextEnabled = speechToTextEnabled,
                indicVariantCode = indicVariantCode
            ),
            appearance = AppearancePreferences(
                themeMode = themeMode.lowercase(Locale.ROOT),
                colorTheme = colorTheme
            ),
            display = DisplayPreferences(
                timeFormat = timeFormat.lowercase(Locale.ROOT),
                startOfWeek = startOfWeek.lowercase(Locale.ROOT),
                insightDateRangeMode = insightDateRangeMode.lowercase(Locale.ROOT),
                journalFeedStyle = journalFeedStyle.lowercase(Locale.ROOT),
                sortOption = sortOption.lowercase(Locale.ROOT),
                folderGridView = folderGridView,
                tagGridView = tagGridView
            ),
            editor = EditorPreferences(
                markdownEnabled = markdownEnabled
            ),
            security = SecurityPreferences(
                appLockMode = appLockMode.lowercase(Locale.ROOT),
                appLockTimeout = appLockTimeout.lowercase(Locale.ROOT),
                screenPrivacyEnabled = screenPrivacyEnabled
            ),
            dataManagement = DataManagementPreferences(
                trashRetentionDays = trashRetentionDays
            ),
            tagOrganiser = TagOrganiserPreferences(
                isFolderEnabled = isFolderEnabled,
                isNotesOrganisationEnabled = isNotesOrganisationEnabled,
                isTopicsEnabled = isTopicsEnabled,
                isPeopleEnabled = isPeopleEnabled,
                isMoodEnabled = isMoodEnabled
            ),
            navigationBar = navigationBar
        )

        return prefs.toJson().toString()
    }
}
