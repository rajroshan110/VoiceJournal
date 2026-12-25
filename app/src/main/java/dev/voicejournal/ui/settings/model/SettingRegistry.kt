package dev.voicejournal.ui.settings.model

data class SearchResultItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val parentCategory: String,
    val targetPreferenceKey: String,
    val targetSubScreen: SettingsSubScreen,
    val keywords: List<String> = emptyList(),
    val opensNavigationBarDetail: Boolean = false,
    val opensThemeGallery: Boolean = false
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
            subtitle = "Choose from 6 light and 6 dark themes, or pair day and night looks with System Default",
            parentCategory = "General Settings > Appearance",
            targetPreferenceKey = "app_theme",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf(
                "theme", "dark", "light", "system", "appearance", "palette", "color", "gallery",
                "paper", "charcoal", "nocturne", "alabaster", "studio",
                "sage", "botanical", "green", "coastal", "mist", "blue", "indigo",
                "blush", "vellum", "rose", "plum", "amber", "linen", "gold",
                "midnight", "navy", "amethyst", "lavender", "purple", "dusk",
                "espresso", "cocoa", "brown", "study", "obsidian", "oled", "black", "amoled"
            ),
            opensThemeGallery = true
        ),
        SearchResultItem(
            id = "journal_feed_style",
            title = "Journal Feed Layout",
            subtitle = "Switch between Editorial, Classic, and Compact layouts",
            parentCategory = "General Settings > Appearance",
            targetPreferenceKey = "journal_feed_style",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("journal", "feed", "layout", "editorial", "classic", "compact", "cards", "timeline", "style")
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
            targetPreferenceKey = "stt_model",
            targetSubScreen = SettingsSubScreen.TRANSCRIPTION_MODELS,
            keywords = listOf("speech", "stt", "voice", "transcription", "offline", "enable", "disable")
        ),
        SearchResultItem(
            id = "stt_model",
            title = "Voice Transcription Models",
            subtitle = "Parakeet Ultra, IndicConformer (22 Indian Langs), Oriserve Hinglish (Swift), and SenseVoiceSmall (INT8)",
            parentCategory = "Voice Transcription Models > Models",
            targetPreferenceKey = "stt_model",
            targetSubScreen = SettingsSubScreen.TRANSCRIPTION_MODELS,
            keywords = listOf(
                "parakeet", "ultra", "indicconformer", "indic", "ai4bharat", "bhashini",
                "hinglish", "oriserve", "swift", "romanized",
                "sensevoice", "sense",
                "hindi", "assamese", "bengali", "bodo", "dogri", "gujarati",
                "kannada", "kashmiri", "konkani", "maithili", "malayalam", "manipuri",
                "marathi", "nepali", "odia", "punjabi", "sanskrit", "santali",
                "sindhi", "tamil", "telugu", "urdu",
                "devanagari", "english", "chinese", "japanese", "korean", "cantonese",
                "european", "vad", "offline", "voice", "transcription",
                "model", "download", "delete"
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
            id = "daily_reminder",
            title = "Daily Reminder",
            subtitle = "Optional gentle notification at your chosen time and days to record a note",
            parentCategory = "General Settings > Journaling & Editor",
            targetPreferenceKey = "daily_reminder",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("reminder", "notification", "daily", "alarm", "schedule", "10am", "prompt", "nudge", "habit")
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
            id = "is_internet_access_enabled",
            title = "Internet Access",
            subtitle = "Allow or block all network connections used for downloading transcription models",
            parentCategory = "Privacy & Security > Network",
            targetPreferenceKey = "is_internet_access_enabled",
            targetSubScreen = SettingsSubScreen.PRIVACY_SECURITY,
            keywords = listOf("internet", "network", "offline", "wifi", "data", "download", "airgap", "permission")
        ),
        SearchResultItem(
            id = "encrypt_backup",
            title = "Encrypt Exported Backups",
            subtitle = "Password-protect exported backup files (.vjbackup.enc) with AES-256 encryption",
            parentCategory = "Sync & Backup > Local Backup",
            targetPreferenceKey = "encrypt_backup",
            targetSubScreen = SettingsSubScreen.SYNC_BACKUP,
            keywords = listOf("encrypt", "encryption", "password", "passphrase", "protect", "aes", "security", "backup", "lock", "private")
        ),
        SearchResultItem(
            id = "auto_backup",
            title = "Automatic Backup",
            subtitle = "Save a daily backup to a chosen folder and delete old auto-backups after 3 days",
            parentCategory = "Sync & Backup > Local Backup",
            targetPreferenceKey = "auto_backup",
            targetSubScreen = SettingsSubScreen.SYNC_BACKUP,
            keywords = listOf("auto", "automatic", "schedule", "daily", "folder", "retention", "delete", "cleanup", "3 days", "backup", "export")
        ),
        SearchResultItem(
            id = "export_backup",
            title = "Export Backup",
            subtitle = "Create a complete ZIP or encrypted (.vjbackup.enc) archive of entries, tags, and recordings",
            parentCategory = "Sync & Backup > Local Backup",
            targetPreferenceKey = "export_backup",
            targetSubScreen = SettingsSubScreen.SYNC_BACKUP,
            keywords = listOf("zip", "enc", "export", "backup", "archive", "save", "share")
        ),
        SearchResultItem(
            id = "import_backup",
            title = "Import Backup",
            subtitle = "Restore entries and media from a ZIP or encrypted (.vjbackup.enc) backup",
            parentCategory = "Sync & Backup > Local Backup",
            targetPreferenceKey = "import_backup",
            targetSubScreen = SettingsSubScreen.SYNC_BACKUP,
            keywords = listOf("zip", "enc", "import", "restore", "backup", "archive", "load")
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
        ),
        SearchResultItem(
            id = "navigation_bar",
            title = "Navigation bar",
            subtitle = "Customize floating glass capsule, opacity, size, and auto-hide behavior",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "navigation_bar",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("navigation", "bar", "navbar", "bottom", "glass", "capsule", "floating", "dock"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_glass_enabled",
            title = "Enable glass navigation bar",
            subtitle = "Shows the navigation bar as a floating, rounded, translucent capsule",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_glass_enabled",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("glass", "navigation", "bar", "floating", "capsule", "translucent", "docked"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_glass_opacity",
            title = "Glass opacity",
            subtitle = "Adjust the transparency level of the glass navigation bar",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_glass_opacity",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("glass", "opacity", "transparency", "alpha", "blur", "frosted"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_round_glass",
            title = "Round glass navigation bar",
            subtitle = "Gives the glass navigation bar round ends, instead of rounded corners",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_round_glass",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("round", "pill", "capsule", "corners", "glass", "navigation", "bar"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_glass_edge",
            title = "Glass navigation bar edge",
            subtitle = "Draws the light edge around the glass navigation bar",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_glass_edge",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("edge", "border", "outline", "stroke", "glass", "navigation", "bar"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_bottom_margin",
            title = "Glass navigation bar bottom margin",
            subtitle = "Adjust the space between the glass navigation bar and the bottom of the screen",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_bottom_margin",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("margin", "bottom", "padding", "offset", "space", "glass", "navigation", "bar"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_size",
            title = "Glass navigation bar size",
            subtitle = "Adjust the height, width and button spacing of the glass navigation bar",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_size",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("size", "height", "width", "spacing", "button", "preview", "glass", "navigation", "bar"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_disable_auto_hide",
            title = "Disable auto-hiding navigation bar",
            subtitle = "Keeps the navigation bar visible while scrolling",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_disable_auto_hide",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("auto", "hide", "autohide", "scroll", "visible", "sticky", "navigation", "bar"),
            opensNavigationBarDetail = true
        ),
        SearchResultItem(
            id = "nav_bar_tab_swipe_enabled",
            title = "Swipe to switch tabs",
            subtitle = "Swipe horizontally across tabs or glide along the navigation bar",
            parentCategory = "General Settings > Navigation Bar",
            targetPreferenceKey = "nav_bar_tab_swipe_enabled",
            targetSubScreen = SettingsSubScreen.GENERAL,
            keywords = listOf("swipe", "glide", "gesture", "tab", "switch", "slide", "navigation", "bar"),
            opensNavigationBarDetail = true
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
