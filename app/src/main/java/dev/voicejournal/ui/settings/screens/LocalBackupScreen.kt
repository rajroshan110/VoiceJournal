package dev.voicejournal.ui.settings.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.voicejournal.data.backup.auto.AutoBackupStatus
import dev.voicejournal.ui.components.BackupExportPasswordDialog
import dev.voicejournal.ui.components.BackupImportPasswordDialog
import dev.voicejournal.ui.components.BackupRestoreConfirmationDialog
import dev.voicejournal.ui.components.BackupResultAlertDialog
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.settings.components.SettingToggleRow
import dev.voicejournal.ui.settings.components.settingHighlight

@Composable
fun LocalBackupScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    var showExportPasswordDialog by remember { mutableStateOf(false) }

    uiState.backupResultDialog?.let { dialogInfo ->
        BackupResultAlertDialog(
            dialogInfo = dialogInfo,
            onDismiss = { viewModel.dismissBackupResultDialog() }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Gracefully degrade to in-app status if denied.
    }

    val requestNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onAutoBackupFolderSelected(uri)
        } else {
            viewModel.onAutoBackupFolderPickerCancelled()
        }
    }

    LaunchedEffect(uiState.autoBackupFolderPickerRequestId) {
        if (uiState.autoBackupFolderPickerRequestId != 0L) {
            viewModel.consumeAutoBackupFolderPickerRequest()
            dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
            autoBackupFolderLauncher.launch(null)
        }
    }

    val plainExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let {
            viewModel.exportBackupToUri(it, requireEncryption = false)
        }
    }

    val encryptedExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri, requireEncryption = true)
        } else {
            viewModel.clearPendingExportPassphrase()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.prepareImportFromUri(it)
        }
    }

    if (showExportPasswordDialog) {
        BackupExportPasswordDialog(
            onConfirm = { passphrase ->
                showExportPasswordDialog = false
                viewModel.setPendingExportPassphrase(passphrase)
                dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                encryptedExportLauncher.launch("VoiceJournal_Backup_${System.currentTimeMillis()}.vjbackup.enc")
            },
            onDismiss = {
                showExportPasswordDialog = false
                viewModel.clearPendingExportPassphrase()
            }
        )
    }

    if (uiState.showAutoBackupPasswordDialog) {
        BackupExportPasswordDialog(
            title = "Automatic Backup Password",
            description = "Protects your daily backups. Saved securely on this device so backups run automatically.",
            onConfirm = { passphrase ->
                viewModel.saveAutoBackupPassphrase(passphrase)
            },
            onDismiss = {
                viewModel.dismissAutoBackupPasswordDialog()
            }
        )
    }

    uiState.pendingPlainImportUri?.let { uri ->
        BackupRestoreConfirmationDialog(
            onConfirm = {
                viewModel.dismissPendingImport()
                viewModel.importBackupFromUri(uri)
            },
            onDismiss = { viewModel.dismissPendingImport() }
        )
    }

    uiState.pendingEncryptedImportUri?.let { uri ->
        BackupImportPasswordDialog(
            isSubmitting = uiState.isImporting,
            errorMessage = uiState.importPasswordError,
            onConfirm = { passphrase ->
                viewModel.importBackupFromUri(uri, passphrase)
            },
            onDismiss = { viewModel.dismissPendingImport() }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val minHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Backup Encryption Option Toggle
            SettingToggleRow(
                title = "Encrypt Exported Backups",
                subtitle = "Protect backups with a password.",
                icon = Icons.Default.Lock,
                checked = uiState.isEncryptBackupEnabled,
                onCheckedChange = { viewModel.setEncryptBackupEnabled(it) },
                modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "encrypt_backup")
            )

            // Automatic Daily Backup Card
            AutomaticBackupCard(
                uiState = uiState,
                onToggleEnabled = { enabled ->
                    if (enabled) {
                        requestNotificationPermissionIfNeeded()
                    }
                    viewModel.onAutoBackupToggleChanged(enabled)
                },
                onPickFolder = { viewModel.requestAutoBackupFolderPicker() },
                onClearFolder = { viewModel.clearAutoBackupFolder() },
                onSetPassword = { viewModel.showAutoBackupPasswordDialog() },
                onRunNow = { viewModel.runAutoBackupNow() },
                modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "auto_backup")
            )

            // Local Export & Import Card
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .settingHighlight(uiState.highlightedSettingKey in listOf("export_backup", "import_backup"))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Local Backup & Restore",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Export or restore your notes, tags, and audio.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Security Status Banner
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isEncryptBackupEnabled) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Encrypted",
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Backups are encrypted. Lost passwords cannot be recovered.",
                                color = colors.primary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = colors.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Backups are unencrypted. Store them safely.",
                                color = colors.error,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    val isBusy = uiState.isExporting || uiState.isCheckingBackupFile || (uiState.isImporting && uiState.pendingEncryptedImportUri == null)
                    if (isBusy) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = colors.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = when {
                                    uiState.isCheckingBackupFile -> "Checking backup file…"
                                    uiState.backupProgressText != null -> uiState.backupProgressText
                                    uiState.isExporting -> "Preparing backup…"
                                    else -> "Validating backup…"
                                },
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppSecondaryOutlinedButton(
                                onClick = {
                                    if (uiState.isEncryptBackupEnabled) {
                                        showExportPasswordDialog = true
                                    } else {
                                        dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                                        plainExportLauncher.launch("VoiceJournal_Backup_${System.currentTimeMillis()}.vjbackup.zip")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Export Backup",
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }

                            AppSecondaryOutlinedButton(
                                onClick = {
                                    dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                                    importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Import Backup",
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Flexible Spacer to push privacy context note to footer
            Spacer(modifier = Modifier.weight(1f))

            // Local-First Architecture Note (Footer Context)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Local-First Architecture",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "VoiceJournal operates without third-party cloud synchronization to protect your privacy and ensure complete data ownership. You can create full, portable backup archives anytime and transfer them securely to any device or storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AutomaticBackupCard(
    uiState: SettingsUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onClearFolder: () -> Unit,
    onSetPassword: () -> Unit,
    onRunNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val config = uiState.autoBackupConfig
    val hasFolder = !config.folderUriString.isNullOrBlank()
    val folderAccessible = hasFolder && uiState.isAutoBackupFolderAccessible
    val needsPassword = uiState.isEncryptBackupEnabled && !config.hasSavedPassphrase
    val isRunning = uiState.isAutoBackupRunning

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Automatic Backup",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Backs up daily and deletes auto-backups older than 3 days.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            // Folder row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Folder",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = when {
                            !hasFolder -> "Not selected"
                            !folderAccessible -> "${config.folderDisplayName ?: "Selected folder"} (access needed)"
                            else -> config.folderDisplayName ?: "Selected folder"
                        },
                        color = if (hasFolder && !folderAccessible) colors.error else colors.textPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasFolder) {
                    TextButton(
                        onClick = onClearFolder,
                        enabled = !isRunning
                    ) {
                        Text(
                            text = "Clear",
                            color = if (isRunning) colors.textSecondary.copy(alpha = 0.5f) else colors.textSecondary
                        )
                    }
                }
                TextButton(
                    onClick = onPickFolder,
                    enabled = !isRunning
                ) {
                    val labelColor = if (hasFolder && !folderAccessible) colors.error else colors.primary
                    Text(
                        text = when {
                            !hasFolder -> "Choose Folder"
                            !folderAccessible -> "Reconnect"
                            else -> "Change"
                        },
                        color = if (isRunning) labelColor.copy(alpha = 0.5f) else labelColor
                    )
                }
            }

            // Status / warning banner
            val isStalePasswordError = !uiState.isEncryptBackupEnabled &&
                (config.lastStatus == AutoBackupStatus.ERROR_PASSWORD_REQUIRED ||
                    config.lastStatus == AutoBackupStatus.ERROR_KEYSTORE_INVALIDATED)
            when {
                isRunning -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Running automatic backup…",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                config.enabled && !folderAccessible -> {
                    Text(
                        text = config.lastErrorMessage ?: "Reconnect your backup folder to resume.",
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
                hasFolder && needsPassword -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (config.lastStatus == AutoBackupStatus.ERROR_KEYSTORE_INVALIDATED) {
                                "Re-enter your password to resume."
                            } else if (config.enabled) {
                                "Set a password to resume."
                            } else {
                                "Set a password to back up."
                            },
                            color = if (config.enabled) colors.error else colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onSetPassword) {
                            Text("Set Password", color = colors.primary)
                        }
                    }
                }
                !isStalePasswordError &&
                    config.lastStatus != AutoBackupStatus.IDLE &&
                    config.lastStatus != AutoBackupStatus.SUCCESS -> {
                    Text(
                        text = config.lastErrorMessage ?: "Last automatic backup failed.",
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
                config.lastSuccessAtMs > 0L -> {
                    val elapsedMs = (System.currentTimeMillis() - config.lastSuccessAtMs).coerceAtLeast(0L)
                    val relativeTime = if (elapsedMs < DateUtils.MINUTE_IN_MILLIS) {
                        "Just now"
                    } else {
                        DateUtils.getRelativeTimeSpanString(
                            config.lastSuccessAtMs,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS
                        ).toString()
                    }
                    val formatLabel = if (config.lastFileName?.endsWith(".enc") == true) {
                        "encrypted"
                    } else {
                        "ZIP"
                    }
                    val cleanupNote = if (config.lastDeletedCount > 0) {
                        " · removed ${config.lastDeletedCount} old"
                    } else {
                        ""
                    }
                    Text(
                        text = "Last backup: $relativeTime ($formatLabel)$cleanupNote",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Action row — only show once a folder is selected, regardless of encryption toggle
            if (hasFolder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppSecondaryOutlinedButton(
                        onClick = onRunNow,
                        enabled = !isRunning && folderAccessible && !needsPassword,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isRunning) "Backing up…" else "Back up now",
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (uiState.isEncryptBackupEnabled && config.hasSavedPassphrase) {
                        AppSecondaryOutlinedButton(
                            onClick = onSetPassword,
                            enabled = !isRunning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Password",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
