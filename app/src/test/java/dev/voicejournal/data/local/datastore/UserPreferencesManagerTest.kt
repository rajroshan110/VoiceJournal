package dev.voicejournal.data.local.datastore

import android.util.Base64
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import dev.voicejournal.data.security.KeyStoreHelper
import dev.voicejournal.data.security.KeystoreInvalidatedException
import dev.voicejournal.domain.model.AppLockMode
import dev.voicejournal.domain.model.AppLockTimeout
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.notedetail.components.isAllowedExternalUrl
import dev.voicejournal.ui.theme.AppThemeMode
import dev.voicejournal.ui.util.AppLockStateManager
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UserPreferencesManagerTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>(), any()) } returns 0
        AppLockStateManager.clearTransientPicker()
    }

    @After
    fun teardown() {
        AppLockStateManager.clearTransientPicker()
        unmockkObject(KeyStoreHelper)
        unmockkStatic(Base64::class)
        unmockkStatic(Log::class)
    }

    private fun createPrefsManager(): UserPreferencesManager {
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tmpFolder.newFolder(), "user_prefs_test.preferences_pb") }
        )
        return UserPreferencesManager(dataStore)
    }

    @Test
    fun defaultEnumNames_matchRequirements() {
        assertEquals("WAV_16KHZ", AudioFormat.WAV_16KHZ.name)
        assertEquals("M4A_AAC_128KBPS", AudioFormat.M4A_AAC_128KBPS.name)
        assertEquals("DARK", AppThemeMode.DARK.name)
        assertEquals("LIGHT_PREMIUM", AppThemeMode.LIGHT_PREMIUM.name)
        assertEquals("NOCTURNE_STUDIO", AppThemeMode.NOCTURNE_STUDIO.name)
        assertEquals("MORNING_ALABASTER", AppThemeMode.MORNING_ALABASTER.name)
        assertEquals("SAGE_BOTANICA", AppThemeMode.SAGE_BOTANICA.name)
        assertEquals("COASTAL_MIST", AppThemeMode.COASTAL_MIST.name)
        assertEquals("BLUSH_VELLUM", AppThemeMode.BLUSH_VELLUM.name)
        assertEquals("AMBER_LINEN", AppThemeMode.AMBER_LINEN.name)
        assertEquals("MIDNIGHT_INK", AppThemeMode.MIDNIGHT_INK.name)
        assertEquals("AMETHYST_DUSK", AppThemeMode.AMETHYST_DUSK.name)
        assertEquals("ESPRESSO_STUDY", AppThemeMode.ESPRESSO_STUDY.name)
        assertEquals("OBSIDIAN_OLED", AppThemeMode.OBSIDIAN_OLED.name)
        assertEquals("LAST_DAYS", InsightDateRangeMode.LAST_DAYS.name)
        assertEquals("CURRENT_CALENDAR", InsightDateRangeMode.CURRENT_CALENDAR.name)
        assertEquals("EDITORIAL", JournalFeedStyle.EDITORIAL.name)
        assertEquals("CLASSIC", JournalFeedStyle.CLASSIC.name)
        assertEquals("NONE", AppLockMode.NONE.name)
        assertEquals("BIOMETRIC", AppLockMode.BIOMETRIC.name)
        assertEquals("CUSTOM_PIN", AppLockMode.CUSTOM_PIN.name)
        assertEquals("SYSTEM_DEFAULT", TimeFormat.SYSTEM_DEFAULT.name)
        assertEquals("TWELVE_HOUR", TimeFormat.TWELVE_HOUR.name)
        assertEquals("TWENTY_FOUR_HOUR", TimeFormat.TWENTY_FOUR_HOUR.name)
        assertEquals("SYSTEM_DEFAULT", StartOfWeek.SYSTEM_DEFAULT.name)
        assertEquals("MONDAY", StartOfWeek.MONDAY.name)
        assertEquals("SUNDAY", StartOfWeek.SUNDAY.name)
    }

    @Test
    fun appLockConfig_emitsCombinedValuesAtomically() = runBlocking {
        mockkObject(KeyStoreHelper)
        every { KeyStoreHelper.encrypt("4321") } returns "enc_4321"
        every { KeyStoreHelper.decrypt("enc_4321") } returns "4321"

        val manager = createPrefsManager()
        manager.setCustomPin("4321")
        manager.setAppLockMode(AppLockMode.CUSTOM_PIN)
        manager.setAppLockTimeout(AppLockTimeout.AFTER_1_MIN)

        val config = manager.appLockConfig.first()
        assertEquals(AppLockMode.CUSTOM_PIN, config.appLockMode)
        assertEquals(AppLockTimeout.AFTER_1_MIN, config.appLockTimeout)
        assertEquals("4321", config.customPin)
        assertEquals(0, config.pinFailedAttempts)
        assertEquals(0L, config.pinLockoutEndTime)
    }

    @Test
    fun appLockConfig_resetsInconsistentCustomPinStateWhenEncryptedPinMissing() = runBlocking {
        val manager = createPrefsManager()
        manager.setAppLockMode(AppLockMode.CUSTOM_PIN)

        val config = manager.appLockConfig.first()
        assertEquals(AppLockMode.NONE, config.appLockMode)
        assertNull(config.customPin)
        assertEquals(
            SecurityRecoveryReason.RESTORE_INCONSISTENT_SECURITY_STATE,
            manager.securityRecoveryReason.first()
        )
    }

    @Test
    fun appLockConfig_and_customPin_recoverWhenKeystoreInvalidated() = runBlocking {
        mockkObject(KeyStoreHelper)
        every { KeyStoreHelper.encrypt("1234") } returns "enc_corrupted"
        every { KeyStoreHelper.decrypt("enc_corrupted") } throws KeystoreInvalidatedException("corrupted")

        val manager = createPrefsManager()
        manager.setCustomPin("1234")
        manager.setAppLockMode(AppLockMode.CUSTOM_PIN)

        val config = manager.appLockConfig.first()
        assertEquals(AppLockMode.NONE, config.appLockMode)
        assertNull(config.customPin)
        assertEquals(
            SecurityRecoveryReason.KEYSTORE_INVALIDATED,
            manager.securityRecoveryReason.first()
        )

        // Also verify legacy customPin flow resets on KeystoreInvalidatedException
        val manager2 = createPrefsManager()
        manager2.setCustomPin("1234")
        manager2.setAppLockMode(AppLockMode.CUSTOM_PIN)
        assertNull(manager2.customPin.first())
        assertEquals(
            SecurityRecoveryReason.KEYSTORE_INVALIDATED,
            manager2.securityRecoveryReason.first()
        )
    }

    @Test
    fun appLockConfig_resetsWhenEncryptedPinIsBlankInCustomPinMode() = runBlocking {
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tmpFolder.newFolder(), "blank_pin_test.preferences_pb") }
        )
        dataStore.edit { prefs ->
            prefs[UserPreferencesManager.APP_LOCK_MODE] = AppLockMode.CUSTOM_PIN.name
            prefs[UserPreferencesManager.CUSTOM_PIN_ENCRYPTED] = "   "
        }
        val manager = UserPreferencesManager(dataStore)

        val config = manager.appLockConfig.first()
        assertEquals(AppLockMode.NONE, config.appLockMode)
        assertNull(config.customPin)
        assertEquals(
            SecurityRecoveryReason.RESTORE_INCONSISTENT_SECURITY_STATE,
            manager.securityRecoveryReason.first()
        )
    }

    @Test
    fun registerFailedPinAttempt_escalatesLockoutBy15sAfterFiveFailuresAndCapsAt1Hour() = runBlocking {
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tmpFolder.newFolder(), "lockout_escalation_test.preferences_pb") }
        )
        val manager = UserPreferencesManager(dataStore)

        // First 4 failures should not trigger lockout.
        repeat(4) {
            manager.registerFailedPinAttempt()
        }
        assertEquals(4, manager.pinFailedAttempts.first())
        assertEquals(0L, manager.pinLockoutEndTime.first())

        // 5th failure triggers 30s lockout.
        val before5 = System.currentTimeMillis()
        manager.registerFailedPinAttempt()
        val end5 = manager.pinLockoutEndTime.first()
        assertEquals(5, manager.pinFailedAttempts.first())
        assertTrue(end5 - before5 in 29_000L..32_000L)

        // 6th failure locks immediately again for 45s (30s + 15s).
        val before6 = System.currentTimeMillis()
        manager.registerFailedPinAttempt()
        val end6 = manager.pinLockoutEndTime.first()
        assertEquals(6, manager.pinFailedAttempts.first())
        assertTrue(end6 - before6 in 44_000L..47_000L)

        // Formula verification including 1-hour cap.
        assertEquals(0L, UserPreferencesManager.computePinLockoutDurationMs(4))
        assertEquals(30_000L, UserPreferencesManager.computePinLockoutDurationMs(5))
        assertEquals(45_000L, UserPreferencesManager.computePinLockoutDurationMs(6))
        assertEquals(60_000L, UserPreferencesManager.computePinLockoutDurationMs(7))
        assertEquals(3_600_000L, UserPreferencesManager.computePinLockoutDurationMs(243))
        assertEquals(3_600_000L, UserPreferencesManager.computePinLockoutDurationMs(10_000))
    }

    @Test
    fun customPin_sixDigitConstantMatchesRequirement() {
        assertEquals(6, UserPreferencesManager.CUSTOM_PIN_LENGTH)
    }

    @Test
    fun keyStoreHelper_decrypt_throwsKeystoreInvalidatedOnCorruptedCiphertext() {
        mockkStatic(Base64::class)
        mockkObject(KeyStoreHelper)
        every { KeyStoreHelper.deleteKey() } returns Unit

        // Blank payload returns null without throwing
        assertNull(KeyStoreHelper.decrypt("   "))

        // Invalid Base64 throws KeystoreInvalidatedException and deletes key
        every { Base64.decode("not_base64!", Base64.DEFAULT) } throws IllegalArgumentException("bad base64")
        try {
            KeyStoreHelper.decrypt("not_base64!")
            fail("Expected KeystoreInvalidatedException on invalid Base64")
        } catch (_: KeystoreInvalidatedException) {
            // expected
        }
        verify(atLeast = 1) { KeyStoreHelper.deleteKey() }

        // Payload <= IV_LENGTH (12 bytes) throws KeystoreInvalidatedException and deletes key
        every { Base64.decode("short_payload", Base64.DEFAULT) } returns ByteArray(12)
        try {
            KeyStoreHelper.decrypt("short_payload")
            fail("Expected KeystoreInvalidatedException on short payload")
        } catch (_: KeystoreInvalidatedException) {
            // expected
        }
        verify(atLeast = 2) { KeyStoreHelper.deleteKey() }
    }

    @Test
    fun appLockStateManager_transientPickerExpiresAndClears() {
        AppLockStateManager.notifySystemPickerLaunched(nowMs = 1_000L)
        assertTrue(AppLockStateManager.consumeTransientPicker(nowMs = 61_000L))
        // Consumed once -> second consume returns false
        assertFalse(AppLockStateManager.consumeTransientPicker(nowMs = 61_500L))

        // Expired after 5 minutes
        AppLockStateManager.notifySystemPickerLaunched(nowMs = 1_000L)
        assertFalse(
            AppLockStateManager.consumeTransientPicker(
                nowMs = 1_000L + AppLockStateManager.TRANSIENT_PICKER_TIMEOUT_MS
            )
        )

        // Explicit clear cancels pending bypass
        AppLockStateManager.notifySystemPickerLaunched(nowMs = 2_000L)
        AppLockStateManager.clearTransientPicker()
        assertFalse(AppLockStateManager.consumeTransientPicker(nowMs = 3_000L))
    }

    @Test
    fun linkActionPopup_isAllowedExternalUrl_validatesHttpAndHttpsOnly() {
        assertTrue(isAllowedExternalUrl("https://example.com"))
        assertTrue(isAllowedExternalUrl("http://example.com/path?query=1#hash"))
        assertTrue(isAllowedExternalUrl("HTTPS://EXAMPLE.COM/CaseInsensitive"))
        assertTrue(isAllowedExternalUrl("  https://voicejournal.dev/docs  "))

        assertFalse(isAllowedExternalUrl("content://media/external/images/1"))
        assertFalse(isAllowedExternalUrl("file:///data/data/dev.voicejournal/secret"))
        assertFalse(isAllowedExternalUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(isAllowedExternalUrl("javascript:alert(1)"))
        assertFalse(isAllowedExternalUrl("tel:+1234567890"))
        assertFalse(isAllowedExternalUrl("http://"))
        assertFalse(isAllowedExternalUrl("https:///missing-host"))
        assertFalse(isAllowedExternalUrl("example.com"))
        assertFalse(isAllowedExternalUrl(""))
        assertFalse(isAllowedExternalUrl("   "))
        assertFalse(isAllowedExternalUrl("https://example.com\n"))
    }

    @Test
    fun linkActionPopup_normalizeExternalUrl_prependsHttpsOnlyForSchemelessHosts() {
        assertEquals("https://example.com", dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("example.com"))
        assertEquals("https://example.com:8080/api", dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("example.com:8080/api"))
        assertEquals("http://localhost:8080", dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("http://localhost:8080"))
        assertEquals("https://localhost:3000", dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("localhost:3000"))
        org.junit.Assert.assertNull(dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("javascript:alert(1)"))
        org.junit.Assert.assertNull(dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("mailto:user@example.com"))
        org.junit.Assert.assertNull(dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("tel:1234567890"))
        org.junit.Assert.assertNull(dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("ftp://files.example.com"))
        org.junit.Assert.assertNull(dev.voicejournal.ui.notedetail.components.normalizeExternalUrl("not a url"))
    }

    @Test
    fun sttModel_defaultsToNoneAndRoundtripsValidSpecs() = runBlocking {
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { File(tmpFolder.newFolder(), "stt_model_prefs_test.preferences_pb") }
        )
        val manager = UserPreferencesManager(dataStore)

        // Default when unset
        assertEquals("NONE", manager.sttModel.first())
        assertEquals("stt_model", UserPreferencesManager.STT_MODEL.name)

        // Valid SttModelSpec IDs roundtrip accurately
        listOf(
            "parakeet-ultra-v3",
            "indicconformer",
            "hinglish-swift",
            "sensevoice-small-int8"
        ).forEach { modelId ->
            manager.setSttModel(modelId)
            assertEquals(modelId, manager.sttModel.first())
        }
    }

    @Test
    fun indicVariantCode_defaultsToHindiAndPersistsSelection() = runBlocking {
        val manager = createPrefsManager()

        assertEquals("hi", manager.indicVariantCode.first())

        manager.setIndicVariantCode("ta")
        assertEquals("ta", manager.indicVariantCode.first())

        manager.setIndicVariantCode("mr")
        assertEquals("mr", manager.indicVariantCode.first())
    }

    @Test
    fun clearAutoBackupErrorIfMatches_restoresSuccessOrIdleWithoutTouchingOtherErrors() = runBlocking {
        val manager = createPrefsManager()

        // No prior success -> clears ERROR_PASSWORD_REQUIRED to IDLE
        manager.recordAutoBackupResult(
            status = dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
            timestampMs = 1000L,
            errorMessage = "Encryption is enabled."
        )
        manager.clearAutoBackupErrorIfMatches(
            setOf(dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_PASSWORD_REQUIRED)
        )
        val afterClearNoSuccess = manager.autoBackupConfig.first()
        assertEquals(dev.voicejournal.data.backup.auto.AutoBackupStatus.IDLE, afterClearNoSuccess.lastStatus)
        assertNull(afterClearNoSuccess.lastErrorMessage)

        // Prior success -> clears ERROR_PASSWORD_REQUIRED back to SUCCESS
        manager.recordAutoBackupResult(
            status = dev.voicejournal.data.backup.auto.AutoBackupStatus.SUCCESS,
            timestampMs = 2000L,
            fileName = "VoiceJournal_AutoBackup_20261224_120000.vjbackup.zip"
        )
        manager.recordAutoBackupResult(
            status = dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
            timestampMs = 3000L,
            errorMessage = "Encryption is enabled."
        )
        manager.clearAutoBackupErrorIfMatches(
            setOf(dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_PASSWORD_REQUIRED)
        )
        val afterClearWithSuccess = manager.autoBackupConfig.first()
        assertEquals(dev.voicejournal.data.backup.auto.AutoBackupStatus.SUCCESS, afterClearWithSuccess.lastStatus)
        assertNull(afterClearWithSuccess.lastErrorMessage)

        // Unmatched error stays untouched
        manager.recordAutoBackupResult(
            status = dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_STORAGE,
            timestampMs = 4000L,
            errorMessage = "No space left."
        )
        manager.clearAutoBackupErrorIfMatches(
            setOf(dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_PASSWORD_REQUIRED)
        )
        val unmatched = manager.autoBackupConfig.first()
        assertEquals(dev.voicejournal.data.backup.auto.AutoBackupStatus.ERROR_STORAGE, unmatched.lastStatus)
        assertEquals("No space left.", unmatched.lastErrorMessage)
    }

    @Test
    fun resetAutoBackupState_clearsFolderStatusAndMetadata() = runBlocking {
        val manager = createPrefsManager()
        manager.setAutoBackupEnabled(true)
        manager.setAutoBackupFolder("content://test/tree", "Automatic Backup")
        manager.setAutoBackupPassphraseEncrypted("cipher")
        manager.recordAutoBackupResult(
            status = dev.voicejournal.data.backup.auto.AutoBackupStatus.SUCCESS,
            timestampMs = 5000L,
            fileName = "VoiceJournal_AutoBackup_20261224_120000.vjbackup.enc",
            deletedCount = 2
        )

        manager.resetAutoBackupState()
        val reset = manager.autoBackupConfig.first()
        assertFalse(reset.enabled)
        assertNull(reset.folderUriString)
        assertNull(reset.folderDisplayName)
        assertFalse(reset.hasSavedPassphrase)
        assertEquals(0L, reset.lastSuccessAtMs)
        assertEquals(dev.voicejournal.data.backup.auto.AutoBackupStatus.IDLE, reset.lastStatus)
        assertNull(reset.lastErrorMessage)
        assertNull(reset.lastFileName)
        assertEquals(0, reset.lastDeletedCount)
    }
}
