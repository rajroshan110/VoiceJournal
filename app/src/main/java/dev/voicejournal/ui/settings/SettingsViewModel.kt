package dev.voicejournal.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.backup.ExportManager
import dev.voicejournal.data.backup.ImportManager
import dev.voicejournal.data.backup.auto.AutoBackupConfig
import dev.voicejournal.data.backup.auto.AutoBackupFolderStorage
import dev.voicejournal.data.backup.auto.AutoBackupNotifier
import dev.voicejournal.data.backup.auto.AutoBackupScheduler
import dev.voicejournal.data.backup.auto.AutoBackupSecretStore
import dev.voicejournal.data.backup.auto.AutoBackupStatus
import dev.voicejournal.reminder.ReminderConfig
import dev.voicejournal.reminder.ReminderNotifier
import dev.voicejournal.reminder.ReminderScheduler
import dev.voicejournal.data.backup.crypto.BackupCrypto
import dev.voicejournal.data.backup.v1.dto.BackupErrorType
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.ui.components.mapBackupExportErrorToDialog
import dev.voicejournal.ui.components.mapBackupImportErrorToDialog
import dev.voicejournal.domain.model.AppLockMode
import dev.voicejournal.domain.model.AppLockTimeout
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.ModelDownloadState
import dev.voicejournal.domain.model.NavigationBarConfig
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.repository.JournalRepository
import dev.voicejournal.transcription.SpeechModelManager
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.settings.model.SearchResultItem
import dev.voicejournal.ui.settings.model.SettingRegistry
import dev.voicejournal.ui.settings.model.SettingsSubScreen
import dev.voicejournal.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class BackupResultDialog(
    val title: String,
    val message: String
)

