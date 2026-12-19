package dev.voicejournal.ui.settings.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.saveable.rememberSaveable
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.components.BackupExportPasswordDialog
import dev.voicejournal.ui.components.BackupImportPasswordDialog
import dev.voicejournal.ui.components.BackupRestoreConfirmationDialog
import dev.voicejournal.ui.components.BackupResultAlertDialog
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.settings.components.SettingToggleRow
import dev.voicejournal.ui.settings.components.settingHighlight
import dev.voicejournal.ui.designsystem.theme.AppTheme

@Composable
fun LocalBackupScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var showExportPasswordDialog by remember { mutableStateOf(false) }

    uiState.backupResultDialog?.let { dialogInfo ->
        BackupResultAlertDialog(
            dialogInfo = dialogInfo,
            onDismiss = { viewModel.dismissBackupResultDialog() }
        )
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
                subtitle = "Protect exports with a password (.vjbackup.enc). Readable ZIP when off.",
                icon = Icons.Default.Lock,
                checked = uiState.isEncryptBackupEnabled,
                onCheckedChange = { viewModel.setEncryptBackupEnabled(it) },
                modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "encrypt_backup")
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
                        text = "Export or import your journal entries, tags, and audio recordings as a ZIP or encrypted (.vjbackup.enc) archive via Storage Access Framework.",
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
                                text = "Exports are AES-256 encrypted. Keep your password safe — lost passwords cannot be recovered.",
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
                                text = "Backups are unencrypted. Store them securely.",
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
