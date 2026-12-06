package dev.voicejournal.ui.settings

import dev.voicejournal.ui.settings.model.SettingRegistry
import dev.voicejournal.ui.settings.model.SettingsSubScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsViewModelTest {

    @Test
    fun settingRegistry_search_filtersResultsCorrectly() {
        val themeResults = SettingRegistry.search("Theme")
        assertTrue(themeResults.any { it.id == "app_theme" })

        val formatResults = SettingRegistry.search("WAV")
        assertTrue(formatResults.any { it.id == "audio_format" })

        val emptyResults = SettingRegistry.search("non_existent_query_xyz")
        assertTrue(emptyResults.isEmpty())
    }

    @Test
    fun settingRegistry_allSettingItems_containsRequiredCategories() {
        val items = SettingRegistry.allSettingItems
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.GENERAL })
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS })
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.PRIVACY_SECURITY })
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.SYNC_BACKUP })
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.TAG_ORGANISER })
    }

    @Test
    fun settingRegistry_transcriptionModelsAndLanguageSearch_returnsTranscriptionModelsItems() {
        val languageResults = SettingRegistry.search("language")
        val langItem = languageResults.firstOrNull { it.id == "transcription_language" }
        assertTrue("Expected transcription_language in language search results", langItem != null)
        assertEquals(SettingsSubScreen.TRANSCRIPTION_MODELS, langItem?.targetSubScreen)

        val parakeetResults = SettingRegistry.search("parakeet")
        val parakeetModelItem = parakeetResults.firstOrNull { it.id == "whisper_model" }
        assertTrue("Expected whisper_model in parakeet search results", parakeetModelItem != null)
        assertEquals(SettingsSubScreen.TRANSCRIPTION_MODELS, parakeetModelItem?.targetSubScreen)

        val hindiResults = SettingRegistry.search("hindi")
        assertTrue(
            "Expected whisper_model in hindi search results",
            hindiResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )
        assertTrue(
            "Expected transcription_language in hindi search results",
            hindiResults.any { it.id == "transcription_language" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        val vadResults = SettingRegistry.search("vad")
        assertTrue(
            "Expected whisper_model in vad search results",
            vadResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        val voiceTranscriptionResults = SettingRegistry.search("voice transcription")
        assertTrue(
            "Expected whisper_model in voice transcription search results",
            voiceTranscriptionResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )
        assertTrue(
            "Expected speech_to_text_enabled in voice transcription search results",
            voiceTranscriptionResults.any { it.id == "speech_to_text_enabled" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )
        assertTrue(
            "Expected transcription_language in voice transcription search results",
            voiceTranscriptionResults.any { it.id == "transcription_language" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        val smallResults = SettingRegistry.search("Whisper Small")
        assertTrue(
            "Expected whisper_model in Whisper Small search results",
            smallResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        val hasStaleModelCopy = SettingRegistry.allSettingItems.any { item ->
            item.title.contains("Base Q5", ignoreCase = true) ||
                item.subtitle.contains("Base Q5", ignoreCase = true) ||
                item.title.contains("Large v3 Turbo", ignoreCase = true) ||
                item.subtitle.contains("Large v3 Turbo", ignoreCase = true)
        }
        assertFalse("SettingRegistry should not retain stale model copy", hasStaleModelCopy)
    }
}
