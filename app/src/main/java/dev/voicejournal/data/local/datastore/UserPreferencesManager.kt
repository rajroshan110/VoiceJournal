package dev.voicejournal.data.local.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.voicejournal.data.backup.auto.AutoBackupConfig
import dev.voicejournal.data.backup.auto.AutoBackupStatus
import dev.voicejournal.data.security.KeyStoreHelper
import dev.voicejournal.domain.model.AppLockMode
import dev.voicejournal.domain.model.AppLockTimeout
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.NavigationBarConfig
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.journal.components.SortOption
import dev.voicejournal.ui.designsystem.theme.AppThemeCatalog
import dev.voicejournal.ui.theme.AppThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import dev.voicejournal.data.security.KeystoreInvalidatedException
import android.util.Log

import javax.inject.Inject
import javax.inject.Singleton

enum class SecurityRecoveryReason {
    NONE,
    KEYSTORE_INVALIDATED,
    RESTORE_INCONSISTENT_SECURITY_STATE
}

data class AppLockConfig(
    val appLockMode: AppLockMode = AppLockMode.NONE,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.IMMEDIATELY,
    val customPin: String? = null,
    val pinFailedAttempts: Int = 0,
    val pinLockoutEndTime: Long = 0L
)

@Singleton
class UserPreferencesManager @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    companion object {
        const val CUSTOM_PIN_LENGTH = 6
        const val MAX_PIN_FAILED_ATTEMPTS = 5
        const val INITIAL_PIN_LOCKOUT_MS = 30_000L
        const val PIN_LOCKOUT_INCREMENT_MS = 15_000L
        const val MAX_PIN_LOCKOUT_MS = 3_600_000L // 1 hour

        fun computePinLockoutDurationMs(failedAttempts: Int): Long {
            if (failedAttempts < MAX_PIN_FAILED_ATTEMPTS) return 0L
            val extraAttempts = (failedAttempts - MAX_PIN_FAILED_ATTEMPTS).toLong()
            val maxExtra = (MAX_PIN_LOCKOUT_MS - INITIAL_PIN_LOCKOUT_MS) / PIN_LOCKOUT_INCREMENT_MS
            val clampedExtra = extraAttempts.coerceAtMost(maxExtra)
            return INITIAL_PIN_LOCKOUT_MS + clampedExtra * PIN_LOCKOUT_INCREMENT_MS
        }

        val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        val STT_MODEL = stringPreferencesKey("stt_model")
        val INDIC_VARIANT_CODE = stringPreferencesKey("indic_variant_code")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val SYSTEM_LIGHT_THEME = stringPreferencesKey("system_light_theme")
        val SYSTEM_DARK_THEME = stringPreferencesKey("system_dark_theme")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val FOLDER_IS_GRID_VIEW = booleanPreferencesKey("folder_is_grid_view")
        val TAG_IS_GRID_VIEW = booleanPreferencesKey("tag_is_grid_view")
        val INSIGHT_DATE_RANGE_MODE = stringPreferencesKey("insight_date_range_mode")
        val JOURNAL_FEED_STYLE = stringPreferencesKey("journal_feed_style")
        
        // New preference keys specified in redesign matrix
        val IS_MARKDOWN_ENABLED = booleanPreferencesKey("is_markdown_enabled")
        val TIME_FORMAT = stringPreferencesKey("time_format")
        val START_OF_WEEK = stringPreferencesKey("start_of_week")
        val APP_LOCK_MODE = stringPreferencesKey("app_lock_mode")
        val SECURITY_RECOVERY_REASON = stringPreferencesKey("security_recovery_reason")
        val APP_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        val CUSTOM_PIN_ENCRYPTED = stringPreferencesKey("custom_pin_encrypted")
        val IS_SCREEN_PRIVACY_ENABLED = booleanPreferencesKey("is_screen_privacy_enabled")
        val IS_INTERNET_ACCESS_ENABLED = booleanPreferencesKey("is_internet_access_enabled")
        val ENCRYPT_BACKUP_ENABLED = booleanPreferencesKey("encrypt_backup_enabled")
        val IS_SPEECH_TO_TEXT_ENABLED = booleanPreferencesKey("is_speech_to_text_enabled")
        val IS_FOLDER_ENABLED = booleanPreferencesKey("is_folder_enabled")
        val IS_NOTES_ORGANISATION_ENABLED = booleanPreferencesKey("is_notes_organisation_enabled")
        val IS_TOPICS_ENABLED = booleanPreferencesKey("is_topics_enabled")
        val IS_PEOPLE_ENABLED = booleanPreferencesKey("is_people_enabled")
        val IS_MOOD_ENABLED = booleanPreferencesKey("is_mood_enabled")
        
