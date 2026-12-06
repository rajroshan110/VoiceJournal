package dev.voicejournal.ui.settings.model

data class SearchResultItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val parentCategory: String,
    val targetPreferenceKey: String,
    val targetSubScreen: SettingsSubScreen,
    val keywords: List<String> = emptyList()
)

enum class SettingsSubScreen {
    GENERAL,
    TRANSCRIPTION_MODELS,
    PRIVACY_SECURITY,
    SYNC_BACKUP,
    TAG_ORGANISER
}

object SettingRegistry {
    val allSettingItems = listOf(
        SearchResultItem(
            id = "app_theme",
            title = "App UI Theme",
            subtitle = "Switch between Dark Theme and Premium Light Journal palette",
            parentCategory = "General Settings > Appearance",
            targetPreferenceKey = "app_theme",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("theme", "dark", "light", "system", "appearance", "palette", "color")
        ),
        SearchResultItem(
            id = "audio_format",
            title = "Audio Recording Quality",
            subtitle = "WAV (16kHz uncompressed) vs M4A (AAC 128kbps compressed)",
            parentCategory = "General Settings > Recording",
            targetPreferenceKey = "audio_format",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("wav", "m4a", "aac", "audio", "recording", "quality", "format", "pcm")
        ),
        SearchResultItem(
            id = "speech_to_text_enabled",
            title = "Offline Voice Transcription",
            subtitle = "Enable or disable on-device speech-to-text transcription",
            parentCategory = "Voice Transcription Models > Engine",
            targetPreferenceKey = "whisper_model",
            targetSubScreen = SettingsSubScreen.TRANSCRIPTION_MODELS,
            keywords = listOf("speech", "stt", "voice", "transcription", "offline", "enable", "disable")
        ),
        SearchResultItem(
            id = "whisper_model",
            title = "Voice Transcription Models",
            subtitle = "Parakeet Ultra (Fast English & EU) and Whisper Small (Hindi & Global)",
            parentCategory = "Voice Transcription Models > Models",
            targetPreferenceKey = "whisper_model",
            targetSubScreen = SettingsSubScreen.TRANSCRIPTION_MODELS,
            keywords = listOf(
                "parakeet", "ultra", "whisper", "small", "q8", "hindi", "english",
                "hinglish", "european", "vad", "offline", "voice", "transcription",
                "model", "download", "delete"
            )
        ),
        SearchResultItem(
            id = "transcription_language",
            title = "Transcription Language",
            subtitle = "Auto-Detect, English, Hindi, and 99 languages",
            parentCategory = "Voice Transcription Models > Language",
            targetPreferenceKey = "transcription_language",
            targetSubScreen = SettingsSubScreen.TRANSCRIPTION_MODELS,
            keywords = listOf(
                "language", "auto", "detect", "hindi", "english", "hinglish",
                "european", "multilingual", "99", "voice", "transcription"
            )
        ),
        SearchResultItem(
            id = "is_markdown_enabled",
            title = "Rich Text Editor",
            subtitle = "Show rich text formatting toolbar when writing notes",
            parentCategory = "General Settings > Journaling & Editor",
            targetPreferenceKey = "is_markdown_enabled",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("markdown", "rich", "text", "editor", "formatting", "toolbar")
        ),
        SearchResultItem(
            id = "insight_date_range",
            title = "Insight Date Range Mode",
            subtitle = "Calculate dashboard metrics by Last 7/30 days or Current Calendar Month",
            parentCategory = "General Settings > Journaling & Editor",
            targetPreferenceKey = "insight_date_range",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("insight", "date", "range", "days", "month", "week", "calendar", "metrics")
        ),
        SearchResultItem(
            id = "time_format",
            title = "Time Format",
            subtitle = "Choose System Default, 12-Hour (4:32 PM), or 24-Hour (16:32)",
            parentCategory = "General Settings > Journaling & Editor",
            targetPreferenceKey = "time_format",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("time", "clock", "12", "24", "hour", "am", "pm")
        ),
        SearchResultItem(
            id = "start_of_week",
            title = "Start of the Week",
            subtitle = "Set week starting day to System Default, Monday, or Sunday",
            parentCategory = "General Settings > Journaling & Editor",
            targetPreferenceKey = "start_of_week",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("week", "monday", "sunday", "calendar", "start")
        ),
        SearchResultItem(
            id = "delete_all_journals",
            title = "Delete All Journals",
            subtitle = "Permanently wipe database tables and local media files",
            parentCategory = "Privacy & Security > Data Management",
            targetPreferenceKey = "delete_all_journals",
            targetSubScreen = SettingsSubScreen.PRIVACY_SECURITY,
            keywords = listOf("delete", "wipe", "clear", "erase", "reset", "journals", "data")
        ),
        SearchResultItem(
            id = "app_lock_mode",
            title = "App Lock Mode",
            subtitle = "Protect app with Biometrics or Custom PIN authentication",
            parentCategory = "Privacy & Security > App Lock",
            targetPreferenceKey = "app_lock_mode",
            targetSubScreen = SettingsSubScreen.PRIVACY_SECURITY,
            keywords = listOf("pin", "biometric", "fingerprint", "lock", "security", "password", "auth")
        ),
        SearchResultItem(
            id = "is_screen_privacy_enabled",
            title = "Screen Privacy (FLAG_SECURE)",
            subtitle = "Block screenshots and task switcher previews for enhanced privacy",
            parentCategory = "Privacy & Security > Screen Privacy",
            targetPreferenceKey = "is_screen_privacy_enabled",
            targetSubScreen = SettingsSubScreen.PRIVACY_SECURITY,
            keywords = listOf("privacy", "screenshot", "flag_secure", "screen", "preview", "hide")
        ),
        SearchResultItem(
            id = "export_backup",
            title = "Export Backup",
            subtitle = "Create a complete ZIP archive of journal entries, tags, and recordings",
            parentCategory = "Sync & Backup > Local Backup",
            targetPreferenceKey = "export_backup",
            targetSubScreen = SettingsSubScreen.SYNC_BACKUP,
            keywords = listOf("zip", "export", "backup", "archive", "save", "share")
        ),
        SearchResultItem(
            id = "import_backup",
            title = "Import Backup",
            subtitle = "Restore entries and media from a previously exported ZIP backup",
            parentCategory = "Sync & Backup > Local Backup",
            targetPreferenceKey = "import_backup",
            targetSubScreen = SettingsSubScreen.SYNC_BACKUP,
            keywords = listOf("zip", "import", "restore", "backup", "archive", "load")
        ),
        SearchResultItem(
            id = "is_folder_enabled",
            title = "Enable Folder",
            subtitle = "Control folder visibility across the sidebar, tags, and notes",
            parentCategory = "Tag Organiser > Organisation",
            targetPreferenceKey = "is_folder_enabled",
            targetSubScreen = SettingsSubScreen.TAG_ORGANISER,
            keywords = listOf("folder", "directory", "sidebar", "organise", "organize")
        ),
        SearchResultItem(
            id = "is_notes_organisation_enabled",
            title = "Notes Organisation",
            subtitle = "Show organise action button when selecting notes in the journal screen",
            parentCategory = "Tag Organiser > Organisation",
            targetPreferenceKey = "is_notes_organisation_enabled",
            targetSubScreen = SettingsSubScreen.TAG_ORGANISER,
            keywords = listOf("notes", "organise", "organize", "selection", "bulk")
        ),
        SearchResultItem(
            id = "is_topics_enabled",
            title = "Topics (#)",
            subtitle = "Organise notes with topic hashtags (#work, #ideas)",
            parentCategory = "Tag Organiser > Choose Tags",
            targetPreferenceKey = "is_topics_enabled",
            targetSubScreen = SettingsSubScreen.TAG_ORGANISER,
            keywords = listOf("topic", "hashtag", "tag", "#")
        ),
        SearchResultItem(
            id = "is_people_enabled",
            title = "People (@)",
            subtitle = "Mention and link people in notes (@john, @sarah)",
            parentCategory = "Tag Organiser > Choose Tags",
            targetPreferenceKey = "is_people_enabled",
            targetSubScreen = SettingsSubScreen.TAG_ORGANISER,
            keywords = listOf("people", "person", "mention", "tag", "@")
        ),
        SearchResultItem(
            id = "is_mood_enabled",
            title = "Mood",
            subtitle = "Track emotional context and mood trends with emojis",
            parentCategory = "Tag Organiser > Choose Tags",
            targetPreferenceKey = "is_mood_enabled",
            targetSubScreen = SettingsSubScreen.TAG_ORGANISER,
            keywords = listOf("mood", "emoji", "emotion", "feeling", "tag")
        )
    )

    fun search(query: String): List<SearchResultItem> {
        if (query.isBlank()) return emptyList()
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        return allSettingItems.filter { item ->
            val searchableFields = buildList {
                add(item.title)
                add(item.subtitle)
                add(item.parentCategory)
                add(item.targetPreferenceKey)
                addAll(item.keywords)
            }
            tokens.all { token ->
                searchableFields.any { field -> field.contains(token, ignoreCase = true) }
            }
        }
    }
}
