package dev.voicejournal.ui.settings

import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.notedetail.NoteDetailUiState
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
    fun settingRegistry_transcriptionModelsSearch_returnsTranscriptionModelsItems() {
        val parakeetResults = SettingRegistry.search("parakeet")
        val parakeetModelItem = parakeetResults.firstOrNull { it.id == "whisper_model" }
        assertTrue("Expected whisper_model in parakeet search results", parakeetModelItem != null)
        assertEquals(SettingsSubScreen.TRANSCRIPTION_MODELS, parakeetModelItem?.targetSubScreen)

        val hindiResults = SettingRegistry.search("hindi")
        assertTrue(
            "Expected whisper_model in hindi search results",
            hindiResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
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

        val omnilingualResults = SettingRegistry.search("Omnilingual")
        assertTrue(
            "Expected whisper_model in Omnilingual search results",
            omnilingualResults.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        listOf(
            "indic", "ai4bharat", "bhashini", "hindi",
            "sensevoice", "hinglish", "oriserve", "romanized",
            "omnilingual", "meta", "1600", "global", "arabic",
            "tamil", "marathi", "bengali", "telugu",
            "chinese", "japanese", "korean"
        ).forEach { query ->
            val results = SettingRegistry.search(query)
            assertTrue(
                "Expected whisper_model in '$query' search results",
                results.any { it.id == "whisper_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
            )
        }

        val hasStaleModelCopy = SettingRegistry.allSettingItems.any { item ->
            item.title.contains("Base Q5", ignoreCase = true) ||
                item.subtitle.contains("Base Q5", ignoreCase = true) ||
                item.title.contains("Large v3 Turbo", ignoreCase = true) ||
                item.subtitle.contains("Large v3 Turbo", ignoreCase = true) ||
                item.title.contains("Whisper Small", ignoreCase = true) ||
                item.subtitle.contains("Whisper Small", ignoreCase = true)
        }
        assertFalse("SettingRegistry should not retain stale model copy", hasStaleModelCopy)
        assertFalse(
            "SettingRegistry should not retain Whisper-only transcription_language item",
            SettingRegistry.allSettingItems.any { it.id == "transcription_language" }
        )
    }

    @Test
    fun noteDetailUiState_availableDownloadedModelOptions_listsDownloadedModelsAndActiveState() {
        val emptyState = NoteDetailUiState()
        assertTrue(emptyState.availableDownloadedModelOptions().isEmpty())

        val state = NoteDetailUiState(
            selectedModelSpec = SttModelSpec.OMNILINGUAL_ASR,
            downloadedModels = setOf(SttModelSpec.PARAKEET_ULTRA, SttModelSpec.OMNILINGUAL_ASR),
            selectedIndicVariant = IndicConformerVariant.HI,
            downloadedIndicVariants = setOf(IndicConformerVariant.HI, IndicConformerVariant.TA)
        )
        val options = state.availableDownloadedModelOptions()
        assertEquals(4, options.size)
        assertTrue(options.any { it.spec == SttModelSpec.PARAKEET_ULTRA && !it.isActive })
        assertTrue(options.any { it.spec == SttModelSpec.OMNILINGUAL_ASR && it.isActive })
        assertTrue(
            options.any {
                it.spec == SttModelSpec.INDIC_CONFORMER &&
                    it.indicVariant == IndicConformerVariant.HI &&
                    it.displayLabel == "IndicConformer · Hindi (hi)" &&
                    !it.isActive
            }
        )
        assertTrue(
            options.any {
                it.spec == SttModelSpec.INDIC_CONFORMER &&
                    it.indicVariant == IndicConformerVariant.TA &&
                    it.displayLabel == "IndicConformer · Tamil (ta)" &&
                    !it.isActive
            }
        )
    }

    @Test
    fun settingRegistry_navigationBarSearch_returnsNavigationBarItemsWithDetailFlag() {
        val navBarResults = SettingRegistry.search("navigation bar")
        val expectedIds = listOf(
            "navigation_bar",
            "nav_bar_glass_enabled",
            "nav_bar_round_glass",
            "nav_bar_glass_edge",
            "nav_bar_bottom_margin",
            "nav_bar_size",
            "nav_bar_disable_auto_hide"
        )
        expectedIds.forEach { id ->
            val item = navBarResults.firstOrNull { it.id == id }
            assertTrue("Expected $id in navigation bar search results", item != null)
            assertEquals(SettingsSubScreen.GENERAL, item?.targetSubScreen)
            assertTrue("Expected opensNavigationBarDetail == true for $id", item?.opensNavigationBarDetail == true)
        }

        val opacityResults = SettingRegistry.search("glass opacity")
        val opacityItem = opacityResults.firstOrNull { it.id == "nav_bar_glass_opacity" }
        assertTrue("Expected nav_bar_glass_opacity in glass opacity search results", opacityItem != null)
        assertEquals(SettingsSubScreen.GENERAL, opacityItem?.targetSubScreen)
        assertTrue("Expected opensNavigationBarDetail == true for nav_bar_glass_opacity", opacityItem?.opensNavigationBarDetail == true)

        val autoHideResults = SettingRegistry.search("auto-hiding")
        val autoHideItem = autoHideResults.firstOrNull { it.id == "nav_bar_disable_auto_hide" }
        assertTrue("Expected nav_bar_disable_auto_hide in auto-hiding search results", autoHideItem != null)
        assertTrue("Expected opensNavigationBarDetail == true for nav_bar_disable_auto_hide", autoHideItem?.opensNavigationBarDetail == true)

        val swipeResults = SettingRegistry.search("glide")
        val swipeItem = swipeResults.firstOrNull { it.id == "nav_bar_tab_swipe_enabled" }
        assertTrue("Expected nav_bar_tab_swipe_enabled in glide search results", swipeItem != null)
        assertEquals(SettingsSubScreen.GENERAL, swipeItem?.targetSubScreen)
        assertTrue("Expected opensNavigationBarDetail == true for nav_bar_tab_swipe_enabled", swipeItem?.opensNavigationBarDetail == true)
    }
}
