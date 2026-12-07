package dev.voicejournal.transcription.model

/**
 * Registry of Whisper's supported transcription languages (matching whisper.cpp `g_lang`),
 * pinned with Auto-Detect, English, and Hindi first, followed by all remaining languages sorted alphabetically.
 */
data class WhisperLanguage(
    val code: String,
    val displayName: String,
    val nativeName: String? = null
) {
    companion object {
        val AUTO = WhisperLanguage(code = "auto", displayName = "Auto-Detect")
        val ENGLISH = WhisperLanguage(code = "en", displayName = "English", nativeName = "English")
        val HINDI = WhisperLanguage(code = "hi", displayName = "Hindi", nativeName = "हिन्दी")

        private val OTHER_LANGUAGES: List<WhisperLanguage> = listOf(
            WhisperLanguage("af", "Afrikaans", "Afrikaans"),
            WhisperLanguage("sq", "Albanian", "Shqip"),
            WhisperLanguage("am", "Amharic", "አማርኛ"),
            WhisperLanguage("ar", "Arabic", "العربية"),
            WhisperLanguage("hy", "Armenian", "Հայերեն"),
            WhisperLanguage("as", "Assamese", "অসমীয়া"),
            WhisperLanguage("az", "Azerbaijani", "Azərbaycan"),
            WhisperLanguage("ba", "Bashkir", "Башҡортса"),
            WhisperLanguage("eu", "Basque", "Euskara"),
            WhisperLanguage("be", "Belarusian", "Беларуская"),
            WhisperLanguage("bn", "Bengali", "বাংলা"),
            WhisperLanguage("bs", "Bosnian", "Bosanski"),
            WhisperLanguage("br", "Breton", "Brezhoneg"),
            WhisperLanguage("bg", "Bulgarian", "Български"),
            WhisperLanguage("yue", "Cantonese", "粵語"),
            WhisperLanguage("ca", "Catalan", "Català"),
            WhisperLanguage("zh", "Chinese", "中文"),
            WhisperLanguage("hr", "Croatian", "Hrvatski"),
            WhisperLanguage("cs", "Czech", "Čeština"),
            WhisperLanguage("da", "Danish", "Dansk"),
            WhisperLanguage("nl", "Dutch", "Nederlands"),
            WhisperLanguage("et", "Estonian", "Eesti"),
            WhisperLanguage("fo", "Faroese", "Føroyskt"),
            WhisperLanguage("fi", "Finnish", "Suomi"),
            WhisperLanguage("fr", "French", "Français"),
            WhisperLanguage("gl", "Galician", "Galego"),
            WhisperLanguage("ka", "Georgian", "ქართული"),
            WhisperLanguage("de", "German", "Deutsch"),
            WhisperLanguage("el", "Greek", "Ελληνικά"),
            WhisperLanguage("gu", "Gujarati", "ગુજરાતી"),
            WhisperLanguage("ht", "Haitian Creole", "Kreyòl ayisyen"),
            WhisperLanguage("ha", "Hausa", "Hausa"),
            WhisperLanguage("haw", "Hawaiian", "ʻŌlelo Hawaiʻi"),
            WhisperLanguage("he", "Hebrew", "עברית"),
            WhisperLanguage("hu", "Hungarian", "Magyar"),
            WhisperLanguage("is", "Icelandic", "Íslenska"),
            WhisperLanguage("id", "Indonesian", "Bahasa Indonesia"),
            WhisperLanguage("it", "Italian", "Italiano"),
            WhisperLanguage("ja", "Japanese", "日本語"),
            WhisperLanguage("jw", "Javanese", "Basa Jawa"),
            WhisperLanguage("kn", "Kannada", "ಕನ್ನಡ"),
            WhisperLanguage("kk", "Kazakh", "Қазақша"),
            WhisperLanguage("km", "Khmer", "ភាសាខ្មែរ"),
            WhisperLanguage("ko", "Korean", "한국어"),
            WhisperLanguage("lo", "Lao", "ລາວ"),
            WhisperLanguage("la", "Latin", "Latina"),
            WhisperLanguage("lv", "Latvian", "Latviešu"),
            WhisperLanguage("ln", "Lingala", "Lingála"),
            WhisperLanguage("lt", "Lithuanian", "Lietuvių"),
            WhisperLanguage("lb", "Luxembourgish", "Lëtzebuergesch"),
            WhisperLanguage("mk", "Macedonian", "Македонски"),
            WhisperLanguage("mg", "Malagasy", "Malagasy"),
            WhisperLanguage("ms", "Malay", "Bahasa Melayu"),
            WhisperLanguage("ml", "Malayalam", "മലയാളം"),
            WhisperLanguage("mt", "Maltese", "Malti"),
            WhisperLanguage("mi", "Maori", "Māori"),
            WhisperLanguage("mr", "Marathi", "मराठी"),
            WhisperLanguage("mn", "Mongolian", "Монгол"),
            WhisperLanguage("my", "Myanmar", "မြန်မာ"),
            WhisperLanguage("ne", "Nepali", "नेपाली"),
            WhisperLanguage("no", "Norwegian", "Norsk"),
            WhisperLanguage("nn", "Nynorsk", "Nynorsk"),
            WhisperLanguage("oc", "Occitan", "Occitan"),
            WhisperLanguage("ps", "Pashto", "پښتو"),
            WhisperLanguage("fa", "Persian", "فارسی"),
            WhisperLanguage("pl", "Polish", "Polski"),
            WhisperLanguage("pt", "Portuguese", "Português"),
            WhisperLanguage("pa", "Punjabi", "ਪੰਜਾਬੀ"),
            WhisperLanguage("ro", "Romanian", "Română"),
            WhisperLanguage("ru", "Russian", "Русский"),
            WhisperLanguage("sa", "Sanskrit", "संस्कृतम्"),
            WhisperLanguage("sr", "Serbian", "Српски"),
            WhisperLanguage("sn", "Shona", "ChiShona"),
            WhisperLanguage("sd", "Sindhi", "سنڌي"),
            WhisperLanguage("si", "Sinhala", "සිංහල"),
            WhisperLanguage("sk", "Slovak", "Slovenčina"),
            WhisperLanguage("sl", "Slovenian", "Slovenščina"),
            WhisperLanguage("so", "Somali", "Soomaali"),
            WhisperLanguage("es", "Spanish", "Español"),
            WhisperLanguage("su", "Sundanese", "Basa Sunda"),
            WhisperLanguage("sw", "Swahili", "Kiswahili"),
            WhisperLanguage("sv", "Swedish", "Svenska"),
            WhisperLanguage("tl", "Tagalog", "Tagalog"),
            WhisperLanguage("tg", "Tajik", "Тоҷикӣ"),
            WhisperLanguage("ta", "Tamil", "தமிழ்"),
            WhisperLanguage("tt", "Tatar", "Татарча"),
            WhisperLanguage("te", "Telugu", "తెలుగు"),
            WhisperLanguage("th", "Thai", "ไทย"),
            WhisperLanguage("bo", "Tibetan", "བོད་ཡིག"),
            WhisperLanguage("tr", "Turkish", "Türkçe"),
            WhisperLanguage("tk", "Turkmen", "Türkmençe"),
            WhisperLanguage("uk", "Ukrainian", "Українська"),
            WhisperLanguage("ur", "Urdu", "اردو"),
            WhisperLanguage("uz", "Uzbek", "Oʻzbek"),
            WhisperLanguage("vi", "Vietnamese", "Tiếng Việt"),
            WhisperLanguage("cy", "Welsh", "Cymraeg"),
            WhisperLanguage("yi", "Yiddish", "ייִדיש"),
            WhisperLanguage("yo", "Yoruba", "Yorùbá")
        )

        val ALL: List<WhisperLanguage> =
            listOf(AUTO, ENGLISH, HINDI) + OTHER_LANGUAGES.sortedBy { it.displayName }

        private val BY_CODE: Map<String, WhisperLanguage> = ALL.associateBy { it.code }

        private val PARAKEET_SUPPORTED_CODES: Set<String> = setOf(
            "auto",
            "en", "de", "fr", "es", "it", "pt", "ru", "uk",
            "hr", "sl", "lv", "lt", "et", "fi", "sv", "da",
            "nl", "pl", "cs", "sk", "hu", "ro", "bg", "el", "mt"
        )

        private val INDIC_CONFORMER_SUPPORTED_CODES: Set<String> = setOf("auto") +
            IndicConformerVariant.entries.map { it.code }

        private val SENSE_VOICE_SUPPORTED_CODES: Set<String> = setOf(
            "auto", "zh", "en", "ja", "ko", "yue"
        )

        private val HINGLISH_SUPPORTED_CODES: Set<String> = setOf(
            "auto", "hi", "en"
        )

        fun isParakeetSupported(code: String?): Boolean {
            if (code.isNullOrBlank()) return true
            val normalized = code.trim().lowercase()
            val baseCode = normalized.substringBefore('-').substringBefore('_')
            return normalized in PARAKEET_SUPPORTED_CODES || baseCode in PARAKEET_SUPPORTED_CODES
        }

        fun isIndicConformerSupported(code: String?): Boolean {
            if (code.isNullOrBlank()) return true
            val normalized = code.trim().lowercase()
            val baseCode = normalized.substringBefore('-').substringBefore('_')
            return normalized in INDIC_CONFORMER_SUPPORTED_CODES || baseCode in INDIC_CONFORMER_SUPPORTED_CODES
        }

        fun isSenseVoiceSupported(code: String?): Boolean {
            if (code.isNullOrBlank()) return true
            val normalized = code.trim().lowercase()
            val baseCode = normalized.substringBefore('-').substringBefore('_')
            return normalized in SENSE_VOICE_SUPPORTED_CODES || baseCode in SENSE_VOICE_SUPPORTED_CODES
        }

        fun isHinglishSupported(code: String?): Boolean {
            if (code.isNullOrBlank()) return true
            val normalized = code.trim().lowercase()
            val baseCode = normalized.substringBefore('-').substringBefore('_')
            return normalized in HINGLISH_SUPPORTED_CODES || baseCode in HINGLISH_SUPPORTED_CODES
        }

        fun findByCode(code: String?): WhisperLanguage? {
            if (code.isNullOrBlank()) return null
            val normalized = code.trim().lowercase()
            return BY_CODE[normalized]
                ?: BY_CODE[normalized.substringBefore('-').substringBefore('_')]
        }

        fun fromCode(code: String?): WhisperLanguage = findByCode(code) ?: AUTO
    }
}