data class SettingsUiState(
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<SearchResultItem> = emptyList(),
    val activeSubScreen: SettingsSubScreen = SettingsSubScreen.GENERAL,
    val isViewingAppLockDetail: Boolean = false,
    val isViewingNavigationBarDetail: Boolean = false,
    val isViewingThemeGallery: Boolean = false,
    val navigationBarConfig: NavigationBarConfig = NavigationBarConfig(),
    val audioFormat: AudioFormat = AudioFormat.M4A_AAC_128KBPS,
    val appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val systemLightTheme: AppThemeMode = AppThemeMode.LIGHT_PREMIUM,
    val systemDarkTheme: AppThemeMode = AppThemeMode.DARK,
    val journalFeedStyle: dev.voicejournal.domain.model.JournalFeedStyle = dev.voicejournal.domain.model.JournalFeedStyle.EDITORIAL,
    val insightDateRangeMode: InsightDateRangeMode = InsightDateRangeMode.LAST_DAYS,
    val selectedModelSpec: SttModelSpec = SttModelSpec.PARAKEET_ULTRA,
    val downloadedModels: Set<SttModelSpec> = emptySet(),
    val downloadingModelSpec: SttModelSpec? = null,
    val selectedIndicVariant: IndicConformerVariant = IndicConformerVariant.HI,
    val downloadedIndicVariants: Set<IndicConformerVariant> = emptySet(),
    val downloadingIndicVariant: IndicConformerVariant? = null,
    val downloadErrorModelSpec: SttModelSpec? = null,
    val downloadErrorMessage: String? = null,
    val isMarkdownEnabled: Boolean = true,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    val startOfWeek: StartOfWeek = StartOfWeek.SYSTEM_DEFAULT,
    val appLockMode: AppLockMode = AppLockMode.NONE,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.IMMEDIATELY,
    val hasCustomPin: Boolean = false,
    val isScreenPrivacyEnabled: Boolean = false,
    val isInternetAccessEnabled: Boolean = true,
    val pendingInternetDownloadSpec: SttModelSpec? = null,
    val pendingInternetDownloadIndicVariant: IndicConformerVariant? = null,
    val isEncryptBackupEnabled: Boolean = false,
    val autoBackupConfig: AutoBackupConfig = AutoBackupConfig(),
    val reminderConfig: ReminderConfig = ReminderConfig(),
    val isAutoBackupRunning: Boolean = false,
    val isAutoBackupFolderAccessible: Boolean = false,
    val showAutoBackupPasswordDialog: Boolean = false,
    val pendingEnableAutoBackupAfterPassword: Boolean = false,
    val pendingEnableAutoBackupAfterFolder: Boolean = false,
    val autoBackupFolderPickerRequestId: Long = 0L,
    val isSpeechToTextEnabled: Boolean = true,
    val isFolderEnabled: Boolean = false,
    val isNotesOrganisationEnabled: Boolean = false,
    val isTopicsEnabled: Boolean = true,
    val isPeopleEnabled: Boolean = true,
    val isMoodEnabled: Boolean = true,
    val isModelDownloaded: Boolean = false,
    val downloadProgress: Float? = null,
    val sttModelDownloadState: ModelDownloadState = ModelDownloadState.Idle,
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val isCheckingBackupFile: Boolean = false,
    val pendingPlainImportUri: Uri? = null,
    val pendingEncryptedImportUri: Uri? = null,
    val importPasswordError: String? = null,
    val isWipingData: Boolean = false,
    val backupProgressText: String? = null,
    val backupResultDialog: BackupResultDialog? = null,
    val showDeleteConfirmationDialog: Boolean = false,
    val showPinSetupDialog: Boolean = false,
    val highlightedSettingKey: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferencesManager: UserPreferencesManager,
    private val journalRepository: JournalRepository,
    private val exportManager: ExportManager,
    private val importManager: ImportManager,
    private val speechModelManager: SpeechModelManager,
    private val autoBackupSecretStore: AutoBackupSecretStore,
    private val autoBackupFolderStorage: AutoBackupFolderStorage,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val autoBackupNotifier: AutoBackupNotifier,
    private val reminderNotifier: ReminderNotifier,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    @Volatile
    private var downloadCancelledByUser = false

    private var pendingExportPassphrase: CharArray? = null

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            userPreferencesManager.audioFormat.collect { format ->
                _uiState.update { it.copy(audioFormat = format) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.appThemeMode.collect { mode ->
                _uiState.update { it.copy(appThemeMode = mode) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.systemLightTheme.collect { mode ->
                _uiState.update { it.copy(systemLightTheme = mode) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.systemDarkTheme.collect { mode ->
                _uiState.update { it.copy(systemDarkTheme = mode) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.insightDateRangeMode.collect { mode ->
                _uiState.update { it.copy(insightDateRangeMode = mode) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.journalFeedStyle.collect { style ->
                _uiState.update { it.copy(journalFeedStyle = style) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isMarkdownEnabled.collect { enabled ->
                _uiState.update { it.copy(isMarkdownEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.timeFormat.collect { format ->
                _uiState.update { it.copy(timeFormat = format) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.startOfWeek.collect { start ->
                _uiState.update { it.copy(startOfWeek = start) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.appLockMode.collect { lockMode ->
                _uiState.update { it.copy(appLockMode = lockMode) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.appLockTimeout.collect { timeout ->
                _uiState.update { it.copy(appLockTimeout = timeout) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.customPin.collect { pin ->
                _uiState.update { it.copy(hasCustomPin = !pin.isNullOrBlank()) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isScreenPrivacyEnabled.collect { enabled ->
                _uiState.update { it.copy(isScreenPrivacyEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isInternetAccessEnabled.collect { enabled ->
                _uiState.update { it.copy(isInternetAccessEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isEncryptBackupEnabled.collect { enabled ->
                _uiState.update { it.copy(isEncryptBackupEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.autoBackupConfig.collect { config ->
                val accessible = config.folderUriString
                    ?.let { runCatching { autoBackupFolderStorage.hasPersistedReadWritePermission(Uri.parse(it)) }.getOrDefault(false) }
                    ?: false
                _uiState.update {
                    it.copy(
                        autoBackupConfig = config,
                        isAutoBackupFolderAccessible = accessible
                    )
                }
            }
        }
        viewModelScope.launch {
            autoBackupScheduler.observeIsRunning().collect { running ->
                _uiState.update { it.copy(isAutoBackupRunning = running) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.reminderConfig.collect { config ->
                _uiState.update { it.copy(reminderConfig = config) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isSpeechToTextEnabled.collect { enabled ->
                _uiState.update { it.copy(isSpeechToTextEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isFolderEnabled.collect { enabled ->
                _uiState.update { it.copy(isFolderEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isNotesOrganisationEnabled.collect { enabled ->
                _uiState.update { it.copy(isNotesOrganisationEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isTopicsEnabled.collect { enabled ->
                _uiState.update { it.copy(isTopicsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isPeopleEnabled.collect { enabled ->
                _uiState.update { it.copy(isPeopleEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isMoodEnabled.collect { enabled ->
                _uiState.update { it.copy(isMoodEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.navigationBarConfig.collect { config ->
                _uiState.update { it.copy(navigationBarConfig = config) }
            }
        }
        viewModelScope.launch {
            speechModelManager.selectedModel.collect { spec ->
                _uiState.update { state ->
                    val isSelectedDownloaded = spec in state.downloadedModels
                    state.copy(
                        selectedModelSpec = spec,
                        isModelDownloaded = isSelectedDownloaded,
                        sttModelDownloadState = when {
                            state.downloadingModelSpec == spec -> ModelDownloadState.Downloading(state.downloadProgress ?: 0f)
                            state.downloadingModelSpec != null -> state.sttModelDownloadState
                            isSelectedDownloaded -> ModelDownloadState.Downloaded
                            state.downloadErrorModelSpec == spec && state.downloadErrorMessage != null ->
                                ModelDownloadState.Error(state.downloadErrorMessage)
                            else -> ModelDownloadState.Idle
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.downloadedModels.collect { downloaded ->
                _uiState.update { state ->
                    val isSelectedDownloaded = state.selectedModelSpec in downloaded
                    state.copy(
                        downloadedModels = downloaded,
                        isModelDownloaded = isSelectedDownloaded,
                        sttModelDownloadState = when {
                            state.downloadingModelSpec != null -> state.sttModelDownloadState
                            isSelectedDownloaded -> ModelDownloadState.Downloaded
                            state.downloadErrorModelSpec == state.selectedModelSpec && state.downloadErrorMessage != null ->
                                ModelDownloadState.Error(state.downloadErrorMessage)
                            else -> ModelDownloadState.Idle
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.downloadingModel.collect { downloading ->
                _uiState.update { state ->
                    state.copy(downloadingModelSpec = downloading)
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.selectedIndicVariant.collect { variant ->
                _uiState.update { state ->
                    state.copy(selectedIndicVariant = variant)
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.downloadedIndicVariants.collect { variants ->
                _uiState.update { state ->
                    state.copy(downloadedIndicVariants = variants)
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.downloadingIndicVariant.collect { variant ->
                _uiState.update { state ->
                    state.copy(downloadingIndicVariant = variant)
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.isModelDownloaded.collect { downloaded ->
                _uiState.update { state ->
                    val updatedState = if (state.downloadingModelSpec != null) {
                        state.sttModelDownloadState
                    } else if (downloaded) {
                        ModelDownloadState.Downloaded
                    } else if (state.downloadErrorModelSpec == state.selectedModelSpec && state.downloadErrorMessage != null) {
                        ModelDownloadState.Error(state.downloadErrorMessage)
                    } else {
                        ModelDownloadState.Idle
                    }
                    state.copy(
                        isModelDownloaded = downloaded,
                        sttModelDownloadState = updatedState
                    )
                }
            }
        }
        viewModelScope.launch {
            speechModelManager.downloadProgress.collect { progress ->
                _uiState.update { state ->
                    if (progress != null && progress < 1.0f) {
                        state.copy(
                            downloadProgress = progress,
                            sttModelDownloadState = ModelDownloadState.Downloading(progress)
                        )
                    } else {
                        state.copy(downloadProgress = progress)
                    }
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        val results = SettingRegistry.search(query)
        _uiState.value = _uiState.value.copy(
            searchQuery = query,
            isSearching = query.isNotBlank(),
            searchResults = results
        )
    }

    fun clearSearch() {
        _uiState.value = _uiState.value.copy(
            searchQuery = "",
            isSearching = false,
            searchResults = emptyList()
        )
    }

    fun setActiveSubScreen(subScreen: SettingsSubScreen) {
        _uiState.value = _uiState.value.copy(
            activeSubScreen = subScreen,
            isViewingAppLockDetail = false,
            isViewingNavigationBarDetail = false,
            isViewingThemeGallery = false
        )
    }

    fun highlightSetting(key: String?) {
        _uiState.value = _uiState.value.copy(highlightedSettingKey = key)
        if (key != null) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(2500L)
                if (_uiState.value.highlightedSettingKey == key) {
                    _uiState.value = _uiState.value.copy(highlightedSettingKey = null)
                }
            }
        }
    }

    fun setViewingAppLockDetail(viewing: Boolean) {
        _uiState.value = _uiState.value.copy(isViewingAppLockDetail = viewing)
    }

    fun setViewingNavigationBarDetail(viewing: Boolean) {
        _uiState.value = _uiState.value.copy(isViewingNavigationBarDetail = viewing)
    }

    fun setViewingThemeGallery(viewing: Boolean) {
        _uiState.value = _uiState.value.copy(isViewingThemeGallery = viewing)
    }

    fun setNavBarGlassEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarGlassEnabled(enabled)
        }
    }

    fun setNavBarGlassOpacity(percent: Int) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarGlassOpacity(percent)
        }
    }

    fun setNavBarRoundGlass(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarRoundGlass(enabled)
        }
    }

    fun setNavBarGlassEdgeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarGlassEdgeEnabled(enabled)
        }
    }

    fun setNavBarBottomMarginDp(marginDp: Int) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarBottomMarginDp(marginDp)
        }
    }

    fun setNavBarHeightPercent(percent: Int) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarHeightPercent(percent)
        }
    }

    fun setNavBarMaxWidthPercent(percent: Int) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarMaxWidthPercent(percent)
        }
    }

    fun setNavBarButtonSpacingDp(spacingDp: Int) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarButtonSpacingDp(spacingDp)
        }
    }

    fun setNavBarDisableAutoHide(disabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarDisableAutoHide(disabled)
        }
    }

    fun setNavBarTabSwipeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setNavBarTabSwipeEnabled(enabled)
        }
    }

    fun resetNavBarSize() {
        viewModelScope.launch {
            userPreferencesManager.resetNavBarSize()
        }
    }

    fun setAudioFormat(format: AudioFormat) {
        viewModelScope.launch {
            userPreferencesManager.setAudioFormat(format)
        }
    }

    fun setAppThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            userPreferencesManager.setAppThemeMode(mode)
        }
    }

    fun setSystemLightTheme(mode: AppThemeMode) {
        viewModelScope.launch {
            userPreferencesManager.setSystemLightTheme(mode)
        }
    }

    fun setSystemDarkTheme(mode: AppThemeMode) {
        viewModelScope.launch {
            userPreferencesManager.setSystemDarkTheme(mode)
        }
    }

    fun setJournalFeedStyle(style: dev.voicejournal.domain.model.JournalFeedStyle) {
        viewModelScope.launch {
            userPreferencesManager.setJournalFeedStyle(style)
        }
    }

    fun setInsightDateRangeMode(mode: InsightDateRangeMode) {
        viewModelScope.launch {
            userPreferencesManager.setInsightDateRangeMode(mode)
        }
    }

    fun setMarkdownEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setMarkdownEnabled(enabled)
        }
    }

    fun setTimeFormat(format: TimeFormat) {
        viewModelScope.launch {
            userPreferencesManager.setTimeFormat(format)
        }
    }

    fun setStartOfWeek(start: StartOfWeek) {
        viewModelScope.launch {
            userPreferencesManager.setStartOfWeek(start)
        }
    }

    fun setAppLockMode(mode: AppLockMode) {
        if (mode == AppLockMode.CUSTOM_PIN) {
            _uiState.update { it.copy(showPinSetupDialog = true) }
            return
        }
        viewModelScope.launch {
            userPreferencesManager.setAppLockMode(mode)
            userPreferencesManager.setCustomPin(null)
        }
    }

    fun modifyCustomPin() {
        _uiState.update { it.copy(showPinSetupDialog = true) }
    }

    fun setAppLockTimeout(timeout: AppLockTimeout) {
        viewModelScope.launch {
            userPreferencesManager.setAppLockTimeout(timeout)
        }
    }

    fun saveCustomPin(pin: String) {
        if (pin.length != UserPreferencesManager.CUSTOM_PIN_LENGTH || !pin.all { it.isDigit() }) {
            return
        }
        viewModelScope.launch {
            userPreferencesManager.setCustomPin(pin)
            userPreferencesManager.clearFailedPinAttempts()
            userPreferencesManager.setAppLockMode(AppLockMode.CUSTOM_PIN)
            _uiState.update { it.copy(showPinSetupDialog = false) }
        }
    }

    fun dismissPinSetupDialog() {
        _uiState.update { it.copy(showPinSetupDialog = false) }
        val current = _uiState.value
        if (!current.hasCustomPin && current.appLockMode == AppLockMode.CUSTOM_PIN) {
            viewModelScope.launch {
                userPreferencesManager.setAppLockMode(AppLockMode.NONE)
            }
        }
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setScreenPrivacyEnabled(enabled)
        }
    }

    fun setEncryptBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setEncryptBackupEnabled(enabled)
            val autoConfig = _uiState.value.autoBackupConfig
            if (enabled && autoConfig.enabled && !autoConfig.hasSavedPassphrase) {
                _uiState.update {
                    it.copy(
                        showAutoBackupPasswordDialog = true,
                        pendingEnableAutoBackupAfterPassword = true
                    )
                }
            } else if (!enabled) {
                if (autoConfig.hasSavedPassphrase) {
                    userPreferencesManager.setAutoBackupPassphraseEncrypted(null)
                }
                userPreferencesManager.clearAutoBackupErrorIfMatches(
                    setOf(
                        AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
                        AutoBackupStatus.ERROR_KEYSTORE_INVALIDATED
                    )
                )
                autoBackupNotifier.clearFailureNotification()
            }
        }
    }

    fun onAutoBackupToggleChanged(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                userPreferencesManager.setAutoBackupEnabled(false)
                autoBackupScheduler.cancelAll()
                _uiState.update {
                    it.copy(
                        pendingEnableAutoBackupAfterFolder = false,
                        pendingEnableAutoBackupAfterPassword = false
                    )
                }
                return@launch
            }

            val state = _uiState.value
            val hasFolder = !state.autoBackupConfig.folderUriString.isNullOrBlank() && state.isAutoBackupFolderAccessible
            if (!hasFolder) {
                _uiState.update {
                    it.copy(
                        pendingEnableAutoBackupAfterFolder = true,
                        autoBackupFolderPickerRequestId = System.nanoTime()
                    )
                }
                return@launch
            }

            if (state.isEncryptBackupEnabled && !state.autoBackupConfig.hasSavedPassphrase) {
                _uiState.update {
                    it.copy(
                        showAutoBackupPasswordDialog = true,
                        pendingEnableAutoBackupAfterPassword = true
                    )
                }
                return@launch
            }

            enableAndStartAutoBackup()
        }
    }

    fun requestAutoBackupFolderPicker() {
        _uiState.update { it.copy(autoBackupFolderPickerRequestId = System.nanoTime()) }
    }

    fun consumeAutoBackupFolderPickerRequest() {
        _uiState.update { it.copy(autoBackupFolderPickerRequestId = 0L) }
    }

    fun onAutoBackupFolderPickerCancelled() {
        _uiState.update { it.copy(pendingEnableAutoBackupAfterFolder = false) }
    }

    fun onAutoBackupFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            val previousUriStr = _uiState.value.autoBackupConfig.folderUriString
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            } catch (_: SecurityException) {
                _uiState.update {
                    it.copy(
                        pendingEnableAutoBackupAfterFolder = false,
                        backupResultDialog = BackupResultDialog(
                            title = "Folder Access Needed",
                            message = "Couldn't access that folder. Please choose another."
                        )
                    )
                }
                return@launch
            }

            if (!previousUriStr.isNullOrBlank() && previousUriStr != treeUri.toString()) {
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(Uri.parse(previousUriStr), flags)
                }
            }

            val displayName = autoBackupFolderStorage.resolveFolderDisplayName(treeUri)
            userPreferencesManager.setAutoBackupFolder(treeUri.toString(), displayName)
            userPreferencesManager.clearAutoBackupErrorIfMatches(
                setOf(
                    AutoBackupStatus.ERROR_NO_FOLDER,
                    AutoBackupStatus.ERROR_PERMISSION_REVOKED
                )
            )
            autoBackupNotifier.clearFailureNotification()
            _uiState.update { it.copy(isAutoBackupFolderAccessible = true) }

            val shouldEnable = _uiState.value.pendingEnableAutoBackupAfterFolder
            val alreadyEnabled = _uiState.value.autoBackupConfig.enabled
            _uiState.update { it.copy(pendingEnableAutoBackupAfterFolder = false) }

            if (shouldEnable || alreadyEnabled) {
                if (_uiState.value.isEncryptBackupEnabled && !_uiState.value.autoBackupConfig.hasSavedPassphrase) {
                    _uiState.update {
                        it.copy(
                            showAutoBackupPasswordDialog = true,
                            pendingEnableAutoBackupAfterPassword = true
                        )
                    }
                } else {
                    enableAndStartAutoBackup()
                }
            }
        }
    }

    fun showAutoBackupPasswordDialog() {
        _uiState.update { it.copy(showAutoBackupPasswordDialog = true) }
    }

    fun dismissAutoBackupPasswordDialog() {
        val wasEnabling = _uiState.value.pendingEnableAutoBackupAfterPassword
        _uiState.update {
            it.copy(
                showAutoBackupPasswordDialog = false,
                pendingEnableAutoBackupAfterPassword = false
            )
        }
        if (wasEnabling && _uiState.value.autoBackupConfig.enabled && !_uiState.value.autoBackupConfig.hasSavedPassphrase) {
            viewModelScope.launch {
                userPreferencesManager.recordAutoBackupResult(
                    status = AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
                    timestampMs = System.currentTimeMillis(),
                    errorMessage = "Set a password to resume backups."
                )
            }
        }
    }

    fun saveAutoBackupPassphrase(passphrase: CharArray) {
        viewModelScope.launch {
            try {
                val encrypted = autoBackupSecretStore.encrypt(passphrase)
                userPreferencesManager.setAutoBackupPassphraseEncrypted(encrypted)
                userPreferencesManager.clearAutoBackupErrorIfMatches(
                    setOf(
                        AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
                        AutoBackupStatus.ERROR_KEYSTORE_INVALIDATED
                    )
                )
                autoBackupNotifier.clearFailureNotification()
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        showAutoBackupPasswordDialog = false,
                        pendingEnableAutoBackupAfterPassword = false,
                        backupResultDialog = BackupResultDialog(
                            title = "Could Not Save Password",
                            message = "Couldn't save your password. Please try again."
                        )
                    )
                }
                return@launch
            } finally {
                BackupCrypto.wipeCharArray(passphrase)
            }

            val shouldStart = _uiState.value.pendingEnableAutoBackupAfterPassword || _uiState.value.autoBackupConfig.enabled
            _uiState.update {
                it.copy(
                    showAutoBackupPasswordDialog = false,
                    pendingEnableAutoBackupAfterPassword = false
                )
            }
            if (shouldStart) {
                enableAndStartAutoBackup()
            }
        }
    }

    fun runAutoBackupNow() {
        val state = _uiState.value
        val hasFolder = !state.autoBackupConfig.folderUriString.isNullOrBlank() && state.isAutoBackupFolderAccessible
        if (!hasFolder) {
            requestAutoBackupFolderPicker()
            return
        }
        if (state.isEncryptBackupEnabled && !state.autoBackupConfig.hasSavedPassphrase) {
            _uiState.update {
                it.copy(
                    showAutoBackupPasswordDialog = true,
                    pendingEnableAutoBackupAfterPassword = true
                )
            }
            return
        }
        if (!state.autoBackupConfig.enabled) {
            viewModelScope.launch { enableAndStartAutoBackup() }
        } else {
            autoBackupScheduler.triggerImmediateBackup()
        }
    }

    fun clearAutoBackupFolder() {
        viewModelScope.launch {
            val previousUriStr = _uiState.value.autoBackupConfig.folderUriString
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if (!previousUriStr.isNullOrBlank()) {
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(Uri.parse(previousUriStr), flags)
                }
            }
            autoBackupScheduler.cancelAll()
            autoBackupNotifier.clearFailureNotification()
            userPreferencesManager.resetAutoBackupState()
            _uiState.update {
                it.copy(
                    isAutoBackupFolderAccessible = false,
                    pendingEnableAutoBackupAfterFolder = false,
                    pendingEnableAutoBackupAfterPassword = false
                )
            }
        }
    }

    private suspend fun enableAndStartAutoBackup() {
        userPreferencesManager.setAutoBackupEnabled(true)
        autoBackupScheduler.scheduleDaily(replaceExisting = true)
        autoBackupScheduler.triggerImmediateBackup()
    }

    fun setPendingExportPassphrase(passphrase: CharArray) {
        BackupCrypto.wipeCharArray(pendingExportPassphrase)
        pendingExportPassphrase = passphrase
    }

    fun clearPendingExportPassphrase() {
        BackupCrypto.wipeCharArray(pendingExportPassphrase)
        pendingExportPassphrase = null
    }

    override fun onCleared() {
        clearPendingExportPassphrase()
        super.onCleared()
    }

    fun setSpeechToTextEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setSpeechToTextEnabled(enabled)
        }
    }

    fun setFolderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setFolderEnabled(enabled)
        }
    }

    fun setNotesOrganisationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setNotesOrganisationEnabled(enabled)
        }
    }

    fun setTopicsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setTopicsEnabled(enabled)
        }
    }

    fun setPeopleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setPeopleEnabled(enabled)
        }
    }

    fun setMoodEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setMoodEnabled(enabled)
        }
    }

    fun selectSttModel(spec: SttModelSpec) {
        viewModelScope.launch {
            speechModelManager.selectModel(spec)
        }
    }

    fun selectIndicVariant(variant: IndicConformerVariant) {
        viewModelScope.launch {
            speechModelManager.selectIndicVariant(variant)
        }
    }

    fun setInternetAccessEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                downloadCancelledByUser = true
                speechModelManager.cancelDownload()
                _uiState.update {
                    it.copy(
                        downloadingModelSpec = null,
                        downloadingIndicVariant = null,
                        downloadProgress = null,
                        sttModelDownloadState = if (it.isModelDownloaded) ModelDownloadState.Downloaded else ModelDownloadState.Idle
                    )
                }
            }
            userPreferencesManager.setInternetAccessEnabled(enabled)
        }
    }

    fun dismissInternetRequiredPrompt() {
        _uiState.update {
            it.copy(
                pendingInternetDownloadSpec = null,
                pendingInternetDownloadIndicVariant = null
            )
        }
    }

    fun enableInternetAndResumeDownload() {
        val spec = _uiState.value.pendingInternetDownloadSpec
        val indicVariant = _uiState.value.pendingInternetDownloadIndicVariant
        _uiState.update {
            it.copy(
                pendingInternetDownloadSpec = null,
                pendingInternetDownloadIndicVariant = null,
                isInternetAccessEnabled = true
            )
        }
        viewModelScope.launch {
            userPreferencesManager.setInternetAccessEnabled(true)
            when {
                indicVariant != null -> downloadIndicVariant(indicVariant)
                spec != null -> downloadSttModel(spec)
            }
        }
    }

    fun downloadIndicVariant(variant: IndicConformerVariant) {
        if (!_uiState.value.isInternetAccessEnabled) {
            _uiState.update {
                it.copy(
                    pendingInternetDownloadSpec = SttModelSpec.INDIC_CONFORMER,
                    pendingInternetDownloadIndicVariant = variant
                )
            }
            return
        }
        viewModelScope.launch {
            downloadCancelledByUser = false
            _uiState.update {
                it.copy(
                    downloadingModelSpec = SttModelSpec.INDIC_CONFORMER,
                    downloadingIndicVariant = variant,
                    downloadProgress = 0f,
                    downloadErrorModelSpec = null,
                    downloadErrorMessage = null,
                    sttModelDownloadState = ModelDownloadState.Downloading(0f)
                )
            }
            val success = speechModelManager.ensureIndicVariantDownloaded(variant)
            if (success) {
                speechModelManager.selectIndicVariant(variant)
                speechModelManager.selectModel(SttModelSpec.INDIC_CONFORMER)
                _uiState.update {
                    it.copy(
                        downloadingModelSpec = null,
                        downloadingIndicVariant = null,
                        downloadProgress = null,
                        downloadErrorModelSpec = null,
                        downloadErrorMessage = null,
                        isModelDownloaded = true,
                        sttModelDownloadState = ModelDownloadState.Downloaded
                    )
                }
            } else if (!downloadCancelledByUser) {
                val errMsg = "Download failed — Insufficient storage or network error"
                _uiState.update {
                    it.copy(
                        downloadingModelSpec = null,
                        downloadingIndicVariant = null,
                        downloadProgress = null,
                        downloadErrorModelSpec = SttModelSpec.INDIC_CONFORMER,
                        downloadErrorMessage = errMsg,
                        sttModelDownloadState = ModelDownloadState.Error(errMsg)
                    )
                }
            }
        }
    }

    fun deleteIndicVariant(variant: IndicConformerVariant) {
        viewModelScope.launch {
            speechModelManager.deleteIndicVariant(variant)
            val remainingVariants = IndicConformerVariant.entries.filter {
                it != variant && speechModelManager.isIndicVariantDownloadedSync(it)
            }
            if (variant == _uiState.value.selectedIndicVariant) {
                val fallbackVariant = remainingVariants.firstOrNull()
                if (fallbackVariant != null) {
                    speechModelManager.selectIndicVariant(fallbackVariant)
                } else if (_uiState.value.selectedModelSpec == SttModelSpec.INDIC_CONFORMER) {
                    val remainingModels = SttModelSpec.entries.filter {
                        it != SttModelSpec.INDIC_CONFORMER && speechModelManager.isModelDownloadedSync(it)
                    }
                    val fallbackModel = remainingModels.firstOrNull()
                    if (fallbackModel != null) {
                        speechModelManager.selectModel(fallbackModel)
                    } else {
                        userPreferencesManager.setSttModel("NONE")
                    }
                }
            }
            _uiState.update { state ->
                val isSelectedDownloaded = if (state.selectedModelSpec == SttModelSpec.INDIC_CONFORMER) {
                    speechModelManager.isIndicVariantDownloadedSync(state.selectedIndicVariant)
                } else {
                    state.selectedModelSpec in state.downloadedModels
                }
                state.copy(
                    downloadErrorModelSpec = if (state.downloadErrorModelSpec == SttModelSpec.INDIC_CONFORMER) null else state.downloadErrorModelSpec,
                    downloadErrorMessage = if (state.downloadErrorModelSpec == SttModelSpec.INDIC_CONFORMER) null else state.downloadErrorMessage,
                    isModelDownloaded = isSelectedDownloaded,
                    sttModelDownloadState = if (isSelectedDownloaded) ModelDownloadState.Downloaded else ModelDownloadState.Idle
                )
            }
        }
    }

    fun downloadSttModel(spec: SttModelSpec = _uiState.value.selectedModelSpec) {
        if (spec == SttModelSpec.INDIC_CONFORMER) {
            downloadIndicVariant(_uiState.value.selectedIndicVariant)
            return
        }
        if (!_uiState.value.isInternetAccessEnabled) {
            _uiState.update {
                it.copy(
                    pendingInternetDownloadSpec = spec,
                    pendingInternetDownloadIndicVariant = null
                )
            }
            return
        }
        viewModelScope.launch {
            downloadCancelledByUser = false
            _uiState.update {
                it.copy(
                    downloadingModelSpec = spec,
                    downloadProgress = 0f,
                    downloadErrorModelSpec = null,
                    downloadErrorMessage = null,
                    sttModelDownloadState = ModelDownloadState.Downloading(0f)
                )
            }
            val success = speechModelManager.ensureModelDownloaded(spec)
            if (success) {
                speechModelManager.selectModel(spec)
                _uiState.update {
                    it.copy(
                        downloadingModelSpec = null,
                        downloadProgress = null,
                        downloadErrorModelSpec = null,
                        downloadErrorMessage = null,
                        isModelDownloaded = true,
                        sttModelDownloadState = ModelDownloadState.Downloaded
                    )
                }
            } else if (!downloadCancelledByUser) {
                val errMsg = "Download failed — Insufficient storage or network error"
                _uiState.update {
                    it.copy(
                        downloadingModelSpec = null,
                        downloadProgress = null,
                        downloadErrorModelSpec = spec,
                        downloadErrorMessage = errMsg,
                        sttModelDownloadState = ModelDownloadState.Error(errMsg)
                    )
                }
            }
        }
    }

    fun deleteSttModel(spec: SttModelSpec = _uiState.value.selectedModelSpec) {
        if (spec == SttModelSpec.INDIC_CONFORMER) {
            deleteIndicVariant(_uiState.value.selectedIndicVariant)
            return
        }
        viewModelScope.launch {
            speechModelManager.deleteModel(spec)
            val remaining = SttModelSpec.entries.filter {
                it != spec && speechModelManager.isModelDownloadedSync(it)
            }
            if (spec == _uiState.value.selectedModelSpec) {
                val fallback = remaining.firstOrNull()
                if (fallback != null) {
                    speechModelManager.selectModel(fallback)
                } else {
                    userPreferencesManager.setSttModel("NONE")
                }
            }
            _uiState.update { state ->
                val isSelectedDownloaded = state.selectedModelSpec in remaining
                state.copy(
                    downloadErrorModelSpec = if (state.downloadErrorModelSpec == spec) null else state.downloadErrorModelSpec,
                    downloadErrorMessage = if (state.downloadErrorModelSpec == spec) null else state.downloadErrorMessage,
                    isModelDownloaded = isSelectedDownloaded,
                    sttModelDownloadState = if (isSelectedDownloaded) ModelDownloadState.Downloaded else ModelDownloadState.Idle
                )
            }
        }
    }

    fun cancelModelDownload() {
        downloadCancelledByUser = true
        speechModelManager.cancelDownload()
        _uiState.update {
            it.copy(
                downloadingModelSpec = null,
                downloadingIndicVariant = null,
                downloadProgress = null,
                downloadErrorModelSpec = null,
                downloadErrorMessage = null,
                sttModelDownloadState = if (it.isModelDownloaded) ModelDownloadState.Downloaded else ModelDownloadState.Idle
            )
        }
    }

    fun initiateDeleteAllJournals() {
        _uiState.value = _uiState.value.copy(showDeleteConfirmationDialog = true)
    }

    fun dismissDeleteConfirmation() {
        _uiState.value = _uiState.value.copy(showDeleteConfirmationDialog = false)
    }

    fun confirmDeleteAllJournals() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                showDeleteConfirmationDialog = false,
                isWipingData = true
            )
            journalRepository.wipeAllData()
            _uiState.value = _uiState.value.copy(
                isWipingData = false
            )
        }
    }

    fun exportBackup(targetFile: File, passphrase: CharArray? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExporting = true, backupProgressText = "Preparing backup…", backupResultDialog = null)
            val result = exportManager.exportData(targetFile, passphrase) { progress ->
                _uiState.value = _uiState.value.copy(backupProgressText = progress)
            }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    backupProgressText = null,
                    backupResultDialog = BackupResultDialog(
                        title = if (passphrase != null) "Encrypted Backup Completed" else "Backup Completed",
                        message = if (passphrase != null) {
                            "Your encrypted backup (.vjbackup.enc) has been created successfully."
                        } else {
                            "Your backup has been created successfully."
                        }
                    )
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    backupProgressText = null,
                    backupResultDialog = mapBackupExportErrorToDialog(err)
                )
            }
        }
    }

    fun exportBackupToUri(targetUri: Uri, requireEncryption: Boolean = false) {
        val passphrase = if (requireEncryption) {
            val pending = pendingExportPassphrase
            pendingExportPassphrase = null
            if (pending == null || pending.isEmpty()) {
                BackupCrypto.wipeCharArray(pending)
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        backupProgressText = null,
                        backupResultDialog = BackupResultDialog(
                            title = "Export Cancelled",
                            message = "Your session restarted before the encrypted backup was saved. Please export again to enter your password."
                        )
                    )
                }
                return
            }
            pending
        } else {
            // Explicitly discard any stale passphrase when exporting an unencrypted backup.
            clearPendingExportPassphrase()
            null
        }
        val isEncrypted = passphrase != null
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExporting = true, backupProgressText = "Preparing backup…", backupResultDialog = null)
            val result = try {
                exportManager.exportToUri(targetUri, passphrase) { progress ->
                    _uiState.value = _uiState.value.copy(backupProgressText = progress)
                }
            } finally {
                BackupCrypto.wipeCharArray(passphrase)
            }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    backupProgressText = null,
                    backupResultDialog = BackupResultDialog(
                        title = if (isEncrypted) "Encrypted Backup Completed" else "Backup Completed",
                        message = if (isEncrypted) {
                            "Your encrypted backup (.vjbackup.enc) has been created successfully."
                        } else {
                            "Your backup has been created successfully."
                        }
                    )
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    backupProgressText = null,
                    backupResultDialog = mapBackupExportErrorToDialog(err)
                )
            }
        }
    }

    fun prepareImportFromUri(sourceUri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingBackupFile = true,
                    pendingPlainImportUri = null,
                    pendingEncryptedImportUri = null,
                    importPasswordError = null
                )
            }
            val isEncrypted = importManager.isEncryptedUri(sourceUri)
            _uiState.update {
                it.copy(
                    isCheckingBackupFile = false,
                    pendingPlainImportUri = if (isEncrypted) null else sourceUri,
                    pendingEncryptedImportUri = if (isEncrypted) sourceUri else null
                )
            }
        }
    }

    fun dismissPendingImport() {
        _uiState.update {
            it.copy(
                pendingPlainImportUri = null,
                pendingEncryptedImportUri = null,
                importPasswordError = null
            )
        }
    }

    fun importBackup(sourceFile: File, passphrase: CharArray? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isImporting = true, backupProgressText = "Validating backup…", backupResultDialog = null)
            val result = importManager.importData(sourceFile, passphrase) { progress ->
                _uiState.value = _uiState.value.copy(backupProgressText = progress)
            }
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isImporting = false,
                    backupProgressText = null,
                    backupResultDialog = BackupResultDialog(
                        title = "Backup Restored",
                        message = "Your backup has been restored successfully."
                    )
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isImporting = false,
                    backupProgressText = null,
                    backupResultDialog = mapBackupImportErrorToDialog(listOf(err.localizedMessage ?: ""), err)
                )
            }
        }
    }

    fun importBackupFromUri(sourceUri: Uri, passphrase: CharArray? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImporting = true,
                    backupProgressText = if (passphrase != null) "Decrypting backup…" else "Validating backup…",
                    importPasswordError = null,
                    backupResultDialog = null
                )
            }
            val result = importManager.importFromUri(sourceUri, passphrase) { progress ->
                _uiState.update { it.copy(backupProgressText = progress) }
            }
            when {
                result.success -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            backupProgressText = null,
                            pendingPlainImportUri = null,
                            pendingEncryptedImportUri = null,
                            importPasswordError = null,
                            backupResultDialog = BackupResultDialog(
                                title = "Backup Restored",
                                message = "Your backup has been restored successfully."
                            )
                        )
                    }
                }
                result.errorType == BackupErrorType.WRONG_PASSWORD -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            backupProgressText = null,
                            pendingEncryptedImportUri = sourceUri,
                            importPasswordError = "Incorrect password. Please try again."
                        )
                    }
                }
                result.errorType == BackupErrorType.PASSWORD_REQUIRED -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            backupProgressText = null,
                            pendingPlainImportUri = null,
                            pendingEncryptedImportUri = sourceUri,
                            importPasswordError = null
                        )
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            backupProgressText = null,
                            pendingPlainImportUri = null,
                            pendingEncryptedImportUri = null,
                            importPasswordError = null,
                            backupResultDialog = mapBackupImportErrorToDialog(result.validationErrors, null, result.errorType)
                        )
                    }
                }
            }
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setReminderEnabled(enabled)
            val updated = _uiState.value.reminderConfig.copy(enabled = enabled)
            if (enabled) {
                reminderNotifier.ensureChannel()
                reminderScheduler.scheduleNext(updated)
            } else {
                reminderScheduler.cancel()
            }
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            userPreferencesManager.setReminderTime(hour, minute)
            val updated = _uiState.value.reminderConfig.copy(hour = hour, minute = minute)
            if (updated.enabled) {
                reminderScheduler.scheduleNext(updated)
            }
        }
    }

    fun toggleReminderDay(dayOfWeek: Int) {
        val current = _uiState.value.reminderConfig.activeDays
        val next = if (dayOfWeek in current) {
            if (current.size <= 1) return // Keep at least one day active
            current - dayOfWeek
        } else {
            current + dayOfWeek
        }
        viewModelScope.launch {
            userPreferencesManager.setReminderDays(next)
            val updated = _uiState.value.reminderConfig.copy(daysOfWeek = next)
            if (updated.enabled) {
                reminderScheduler.scheduleNext(updated)
            }
        }
    }

    fun setReminderSmartSkip(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setReminderSmartSkip(enabled)
        }
    }

    fun dismissBackupResultDialog() {
        _uiState.value = _uiState.value.copy(backupResultDialog = null)
    }
}