        // Lockout State
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_END_TIME = longPreferencesKey("pin_lockout_end_time")

        // Navigation Bar Preferences
        val NAV_BAR_GLASS_ENABLED = booleanPreferencesKey("nav_bar_glass_enabled")
        val NAV_BAR_GLASS_OPACITY = intPreferencesKey("nav_bar_glass_opacity")
        val NAV_BAR_ROUND_GLASS = booleanPreferencesKey("nav_bar_round_glass")
        val NAV_BAR_GLASS_EDGE = booleanPreferencesKey("nav_bar_glass_edge")
        val NAV_BAR_BOTTOM_MARGIN_DP = intPreferencesKey("nav_bar_bottom_margin_dp")
        val NAV_BAR_HEIGHT_PERCENT = intPreferencesKey("nav_bar_height_percent")
        val NAV_BAR_MAX_WIDTH_PERCENT = intPreferencesKey("nav_bar_max_width_percent")
        val NAV_BAR_BUTTON_SPACING_DP = intPreferencesKey("nav_bar_button_spacing_dp")
        val NAV_BAR_DISABLE_AUTO_HIDE = booleanPreferencesKey("nav_bar_disable_auto_hide")
        val NAV_BAR_TAB_SWIPE_ENABLED = booleanPreferencesKey("nav_bar_tab_swipe_enabled")

        // Automatic Local Backup (device-local only; not exported/restored in backups)
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val AUTO_BACKUP_FOLDER_LABEL = stringPreferencesKey("auto_backup_folder_label")

