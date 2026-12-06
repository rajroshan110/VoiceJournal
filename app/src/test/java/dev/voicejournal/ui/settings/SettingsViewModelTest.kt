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
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.PRIVACY_SECURITY })
        assertTrue(items.any { it.targetSubScreen == SettingsSubScreen.SYNC_BACKUP })
    }

    @Test
    fun settingRegistry_whisperModelAndLanguageSearch_returnsUpdatedGeneralItems() {
        val languageResults = SettingRegistry.search("Language")
        val langItem = languageResults.firstOrNull { it.id == "transcription_language" }
        assertTrue("Expected transcription_language in Language search results", langItem != null)
        assertEquals(SettingsSubScreen.GENERAL, langItem?.targetSubScreen)

        val parakeetResults = SettingRegistry.search("Parakeet")
        val parakeetModelItem = parakeetResults.firstOrNull { it.id == "whisper_model" }
        assertTrue("Expected whisper_model in Parakeet search results", parakeetModelItem != null)
        assertEquals(SettingsSubScreen.GENERAL, parakeetModelItem?.targetSubScreen)

        val smallResults = SettingRegistry.search("Whisper Small")
        assertTrue(
            "Expected whisper_model in Whisper Small search results",
            smallResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.GENERAL }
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
