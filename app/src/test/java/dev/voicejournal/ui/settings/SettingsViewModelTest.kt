package dev.voicejournal.ui.settings

import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.notedetail.NoteDetailUiState
import dev.voicejournal.ui.settings.model.SettingRegistry
import dev.voicejournal.ui.settings.model.SettingsSubScreen
import dev.voicejournal.ui.settings.screens.computeIndicVariantSizeBytes
import dev.voicejournal.ui.settings.screens.computeInstalledModelsSizeBytes
import dev.voicejournal.ui.settings.screens.formatModelSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsViewModelTest {

    @Test
    fun settingRegistry_search_filtersResultsCorrectly() {
        val themeResults = SettingRegistry.search("Theme")
        assertTrue(themeResults.any { it.id == "app_theme" })

        val layoutResults = SettingRegistry.search("Classic")
        assertTrue(layoutResults.any { it.id == "journal_feed_style" })

        val formatResults = SettingRegistry.search("WAV")
        assertTrue(formatResults.any { it.id == "audio_format" })

        val encryptResults = SettingRegistry.search("encrypt")
        assertTrue(encryptResults.any { it.id == "encrypt_backup" && it.targetSubScreen == SettingsSubScreen.SYNC_BACKUP })

        val passwordResults = SettingRegistry.search("password")
        assertTrue(passwordResults.any { it.id == "encrypt_backup" && it.targetSubScreen == SettingsSubScreen.SYNC_BACKUP })

        val autoBackupResults = SettingRegistry.search("automatic")
        assertTrue(autoBackupResults.any { it.id == "auto_backup" && it.targetSubScreen == SettingsSubScreen.SYNC_BACKUP })

        val retentionResults = SettingRegistry.search("3 days")
        assertTrue(retentionResults.any { it.id == "auto_backup" && it.targetSubScreen == SettingsSubScreen.SYNC_BACKUP })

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
        val parakeetModelItem = parakeetResults.firstOrNull { it.id == "stt_model" }
        assertTrue("Expected stt_model in parakeet search results", parakeetModelItem != null)
        assertEquals(SettingsSubScreen.TRANSCRIPTION_MODELS, parakeetModelItem?.targetSubScreen)

        val hindiResults = SettingRegistry.search("hindi")
        assertTrue(
            "Expected stt_model in hindi search results",
            hindiResults.any { it.id == "stt_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        val vadResults = SettingRegistry.search("vad")
        assertTrue(
            "Expected stt_model in vad search results",
            vadResults.any { it.id == "stt_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        val voiceTranscriptionResults = SettingRegistry.search("voice transcription")
        assertTrue(
            "Expected stt_model in voice transcription search results",
            voiceTranscriptionResults.any { it.id == "stt_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )
        assertTrue(
            "Expected speech_to_text_enabled in voice transcription search results",
            voiceTranscriptionResults.any { it.id == "speech_to_text_enabled" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
        )

        listOf(
            "indic", "ai4bharat", "bhashini", "hindi",
            "sensevoice", "hinglish", "oriserve", "romanized",
            "tamil", "marathi", "bengali", "telugu",
            "chinese", "japanese", "korean"
        ).forEach { query ->
            val results = SettingRegistry.search(query)
            assertTrue(
                "Expected stt_model in '$query' search results",
                results.any { it.id == "stt_model" && it.targetSubScreen == SettingsSubScreen.TRANSCRIPTION_MODELS }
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
            selectedModelSpec = SttModelSpec.SENSE_VOICE,
            downloadedModels = setOf(SttModelSpec.PARAKEET_ULTRA, SttModelSpec.SENSE_VOICE),
            selectedIndicVariant = IndicConformerVariant.HI,
            downloadedIndicVariants = setOf(IndicConformerVariant.HI, IndicConformerVariant.TA)
        )
        val options = state.availableDownloadedModelOptions()
        assertEquals(4, options.size)
        assertTrue(options.any { it.spec == SttModelSpec.PARAKEET_ULTRA && !it.isActive })
        assertTrue(options.any { it.spec == SttModelSpec.SENSE_VOICE && it.isActive })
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

    @Test
    fun computeInstalledModelsSizeBytes_countsSharedIndicFilesOnce() {
        assertEquals(0L, computeInstalledModelsSizeBytes(emptySet(), emptySet()))

        assertEquals(
            SttModelSpec.PARAKEET_ULTRA.sizeBytes,
            computeInstalledModelsSizeBytes(setOf(SttModelSpec.PARAKEET_ULTRA), emptySet())
        )

        val sharedTokens = IndicConformerVariant.TOKENS_FILE_SPEC.expectedSizeBytes
        val sharedPunct = IndicConformerVariant.PUNCT_FILE_SPECS.sumOf { it.expectedSizeBytes }
        val expectedTwoIndic = IndicConformerVariant.HI.modelFileSpec.expectedSizeBytes +
            IndicConformerVariant.TA.modelFileSpec.expectedSizeBytes +
            sharedTokens +
            sharedPunct

        assertEquals(
            expectedTwoIndic,
            computeInstalledModelsSizeBytes(
                downloadedModels = setOf(SttModelSpec.INDIC_CONFORMER),
                downloadedIndicVariants = setOf(IndicConformerVariant.HI, IndicConformerVariant.TA)
            )
        )

        assertEquals(
            SttModelSpec.SENSE_VOICE.sizeBytes + expectedTwoIndic,
            computeInstalledModelsSizeBytes(
                downloadedModels = setOf(SttModelSpec.SENSE_VOICE),
                downloadedIndicVariants = setOf(IndicConformerVariant.HI, IndicConformerVariant.TA)
            )
        )
    }

    @Test
    fun formatModelSize_formatsMbAndGbCleanly() {
        assertEquals("~0 MB", formatModelSize(0L))
        assertEquals("~198 MB", formatModelSize(197_677_836L))
        assertEquals("~685 MB", formatModelSize(684_624_010L))
        assertEquals("~999 MB", formatModelSize(999_499_999L))
        assertEquals("~1.0 GB", formatModelSize(999_500_000L))
        assertEquals("~1.1 GB", formatModelSize(1_084_624_010L))
        assertEquals("~1.3 GB", formatModelSize(1_280_000_000L))
        assertEquals("~2.0 GB", formatModelSize(2_000_000_000L))
    }

    @Test
    fun computeIndicVariantSizeBytes_excludesSharedAssetsWhenAlreadyDownloaded() {
        val hi = IndicConformerVariant.HI
        val ta = IndicConformerVariant.TA

        // First download includes shared tokens and neural punctuation
        assertEquals(hi.totalSizeBytes, computeIndicVariantSizeBytes(hi, emptySet()))

        // Second download excludes already-installed shared weights
        assertEquals(ta.modelFileSpec.expectedSizeBytes, computeIndicVariantSizeBytes(ta, setOf(hi)))

        // Sole installed variant reflects full on-device footprint
        assertEquals(hi.totalSizeBytes, computeIndicVariantSizeBytes(hi, setOf(hi)))

        // With 2+ installed, each variant reports only its own language weights
        assertEquals(hi.modelFileSpec.expectedSizeBytes, computeIndicVariantSizeBytes(hi, setOf(hi, ta)))
        assertEquals(ta.modelFileSpec.expectedSizeBytes, computeIndicVariantSizeBytes(ta, setOf(hi, ta)))

        // Deleting last remaining variant removes shared assets; deleting one of many does not
        assertEquals(hi.totalSizeBytes, computeIndicVariantSizeBytes(hi, setOf(hi), isDeleteAction = true))
        assertEquals(hi.modelFileSpec.expectedSizeBytes, computeIndicVariantSizeBytes(hi, setOf(hi, ta), isDeleteAction = true))
    }
}