        // Daily Journal Reminder (device-local only; off by default)
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val REMINDER_DAYS_CSV = stringPreferencesKey("reminder_days_csv")
        val REMINDER_SMART_SKIP = booleanPreferencesKey("reminder_smart_skip")
        val AUTO_BACKUP_PASSPHRASE_ENCRYPTED = stringPreferencesKey("auto_backup_passphrase_encrypted")
        val AUTO_BACKUP_LAST_RUN_AT = longPreferencesKey("auto_backup_last_run_at")
        val AUTO_BACKUP_LAST_SUCCESS_AT = longPreferencesKey("auto_backup_last_success_at")
        val AUTO_BACKUP_LAST_STATUS = stringPreferencesKey("auto_backup_last_status")
        val AUTO_BACKUP_LAST_ERROR_MESSAGE = stringPreferencesKey("auto_backup_last_error_message")
        val AUTO_BACKUP_LAST_FILE_NAME = stringPreferencesKey("auto_backup_last_file_name")
        val AUTO_BACKUP_LAST_DELETED_COUNT = intPreferencesKey("auto_backup_last_deleted_count")
    }

    private val scope = CoroutineScope(Dispatchers.IO)

    val folderIsGridView: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[FOLDER_IS_GRID_VIEW] ?: true
    }

    val tagIsGridView: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[TAG_IS_GRID_VIEW] ?: true
    }

    val insightDateRangeMode: Flow<InsightDateRangeMode> = dataStore.data.map { prefs ->
        val modeStr = prefs[INSIGHT_DATE_RANGE_MODE] ?: InsightDateRangeMode.LAST_DAYS.name
        try {
            InsightDateRangeMode.valueOf(modeStr)
        } catch (e: Exception) {
            InsightDateRangeMode.LAST_DAYS
        }
    }

    val journalFeedStyle: Flow<JournalFeedStyle> = dataStore.data.map { prefs ->
        val styleStr = prefs[JOURNAL_FEED_STYLE] ?: JournalFeedStyle.EDITORIAL.name
        try {
            JournalFeedStyle.valueOf(styleStr)
        } catch (e: Exception) {
            JournalFeedStyle.EDITORIAL
        }
    }

    val audioFormat: Flow<AudioFormat> = dataStore.data.map { prefs ->
        val formatStr = prefs[AUDIO_FORMAT] ?: AudioFormat.M4A_AAC_128KBPS.name
        try {
            AudioFormat.valueOf(formatStr)
        } catch (e: Exception) {
            AudioFormat.M4A_AAC_128KBPS
        }
    }

    val sttModel: Flow<String> = dataStore.data.map { prefs ->
        prefs[STT_MODEL]?.takeIf { it.isNotBlank() } ?: "NONE"
    }

    val indicVariantCode: Flow<String> = dataStore.data.map { prefs ->
        prefs[INDIC_VARIANT_CODE]?.takeIf { it.isNotBlank() } ?: "hi"
    }

    val appThemeMode: StateFlow<AppThemeMode> = dataStore.data.map { prefs ->
        val modeStr = prefs[APP_THEME_MODE] ?: AppThemeMode.SYSTEM.name
        try {
            AppThemeMode.valueOf(modeStr)
        } catch (e: Exception) {
            AppThemeMode.SYSTEM
        }
    }.stateIn(scope, SharingStarted.Eagerly, AppThemeMode.SYSTEM)

    val systemLightTheme: StateFlow<AppThemeMode> = dataStore.data.map { prefs ->
        val modeStr = prefs[SYSTEM_LIGHT_THEME] ?: AppThemeMode.LIGHT_PREMIUM.name
        val parsed = try {
            AppThemeMode.valueOf(modeStr)
        } catch (e: Exception) {
            AppThemeMode.LIGHT_PREMIUM
        }
        AppThemeCatalog.normalizeLightMode(parsed)
    }.stateIn(scope, SharingStarted.Eagerly, AppThemeMode.LIGHT_PREMIUM)

    val systemDarkTheme: StateFlow<AppThemeMode> = dataStore.data.map { prefs ->
        val modeStr = prefs[SYSTEM_DARK_THEME] ?: AppThemeMode.DARK.name
        val parsed = try {
            AppThemeMode.valueOf(modeStr)
        } catch (e: Exception) {
            AppThemeMode.DARK
        }
        AppThemeCatalog.normalizeDarkMode(parsed)
    }.stateIn(scope, SharingStarted.Eagerly, AppThemeMode.DARK)

    val sortOption: Flow<SortOption> = dataStore.data.map { prefs ->
        val sortStr = prefs[SORT_OPTION] ?: SortOption.MODIFIED_DESC.name
        try {
            SortOption.valueOf(sortStr)
        } catch (e: Exception) {
            SortOption.MODIFIED_DESC
        }
    }

    val isMarkdownEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_MARKDOWN_ENABLED] ?: true
    }

    val timeFormat: Flow<TimeFormat> = dataStore.data.map { prefs ->
        val formatStr = prefs[TIME_FORMAT] ?: TimeFormat.SYSTEM_DEFAULT.name
        try {
            TimeFormat.valueOf(formatStr)
        } catch (e: Exception) {
            TimeFormat.SYSTEM_DEFAULT
        }
    }

    val startOfWeek: Flow<StartOfWeek> = dataStore.data.map { prefs ->
        val startStr = prefs[START_OF_WEEK] ?: StartOfWeek.SYSTEM_DEFAULT.name
        try {
            StartOfWeek.valueOf(startStr)
        } catch (e: Exception) {
            StartOfWeek.SYSTEM_DEFAULT
        }
    }

    val securityRecoveryReason: Flow<SecurityRecoveryReason> = dataStore.data.map { prefs ->
        try {
            SecurityRecoveryReason.valueOf(prefs[SECURITY_RECOVERY_REASON] ?: SecurityRecoveryReason.NONE.name)
        } catch (e: Exception) {
            SecurityRecoveryReason.NONE
        }
    }

    private fun parseAppLockMode(value: String?): AppLockMode {
        return try {
            AppLockMode.valueOf(value ?: AppLockMode.NONE.name)
        } catch (_: Exception) {
            AppLockMode.NONE
        }
    }

    private fun parseAppLockTimeout(value: String?): AppLockTimeout {
        return try {
            AppLockTimeout.valueOf(value ?: AppLockTimeout.IMMEDIATELY.name)
        } catch (_: Exception) {
            AppLockTimeout.IMMEDIATELY
        }
    }

    val appLockMode: Flow<AppLockMode> = dataStore.data.map { prefs ->
        parseAppLockMode(prefs[APP_LOCK_MODE])
    }

    val appLockTimeout: Flow<AppLockTimeout> = dataStore.data.map { prefs ->
        parseAppLockTimeout(prefs[APP_LOCK_TIMEOUT])
    }

    val customPin: Flow<String?> = dataStore.data.map { prefs ->
        val encrypted = prefs[CUSTOM_PIN_ENCRYPTED]
        if (!encrypted.isNullOrBlank()) {
            try {
                KeyStoreHelper.decrypt(encrypted)
            } catch (_: KeystoreInvalidatedException) {
                resetSecurityState(SecurityRecoveryReason.KEYSTORE_INVALIDATED)
                null
            }
        } else {
            null
        }
    }

    val appLockConfig: Flow<AppLockConfig> = dataStore.data.map { prefs ->
        val lockMode = parseAppLockMode(prefs[APP_LOCK_MODE])
        val lockTimeout = parseAppLockTimeout(prefs[APP_LOCK_TIMEOUT])
        val failedAttempts = prefs[PIN_FAILED_ATTEMPTS] ?: 0
        val lockoutEndTime = prefs[PIN_LOCKOUT_END_TIME] ?: 0L
        val encryptedPin = prefs[CUSTOM_PIN_ENCRYPTED]

        if (lockMode == AppLockMode.CUSTOM_PIN && encryptedPin.isNullOrBlank()) {
            resetSecurityState(SecurityRecoveryReason.RESTORE_INCONSISTENT_SECURITY_STATE)
            AppLockConfig(
                appLockMode = AppLockMode.NONE,
                appLockTimeout = lockTimeout,
                customPin = null,
                pinFailedAttempts = 0,
                pinLockoutEndTime = 0L
            )
        } else {
            val decryptedPin = if (!encryptedPin.isNullOrBlank()) {
                try {
                    KeyStoreHelper.decrypt(encryptedPin)
                } catch (_: KeystoreInvalidatedException) {
                    resetSecurityState(SecurityRecoveryReason.KEYSTORE_INVALIDATED)
                    return@map AppLockConfig(
                        appLockMode = AppLockMode.NONE,
                        appLockTimeout = lockTimeout,
                        customPin = null,
                        pinFailedAttempts = 0,
                        pinLockoutEndTime = 0L
                    )
                }
            } else {
                null
            }

            if (lockMode == AppLockMode.CUSTOM_PIN && decryptedPin.isNullOrBlank()) {
                resetSecurityState(SecurityRecoveryReason.RESTORE_INCONSISTENT_SECURITY_STATE)
                AppLockConfig(
                    appLockMode = AppLockMode.NONE,
                    appLockTimeout = lockTimeout,
                    customPin = null,
                    pinFailedAttempts = 0,
                    pinLockoutEndTime = 0L
                )
            } else {
                AppLockConfig(
                    appLockMode = lockMode,
                    appLockTimeout = lockTimeout,
                    customPin = decryptedPin,
                    pinFailedAttempts = failedAttempts,
                    pinLockoutEndTime = lockoutEndTime
                )
            }
        }
    }.distinctUntilChanged()

    val isScreenPrivacyEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_SCREEN_PRIVACY_ENABLED] ?: false
    }

    val isEncryptBackupEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[ENCRYPT_BACKUP_ENABLED] ?: false
    }

    val autoBackupConfig: Flow<AutoBackupConfig> = dataStore.data.map { prefs ->
        val status = try {
            AutoBackupStatus.valueOf(prefs[AUTO_BACKUP_LAST_STATUS] ?: AutoBackupStatus.IDLE.name)
        } catch (_: Exception) {
            AutoBackupStatus.IDLE
        }
        AutoBackupConfig(
            enabled = prefs[AUTO_BACKUP_ENABLED] ?: false,
            folderUriString = prefs[AUTO_BACKUP_TREE_URI]?.takeIf { it.isNotBlank() },
            folderDisplayName = prefs[AUTO_BACKUP_FOLDER_LABEL]?.takeIf { it.isNotBlank() },
            hasSavedPassphrase = !prefs[AUTO_BACKUP_PASSPHRASE_ENCRYPTED].isNullOrBlank(),
            lastRunAtMs = prefs[AUTO_BACKUP_LAST_RUN_AT] ?: 0L,
            lastSuccessAtMs = prefs[AUTO_BACKUP_LAST_SUCCESS_AT] ?: 0L,
            lastStatus = status,
            lastErrorMessage = prefs[AUTO_BACKUP_LAST_ERROR_MESSAGE]?.takeIf { it.isNotBlank() },
            lastFileName = prefs[AUTO_BACKUP_LAST_FILE_NAME]?.takeIf { it.isNotBlank() },
            lastDeletedCount = prefs[AUTO_BACKUP_LAST_DELETED_COUNT] ?: 0
        )
    }.distinctUntilChanged()

    val isSpeechToTextEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_SPEECH_TO_TEXT_ENABLED] ?: true
    }

    val isFolderEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_FOLDER_ENABLED] ?: false
    }

    val isFolderEnabledState: StateFlow<Boolean> = isFolderEnabled
        .stateIn(scope, SharingStarted.Eagerly, false)

    val isNotesOrganisationEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_NOTES_ORGANISATION_ENABLED] ?: false
    }

    val isNotesOrganisationEnabledState: StateFlow<Boolean> = isNotesOrganisationEnabled
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), false)

    val isTopicsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_TOPICS_ENABLED] ?: true
    }

    val isTopicsEnabledState: StateFlow<Boolean> = isTopicsEnabled
        .stateIn(scope, SharingStarted.Eagerly, true)

    val isPeopleEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_PEOPLE_ENABLED] ?: true
    }

    val isPeopleEnabledState: StateFlow<Boolean> = isPeopleEnabled
        .stateIn(scope, SharingStarted.Eagerly, true)

    val isMoodEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_MOOD_ENABLED] ?: true
    }

    val isMoodEnabledState: StateFlow<Boolean> = isMoodEnabled
        .stateIn(scope, SharingStarted.Eagerly, true)

    val pinFailedAttempts: Flow<Int> = dataStore.data.map { prefs ->
        prefs[PIN_FAILED_ATTEMPTS] ?: 0
    }

    val pinLockoutEndTime: Flow<Long> = dataStore.data.map { prefs ->
        prefs[PIN_LOCKOUT_END_TIME] ?: 0L
    }

    val navigationBarConfig: Flow<NavigationBarConfig> = dataStore.data.map { prefs ->
        NavigationBarConfig(
            isGlassEnabled = prefs[NAV_BAR_GLASS_ENABLED] ?: NavigationBarConfig.DEFAULT_GLASS_ENABLED,
            glassOpacityPercent = (prefs[NAV_BAR_GLASS_OPACITY] ?: NavigationBarConfig.DEFAULT_GLASS_OPACITY).coerceIn(0, 100),
            isRoundGlass = prefs[NAV_BAR_ROUND_GLASS] ?: NavigationBarConfig.DEFAULT_ROUND_GLASS,
            isGlassEdgeEnabled = prefs[NAV_BAR_GLASS_EDGE] ?: NavigationBarConfig.DEFAULT_GLASS_EDGE,
            bottomMarginDp = (prefs[NAV_BAR_BOTTOM_MARGIN_DP] ?: NavigationBarConfig.DEFAULT_BOTTOM_MARGIN_DP).coerceIn(0, 50),
            heightPercent = (prefs[NAV_BAR_HEIGHT_PERCENT] ?: NavigationBarConfig.DEFAULT_HEIGHT_PERCENT).coerceIn(70, 150),
            maxWidthPercent = (prefs[NAV_BAR_MAX_WIDTH_PERCENT] ?: NavigationBarConfig.DEFAULT_MAX_WIDTH_PERCENT).coerceIn(40, 100),
            buttonSpacingDp = (prefs[NAV_BAR_BUTTON_SPACING_DP] ?: NavigationBarConfig.DEFAULT_BUTTON_SPACING_DP).coerceIn(0, 80),
            disableAutoHide = prefs[NAV_BAR_DISABLE_AUTO_HIDE] ?: NavigationBarConfig.DEFAULT_DISABLE_AUTO_HIDE,
            enableTabSwipe = prefs[NAV_BAR_TAB_SWIPE_ENABLED] ?: NavigationBarConfig.DEFAULT_TAB_SWIPE_ENABLED
        )
    }.distinctUntilChanged()

    suspend fun setInsightDateRangeMode(mode: InsightDateRangeMode) {
        dataStore.edit { prefs ->
            prefs[INSIGHT_DATE_RANGE_MODE] = mode.name
        }
    }

    suspend fun setAudioFormat(format: AudioFormat) {
        dataStore.edit { prefs ->
            prefs[AUDIO_FORMAT] = format.name
        }
    }

    suspend fun setSttModel(model: String) {
        dataStore.edit { prefs ->
            prefs[STT_MODEL] = model
        }
    }

    suspend fun setIndicVariantCode(code: String) {
        val normalized = code.trim().lowercase().ifBlank { "hi" }
        dataStore.edit { prefs ->
            prefs[INDIC_VARIANT_CODE] = normalized
        }
    }

    suspend fun setAppThemeMode(mode: AppThemeMode) {
        dataStore.edit { prefs ->
            prefs[APP_THEME_MODE] = mode.name
        }
    }

    suspend fun setSystemLightTheme(mode: AppThemeMode) {
        dataStore.edit { prefs ->
            prefs[SYSTEM_LIGHT_THEME] = AppThemeCatalog.normalizeLightMode(mode).name
        }
    }

    suspend fun setSystemDarkTheme(mode: AppThemeMode) {
        dataStore.edit { prefs ->
            prefs[SYSTEM_DARK_THEME] = AppThemeCatalog.normalizeDarkMode(mode).name
        }
    }

    suspend fun setSortOption(option: SortOption) {
        dataStore.edit { prefs ->
            prefs[SORT_OPTION] = option.name
        }
    }

    suspend fun setFolderIsGridView(isGrid: Boolean) {
        dataStore.edit { prefs ->
            prefs[FOLDER_IS_GRID_VIEW] = isGrid
        }
    }

    suspend fun setTagIsGridView(isGrid: Boolean) {
        dataStore.edit { prefs ->
            prefs[TAG_IS_GRID_VIEW] = isGrid
        }
    }

    suspend fun setMarkdownEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_MARKDOWN_ENABLED] = enabled
        }
    }

    suspend fun setTimeFormat(format: TimeFormat) {
        dataStore.edit { prefs ->
            prefs[TIME_FORMAT] = format.name
        }
    }

    suspend fun setJournalFeedStyle(style: JournalFeedStyle) {
        dataStore.edit { prefs ->
            prefs[JOURNAL_FEED_STYLE] = style.name
        }
    }

    suspend fun cycleJournalFeedStyle(): JournalFeedStyle {
        var nextStyle = JournalFeedStyle.EDITORIAL
        dataStore.edit { prefs ->
            val currentName = prefs[JOURNAL_FEED_STYLE] ?: JournalFeedStyle.EDITORIAL.name
            val current = try {
                JournalFeedStyle.valueOf(currentName)
            } catch (_: IllegalArgumentException) {
                JournalFeedStyle.EDITORIAL
            }
            nextStyle = when (current) {
                JournalFeedStyle.EDITORIAL -> JournalFeedStyle.CLASSIC
                JournalFeedStyle.CLASSIC -> JournalFeedStyle.COMPACT
                JournalFeedStyle.COMPACT -> JournalFeedStyle.EDITORIAL
            }
            prefs[JOURNAL_FEED_STYLE] = nextStyle.name
        }
        return nextStyle
    }

    suspend fun setStartOfWeek(start: StartOfWeek) {
        dataStore.edit { prefs ->
            prefs[START_OF_WEEK] = start.name
        }
    }

    suspend fun setAppLockMode(mode: AppLockMode) {
        dataStore.edit { prefs ->
            prefs[APP_LOCK_MODE] = mode.name
        }
    }

    suspend fun clearSecurityRecoveryReason() {
        dataStore.edit { prefs ->
            prefs[SECURITY_RECOVERY_REASON] = SecurityRecoveryReason.NONE.name
        }
    }

    suspend fun resetSecurityState(reason: SecurityRecoveryReason) {
        dataStore.edit { prefs ->
            if (prefs[APP_LOCK_MODE] != AppLockMode.NONE.name || prefs.contains(CUSTOM_PIN_ENCRYPTED)) {
                prefs.remove(CUSTOM_PIN_ENCRYPTED)
                prefs[APP_LOCK_MODE] = AppLockMode.NONE.name
                prefs[PIN_FAILED_ATTEMPTS] = 0
                prefs[PIN_LOCKOUT_END_TIME] = 0L
                prefs[SECURITY_RECOVERY_REASON] = reason.name
                Log.i("Security", "Security state reset due to: $reason")
            }
        }
    }

    suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        dataStore.edit { prefs ->
            prefs[APP_LOCK_TIMEOUT] = timeout.name
        }
    }

    suspend fun setCustomPin(pin: String?) {
        dataStore.edit { prefs ->
            if (pin != null) {
                val encrypted = KeyStoreHelper.encrypt(pin)
                prefs[CUSTOM_PIN_ENCRYPTED] = encrypted
            } else {
                prefs.remove(CUSTOM_PIN_ENCRYPTED)
            }
        }
    }

    suspend fun registerFailedPinAttempt(lockoutDurationMs: Long = INITIAL_PIN_LOCKOUT_MS) {
        val now = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val attempts = (prefs[PIN_FAILED_ATTEMPTS] ?: 0) + 1
            prefs[PIN_FAILED_ATTEMPTS] = attempts
            if (attempts >= MAX_PIN_FAILED_ATTEMPTS) {
                val durationMs = if (lockoutDurationMs == INITIAL_PIN_LOCKOUT_MS) {
                    computePinLockoutDurationMs(attempts)
                } else {
                    lockoutDurationMs
                }
                prefs[PIN_LOCKOUT_END_TIME] = now + durationMs
            }
        }
    }

    suspend fun clearFailedPinAttempts() {
        dataStore.edit { prefs ->
            prefs[PIN_FAILED_ATTEMPTS] = 0
            prefs[PIN_LOCKOUT_END_TIME] = 0L
        }
    }

    suspend fun setScreenPrivacyEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_SCREEN_PRIVACY_ENABLED] = enabled
        }
    }

    suspend fun setEncryptBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[ENCRYPT_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun setAutoBackupFolder(uriString: String?, displayName: String?) {
        dataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) {
                prefs.remove(AUTO_BACKUP_TREE_URI)
                prefs.remove(AUTO_BACKUP_FOLDER_LABEL)
            } else {
                prefs[AUTO_BACKUP_TREE_URI] = uriString
                if (!displayName.isNullOrBlank()) {
                    prefs[AUTO_BACKUP_FOLDER_LABEL] = displayName
                } else {
                    prefs.remove(AUTO_BACKUP_FOLDER_LABEL)
                }
            }
        }
    }

    suspend fun setAutoBackupPassphraseEncrypted(encrypted: String?) {
        dataStore.edit { prefs ->
            if (encrypted.isNullOrBlank()) {
                prefs.remove(AUTO_BACKUP_PASSPHRASE_ENCRYPTED)
            } else {
                prefs[AUTO_BACKUP_PASSPHRASE_ENCRYPTED] = encrypted
            }
        }
    }

    suspend fun getAutoBackupPassphraseEncrypted(): String? {
        return dataStore.data.first()[AUTO_BACKUP_PASSPHRASE_ENCRYPTED]?.takeIf { it.isNotBlank() }
    }

    suspend fun recordAutoBackupResult(
        status: AutoBackupStatus,
        timestampMs: Long,
        errorMessage: String? = null,
        fileName: String? = null,
        deletedCount: Int = 0
    ) {
        dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_LAST_RUN_AT] = timestampMs
            prefs[AUTO_BACKUP_LAST_STATUS] = status.name
            if (status == AutoBackupStatus.SUCCESS) {
                prefs[AUTO_BACKUP_LAST_SUCCESS_AT] = timestampMs
                prefs.remove(AUTO_BACKUP_LAST_ERROR_MESSAGE)
                prefs[AUTO_BACKUP_LAST_DELETED_COUNT] = deletedCount
                if (!fileName.isNullOrBlank()) {
                    prefs[AUTO_BACKUP_LAST_FILE_NAME] = fileName
                }
            } else {
                if (!errorMessage.isNullOrBlank()) {
                    prefs[AUTO_BACKUP_LAST_ERROR_MESSAGE] = errorMessage
                } else {
                    prefs.remove(AUTO_BACKUP_LAST_ERROR_MESSAGE)
                }
            }
        }
    }

    suspend fun clearAutoBackupErrorIfMatches(statuses: Set<AutoBackupStatus>) {
        dataStore.edit { prefs ->
            val current = prefs[AUTO_BACKUP_LAST_STATUS]?.let {
                runCatching { AutoBackupStatus.valueOf(it) }.getOrNull()
            } ?: return@edit
            if (current in statuses) {
                val lastSuccess = prefs[AUTO_BACKUP_LAST_SUCCESS_AT] ?: 0L
                prefs[AUTO_BACKUP_LAST_STATUS] = if (lastSuccess > 0L) {
                    AutoBackupStatus.SUCCESS.name
                } else {
                    AutoBackupStatus.IDLE.name
                }
                prefs.remove(AUTO_BACKUP_LAST_ERROR_MESSAGE)
            }
        }
    }

    suspend fun resetAutoBackupState() {
        dataStore.edit { prefs ->
            prefs[AUTO_BACKUP_ENABLED] = false
            prefs.remove(AUTO_BACKUP_TREE_URI)
            prefs.remove(AUTO_BACKUP_FOLDER_LABEL)
            prefs.remove(AUTO_BACKUP_PASSPHRASE_ENCRYPTED)
            prefs.remove(AUTO_BACKUP_LAST_RUN_AT)
            prefs.remove(AUTO_BACKUP_LAST_SUCCESS_AT)
            prefs.remove(AUTO_BACKUP_LAST_STATUS)
            prefs.remove(AUTO_BACKUP_LAST_ERROR_MESSAGE)
            prefs.remove(AUTO_BACKUP_LAST_FILE_NAME)
            prefs.remove(AUTO_BACKUP_LAST_DELETED_COUNT)
        }
    }

    suspend fun setSpeechToTextEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_SPEECH_TO_TEXT_ENABLED] = enabled
        }
    }

    suspend fun setFolderEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_FOLDER_ENABLED] = enabled
        }
    }

    suspend fun setNotesOrganisationEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_NOTES_ORGANISATION_ENABLED] = enabled
        }
    }

    suspend fun setTopicsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_TOPICS_ENABLED] = enabled
        }
    }

    suspend fun setPeopleEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_PEOPLE_ENABLED] = enabled
        }
    }

    suspend fun setMoodEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_MOOD_ENABLED] = enabled
        }
    }

    suspend fun setNavBarGlassEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_GLASS_ENABLED] = enabled
        }
    }

    suspend fun setNavBarGlassOpacity(percent: Int) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_GLASS_OPACITY] = percent.coerceIn(0, 100)
        }
    }

    suspend fun setNavBarRoundGlass(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_ROUND_GLASS] = enabled
        }
    }

    suspend fun setNavBarGlassEdgeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_GLASS_EDGE] = enabled
        }
    }

    suspend fun setNavBarBottomMarginDp(marginDp: Int) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_BOTTOM_MARGIN_DP] = marginDp.coerceIn(0, 50)
        }
    }

    suspend fun setNavBarHeightPercent(percent: Int) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_HEIGHT_PERCENT] = percent.coerceIn(70, 150)
        }
    }

    suspend fun setNavBarMaxWidthPercent(percent: Int) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_MAX_WIDTH_PERCENT] = percent.coerceIn(40, 100)
        }
    }

    suspend fun setNavBarButtonSpacingDp(spacingDp: Int) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_BUTTON_SPACING_DP] = spacingDp.coerceIn(0, 80)
        }
    }

    suspend fun setNavBarDisableAutoHide(disabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_DISABLE_AUTO_HIDE] = disabled
        }
    }

    suspend fun setNavBarTabSwipeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_TAB_SWIPE_ENABLED] = enabled
        }
    }

    suspend fun resetNavBarSize() {
        dataStore.edit { prefs ->
            prefs[NAV_BAR_HEIGHT_PERCENT] = NavigationBarConfig.DEFAULT_HEIGHT_PERCENT
            prefs[NAV_BAR_MAX_WIDTH_PERCENT] = NavigationBarConfig.DEFAULT_MAX_WIDTH_PERCENT
            prefs[NAV_BAR_BUTTON_SPACING_DP] = NavigationBarConfig.DEFAULT_BUTTON_SPACING_DP
        }
    }

    val isInternetAccessEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[IS_INTERNET_ACCESS_ENABLED] ?: true
    }

    suspend fun setInternetAccessEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_INTERNET_ACCESS_ENABLED] = enabled
        }
    }

    val reminderConfig: Flow<dev.voicejournal.reminder.ReminderConfig> = dataStore.data.map { prefs ->
        dev.voicejournal.reminder.ReminderConfig(
            enabled = prefs[REMINDER_ENABLED] ?: false,
            hour = (prefs[REMINDER_HOUR] ?: dev.voicejournal.reminder.ReminderConfig.DEFAULT_HOUR).coerceIn(0, 23),
            minute = (prefs[REMINDER_MINUTE] ?: dev.voicejournal.reminder.ReminderConfig.DEFAULT_MINUTE).coerceIn(0, 59),
            daysOfWeek = dev.voicejournal.reminder.ReminderConfig.parseDaysCsv(prefs[REMINDER_DAYS_CSV]),
            smartSkipIfJournaledToday = prefs[REMINDER_SMART_SKIP] ?: true
        )
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        dataStore.edit { prefs ->
            prefs[REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setReminderDays(days: Set<Int>) {
        dataStore.edit { prefs ->
            prefs[REMINDER_DAYS_CSV] = dev.voicejournal.reminder.ReminderConfig.formatDaysCsv(days)
        }
    }

    suspend fun setReminderSmartSkip(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[REMINDER_SMART_SKIP] = enabled
        }
    }

    suspend fun getRawPreferencesSnapshot(): Preferences {

        return dataStore.data.first()
    }

    suspend fun restoreRawPreferences(snapshot: Preferences) {
        dataStore.edit { prefs ->
            prefs.clear()
            snapshot.asMap().forEach { (key, value) -> prefs[key as androidx.datastore.preferences.core.Preferences.Key<Any>] = value }
        }
    }
}
