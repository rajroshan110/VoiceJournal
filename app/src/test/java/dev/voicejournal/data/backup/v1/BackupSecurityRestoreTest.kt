package dev.voicejournal.data.backup.v1

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import dev.voicejournal.data.backup.v1.dto.AppearancePreferences
import dev.voicejournal.data.backup.v1.dto.BackupAttachment
import dev.voicejournal.data.backup.v1.dto.BackupPreferences
import dev.voicejournal.data.backup.v1.dto.DataManagementPreferences
import dev.voicejournal.data.backup.v1.dto.DisplayPreferences
import dev.voicejournal.data.backup.v1.dto.EditorPreferences
import dev.voicejournal.data.backup.v1.dto.NavigationBarPreferences
import dev.voicejournal.data.backup.v1.dto.RecordingPreferences
import dev.voicejournal.data.backup.v1.dto.SecurityPreferences
import dev.voicejournal.data.backup.v1.dto.TranscriptionPreferences
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.AppDatabase
import dev.voicejournal.data.local.db.dao.EntryImageDao
import dev.voicejournal.data.local.db.dao.JournalEntryDao
import dev.voicejournal.data.local.db.dao.TagDao
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.journal.components.SortOption
import dev.voicejournal.ui.theme.AppThemeMode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.UUID

class BackupSecurityRestoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mockContext: Context
    private lateinit var mockDatabase: AppDatabase
    private lateinit var mockPrefsManager: UserPreferencesManager
    private lateinit var mockEntryDao: JournalEntryDao
    private lateinit var mockTagDao: TagDao
    private lateinit var mockImageDao: EntryImageDao
    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var restorer: BackupRestorer

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0

        mockkStatic("androidx.room.RoomDatabaseKt")

        filesDir = tempFolder.newFolder("files")
        cacheDir = tempFolder.newFolder("cache")

        mockEntryDao = mockk(relaxed = true)
        mockTagDao = mockk(relaxed = true)
        mockImageDao = mockk(relaxed = true)

        mockContext = mockk(relaxed = true) {
            every { this@mockk.filesDir } returns this@BackupSecurityRestoreTest.filesDir
            every { this@mockk.cacheDir } returns this@BackupSecurityRestoreTest.cacheDir
        }
        mockDatabase = mockk(relaxed = true) {
            every { journalEntryDao() } returns mockEntryDao
            every { tagDao() } returns mockTagDao
            every { entryImageDao() } returns mockImageDao
        }
        coEvery { mockDatabase.withTransaction(any<suspend () -> Any?>()) } coAnswers {
            val block = secondArg<suspend () -> Any?>()
            block()
        }
        mockPrefsManager = mockk(relaxed = true)
        restorer = BackupRestorer(mockContext, mockDatabase, mockPrefsManager)
    }

    @After
    fun teardown() {
        unmockkStatic("androidx.room.RoomDatabaseKt")
        unmockkStatic(Log::class)
    }

    @Test
    fun `restorePreferences never modifies appLockMode, customPin, or timeout regardless of backup security settings`() = runBlocking {
        // Combination 1: Backup contains CUSTOM_PIN with IMMEDIATELY timeout
        val backupWithPin = BackupPreferences(
            recording = RecordingPreferences(audioFormat = "m4a_aac_128kbps"),
            appearance = AppearancePreferences(themeMode = "light_premium"),
            security = SecurityPreferences(
                appLockMode = "custom_pin",
                appLockTimeout = "immediately",
                screenPrivacyEnabled = true
            )
        )

        restorer.restorePreferences(backupWithPin)

        // Verify non-security and standalone screen privacy preferences were restored
        coVerify(exactly = 1) { mockPrefsManager.setAudioFormat(AudioFormat.M4A_AAC_128KBPS) }
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.LIGHT_PREMIUM) }
        coVerify(exactly = 1) { mockPrefsManager.setScreenPrivacyEnabled(true) }

        // Verify App Lock state was NEVER mutated
        coVerify(exactly = 0) { mockPrefsManager.setAppLockMode(any()) }
        coVerify(exactly = 0) { mockPrefsManager.setAppLockTimeout(any()) }
        coVerify(exactly = 0) { mockPrefsManager.setCustomPin(any()) }
        coVerify(exactly = 0) { mockPrefsManager.resetSecurityState(any()) }
    }

    @Test
    fun `restorePreferences preserves destination App Lock state for all backup security modes`() = runBlocking {
        val testModes = listOf("none", "biometric", "custom_pin", "unknown_mode")
        val testTimeouts = listOf("immediately", "one_minute", "five_minutes", "ten_minutes")

        for (mode in testModes) {
            for (timeout in testTimeouts) {
                val backup = BackupPreferences(
                    security = SecurityPreferences(
                        appLockMode = mode,
                        appLockTimeout = timeout,
                        screenPrivacyEnabled = false
                    )
                )

                restorer.restorePreferences(backup)
            }
        }

        // Across all 16 combinations, App Lock mutation methods must NEVER be called
        coVerify(exactly = 0) { mockPrefsManager.setAppLockMode(any()) }
        coVerify(exactly = 0) { mockPrefsManager.setAppLockTimeout(any()) }
        coVerify(exactly = 0) { mockPrefsManager.setCustomPin(any()) }
        coVerify(exactly = 0) { mockPrefsManager.resetSecurityState(any()) }
    }

    @Test
    fun `restorePreferences successfully restores all user preferences including standalone screen privacy`() = runBlocking {
        val backup = BackupPreferences(
            recording = RecordingPreferences(audioFormat = "wav_16khz"),
            transcription = TranscriptionPreferences(
                sttModel = "parakeet-ultra-v3",
                speechToTextEnabled = false,
                indicVariantCode = "hi"
            ),
            appearance = AppearancePreferences(themeMode = "dark"),
            display = DisplayPreferences(
                timeFormat = "twenty_four_hour",
                startOfWeek = "monday",
                insightDateRangeMode = "current_calendar",
                sortOption = "created_asc",
                folderGridView = false,
                tagGridView = false
            ),
            editor = EditorPreferences(markdownEnabled = true),
            dataManagement = DataManagementPreferences(trashRetentionDays = 14),
            security = SecurityPreferences(
                appLockMode = "custom_pin",
                screenPrivacyEnabled = true
            )
        )

        restorer.restorePreferences(backup)

        coVerify(exactly = 1) { mockPrefsManager.setAudioFormat(AudioFormat.WAV_16KHZ) }
        coVerify(exactly = 1) { mockPrefsManager.setSttModel("parakeet-ultra-v3") }
        coVerify(exactly = 1) { mockPrefsManager.setSpeechToTextEnabled(false) }
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.DARK) }
        coVerify(exactly = 1) { mockPrefsManager.setTimeFormat(TimeFormat.TWENTY_FOUR_HOUR) }
        coVerify(exactly = 1) { mockPrefsManager.setStartOfWeek(StartOfWeek.MONDAY) }
        coVerify(exactly = 1) { mockPrefsManager.setInsightDateRangeMode(InsightDateRangeMode.CURRENT_CALENDAR) }
        coVerify(exactly = 1) { mockPrefsManager.setSortOption(SortOption.CREATED_ASC) }
        coVerify(exactly = 1) { mockPrefsManager.setFolderIsGridView(false) }
        coVerify(exactly = 1) { mockPrefsManager.setTagIsGridView(false) }
        coVerify(exactly = 1) { mockPrefsManager.setMarkdownEnabled(true) }
        coVerify(exactly = 1) { mockPrefsManager.setScreenPrivacyEnabled(true) }

        // AppLockMode was in backup but must NOT be touched
        coVerify(exactly = 0) { mockPrefsManager.setAppLockMode(any()) }
    }

    @Test
    fun `restorePreferences ignores unknown or removed sttModel ids`() = runBlocking {
        val backup = BackupPreferences(
            transcription = TranscriptionPreferences(
                sttModel = "legacy-removed-model",
                speechToTextEnabled = true,
                indicVariantCode = "hi"
            )
        )

        restorer.restorePreferences(backup)

        coVerify(exactly = 0) { mockPrefsManager.setSttModel(any()) }
        coVerify(exactly = 1) { mockPrefsManager.setSpeechToTextEnabled(true) }
    }

    @Test
    fun `restore rejects invalid attachment uuid with SecurityException cause`() = runBlocking {
        val stagingDir = tempFolder.newFolder("staging_bad_uuid")
        val mediaFile = File(stagingDir, "media/test.wav").apply {
            parentFile?.mkdirs()
            writeText("audio")
        }
        val badAttachment = BackupAttachment(
            uuid = "../../evil",
            entryUuid = UUID.randomUUID().toString(),
            type = "audio",
            mimeType = "audio/wav",
            archivePath = "media/${mediaFile.name}",
            sha256 = "00".repeat(32),
            fileSizeBytes = mediaFile.length(),
            displayOrder = 0,
            createdAt = 1000L,
            metadata = mockk<JSONObject>(relaxed = true)
        )

        try {
            restorer.restore(
                stagingDir = stagingDir,
                entries = emptyList(),
                tags = emptyList(),
                attachments = listOf(badAttachment),
                preferences = null
            )
            fail("Expected IOException wrapping SecurityException")
        } catch (e: IOException) {
            assertTrue(e.cause is SecurityException)
        }

        coVerify(exactly = 0) { mockEntryDao.deleteAllJournalEntries() }
    }

    @Test
    fun `restore rejects invalid attachment archivePath with SecurityException cause`() = runBlocking {
        val stagingDir = tempFolder.newFolder("staging_bad_path")
        val badPaths = listOf("media/../secret.wav", "/media/test.wav", "recordings/test.wav")

        for (badPath in badPaths) {
            val badAttachment = BackupAttachment(
                uuid = UUID.randomUUID().toString(),
                entryUuid = UUID.randomUUID().toString(),
                type = "audio",
                mimeType = "audio/wav",
                archivePath = badPath,
                sha256 = "00".repeat(32),
                fileSizeBytes = 5L,
                displayOrder = 0,
                createdAt = 1000L,
                metadata = mockk<JSONObject>(relaxed = true)
            )

            try {
                restorer.restore(
                    stagingDir = stagingDir,
                    entries = emptyList(),
                    tags = emptyList(),
                    attachments = listOf(badAttachment),
                    preferences = null
                )
                fail("Expected IOException wrapping SecurityException for $badPath")
            } catch (e: IOException) {
                assertTrue("Expected SecurityException cause for $badPath", e.cause is SecurityException)
            }
        }
    }

    @Test
    fun `restore sanitizes unsafe attachment extension to default extension`() = runBlocking {
        val stagingDir = tempFolder.newFolder("staging_ext")
        val audioUuid = UUID.randomUUID().toString()
        val imageUuid = UUID.randomUUID().toString()

        val badAudio = File(stagingDir, "media/track.evil_long_ext").apply {
            parentFile?.mkdirs()
            writeText("audio-bytes")
        }
        val badImage = File(stagingDir, "media/pic.sh!").apply {
            parentFile?.mkdirs()
            writeText("image-bytes")
        }

        val attachments = listOf(
            BackupAttachment(
                uuid = audioUuid,
                entryUuid = UUID.randomUUID().toString(),
                type = "audio",
                mimeType = "audio/wav",
                archivePath = "media/${badAudio.name}",
                sha256 = "00".repeat(32),
                fileSizeBytes = badAudio.length(),
                displayOrder = 0,
                createdAt = 1000L,
                metadata = mockk<JSONObject>(relaxed = true)
            ),
            BackupAttachment(
                uuid = imageUuid,
                entryUuid = UUID.randomUUID().toString(),
                type = "image",
                mimeType = "image/jpeg",
                archivePath = "media/${badImage.name}",
                sha256 = "00".repeat(32),
                fileSizeBytes = badImage.length(),
                displayOrder = 1,
                createdAt = 1000L,
                metadata = mockk<JSONObject>(relaxed = true)
            )
        )

        restorer.restore(
            stagingDir = stagingDir,
            entries = emptyList(),
            tags = emptyList(),
            attachments = attachments,
            preferences = null
        )

        val restoredAudio = File(filesDir, "recordings/$audioUuid.wav")
        val restoredImage = File(filesDir, "images/$imageUuid.jpg")
        assertTrue("Expected sanitized .wav audio file", restoredAudio.exists())
        assertTrue("Expected sanitized .jpg image file", restoredImage.exists())
        assertFalse(File(filesDir, "recordings/$audioUuid.evil_long_ext").exists())
        assertFalse(File(filesDir, "images/$imageUuid.sh!").exists())
    }

    @Test
    fun `restorePreferences restores navigationBar preferences when present and preserves them when absent`() = runBlocking {
        val navPrefs = NavigationBarPreferences(
            glassEnabled = false,
            glassOpacityPercent = 42,
            roundGlass = false,
            glassEdgeEnabled = false,
            bottomMarginDp = 24,
            heightPercent = 120,
            maxWidthPercent = 82,
            buttonSpacingDp = 32,
            disableAutoHide = true,
            tabSwipeEnabled = false
        )

        restorer.restorePreferences(BackupPreferences(navigationBar = navPrefs))
        coVerify(exactly = 1) { mockPrefsManager.setNavBarGlassEnabled(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarGlassOpacity(42) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarRoundGlass(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarGlassEdgeEnabled(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarBottomMarginDp(24) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarHeightPercent(120) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarMaxWidthPercent(82) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarButtonSpacingDp(32) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarDisableAutoHide(true) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarTabSwipeEnabled(false) }

        // Legacy backup without navigation_bar leaves existing navigation bar preferences untouched
        io.mockk.clearMocks(mockPrefsManager, answers = false)
        restorer.restorePreferences(BackupPreferences(navigationBar = null))
        coVerify(exactly = 0) { mockPrefsManager.setNavBarGlassEnabled(any()) }
        coVerify(exactly = 0) { mockPrefsManager.setNavBarGlassOpacity(any()) }
        coVerify(exactly = 0) { mockPrefsManager.setNavBarTabSwipeEnabled(any()) }
    }

    @Test
    fun `serializePreferences and parsePreferences roundtrip transcription and navigationBar preferences`() = runBlocking {
        val serializer = BackupSerializer()
        val deserializer = BackupDeserializer()
        val customNavPrefs = NavigationBarPreferences(
            glassEnabled = false,
            glassOpacityPercent = 55,
            roundGlass = false,
            glassEdgeEnabled = false,
            bottomMarginDp = 18,
            heightPercent = 115,
            maxWidthPercent = 88,
            buttonSpacingDp = 28,
            disableAutoHide = true,
            tabSwipeEnabled = false
        )

        val serializedJson = serializer.serializePreferences(
            audioFormat = "M4A_AAC_128KBPS",
            sttModel = "indicconformer",
            themeMode = "DARK",
            colorTheme = "Default",
            timeFormat = "TWENTY_FOUR_HOUR",
            startOfWeek = "MONDAY",
            appLockMode = "NONE",
            appLockTimeout = "FIVE_MINUTES",
            insightDateRangeMode = "CURRENT_CALENDAR",
            autoTranscribe = true,
            trashRetentionDays = 7,
            speechToTextEnabled = false,
            indicVariantCode = "mr",
            navigationBar = customNavPrefs,
            journalFeedStyle = "CLASSIC"
        )

        assertTrue(serializedJson.contains("\"stt_model\""))
        assertTrue(serializedJson.contains("\"journal_feed_style\""))
        assertTrue(serializedJson.contains("\"indic_variant_code\""))
        assertFalse(serializedJson.contains("\"whisper_model\""))
        assertFalse(serializedJson.contains("\"transcription_language\""))

        val parsed = deserializer.parsePreferences(serializedJson)
        restorer.restorePreferences(parsed)

        coVerify(exactly = 1) { mockPrefsManager.setSttModel("indicconformer") }
        coVerify(exactly = 1) { mockPrefsManager.setJournalFeedStyle(JournalFeedStyle.CLASSIC) }
        coVerify(exactly = 1) { mockPrefsManager.setIndicVariantCode("mr") }
        coVerify(exactly = 1) { mockPrefsManager.setSpeechToTextEnabled(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarGlassEnabled(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarGlassOpacity(55) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarRoundGlass(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarGlassEdgeEnabled(false) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarBottomMarginDp(18) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarHeightPercent(115) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarMaxWidthPercent(88) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarButtonSpacingDp(28) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarDisableAutoHide(true) }
        coVerify(exactly = 1) { mockPrefsManager.setNavBarTabSwipeEnabled(false) }
    }

    @Test
    fun `restorePreferences preserves NONE sttModel and new AppThemeMode presets`() = runBlocking {
        val noneBackup = BackupPreferences(
            transcription = TranscriptionPreferences(sttModel = "NONE"),
            appearance = AppearancePreferences(themeMode = "nocturne_studio")
        )

        restorer.restorePreferences(noneBackup)

        coVerify(exactly = 1) { mockPrefsManager.setSttModel("NONE") }
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.NOCTURNE_STUDIO) }

        val alabasterBackup = BackupPreferences(
            appearance = AppearancePreferences(themeMode = "morning_alabaster")
        )
        restorer.restorePreferences(alabasterBackup)
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.MORNING_ALABASTER) }

        val midnightBackup = BackupPreferences(
            appearance = AppearancePreferences(themeMode = "midnight_ink")
        )
        restorer.restorePreferences(midnightBackup)
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.MIDNIGHT_INK) }

        val sageBackup = BackupPreferences(
            appearance = AppearancePreferences(themeMode = "sage_botanica")
        )
        restorer.restorePreferences(sageBackup)
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.SAGE_BOTANICA) }

        val oledBackup = BackupPreferences(
            appearance = AppearancePreferences(themeMode = "obsidian_oled")
        )
        restorer.restorePreferences(oledBackup)
        coVerify(exactly = 1) { mockPrefsManager.setAppThemeMode(AppThemeMode.OBSIDIAN_OLED) }
    }

    @Test
    fun `entry serializer and deserializer preserve isPinned and moodLevel without emoji`() {
        val serializer = BackupSerializer()
        val deserializer = BackupDeserializer()

        val entryUuid = UUID.randomUUID().toString()
        val entity = dev.voicejournal.data.local.db.entity.JournalEntryEntity(
            id = 1L,
            uuid = entryUuid,
            createdAt = 1000L,
            updatedAt = 2000L,
            title = "Pinned Reflection",
            audioPath = "",
            audioFormat = "M4A_AAC_128KBPS",
            duration = 0L,
            moodEmoji = null,
            moodLevel = 4,
            isPinned = true
        )
        val rel = dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages(
            entry = entity,
            tags = emptyList(),
            images = emptyList()
        )

        val json = serializer.serializeEntries(listOf(rel), emptyMap())
        val parsed = deserializer.parseEntries(json)

        org.junit.Assert.assertEquals(1, parsed.size)
        org.junit.Assert.assertEquals(true, parsed[0].extensions["is_pinned"])
        org.junit.Assert.assertEquals(4, parsed[0].mood?.level)
    }
}
