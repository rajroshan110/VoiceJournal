package dev.voicejournal.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.voicejournal.data.backup.v1.dto.BackupErrorType
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.settings.BackupResultDialog

const val MIN_BACKUP_PASSPHRASE_LENGTH = 8

/**
 * Mapper turning backup export failures into user-friendly dialog copy.
 */
fun mapBackupExportErrorToDialog(exception: Throwable? = null): BackupResultDialog {
    val exMsg = exception?.localizedMessage?.lowercase() ?: ""
    return when {
        exMsg.contains("enospc") || exMsg.contains("no space left") || exMsg.contains("storage") -> BackupResultDialog(
            title = "Insufficient Storage",
            message = "There isn't enough storage space available to complete the backup export."
        )
        exMsg.contains("permission") || exMsg.contains("securityexception") -> BackupResultDialog(
            title = "Export Permission Denied",
            message = "VoiceJournal could not write to the selected location. Please choose another folder and try again."
        )
        else -> BackupResultDialog(
            title = "Export Failed",
            message = "The backup could not be created. Please try again or choose a different save location."
        )
    }
}

/**
 * Shared mapper turning backup import failures into user-friendly dialog copy.
 */
fun mapBackupImportErrorToDialog(
    errors: List<String>,
    exception: Throwable? = null,
    errorType: BackupErrorType = BackupErrorType.NONE
): BackupResultDialog {
    val joined = errors.joinToString(" ").lowercase()
    val exMsg = exception?.localizedMessage?.lowercase() ?: ""

    return when {
        errorType == BackupErrorType.WRONG_PASSWORD -> BackupResultDialog(
            title = "Incorrect Password",
            message = "The password you entered could not decrypt this backup. Please check your password and try again."
        )
        errorType == BackupErrorType.UNSUPPORTED_ENCRYPTION -> BackupResultDialog(
            title = "Unsupported Encrypted Backup",
            message = "This encrypted backup uses a format or version that is not supported by this version of VoiceJournal."
        )
        errorType == BackupErrorType.UNSUPPORTED_VERSION ||
            joined.contains("unsupported format_version") ||
            joined.contains("min_reader_version") -> BackupResultDialog(
            title = "Unsupported Backup",
            message = "This backup was created by a newer version of Voice Journal and cannot be restored by this version."
        )
        errorType == BackupErrorType.INTEGRITY_FAILED ||
            joined.contains("sha-256 mismatch") ||
            joined.contains("size mismatch") ||
            joined.contains("integrity") -> BackupResultDialog(
            title = "Backup Verification Failed",
            message = "One or more files failed integrity verification. The restore has been cancelled to protect your existing data."
        )
        errorType == BackupErrorType.CORRUPTED ||
            joined.contains("corrupted") ||
            joined.contains("truncated") ||
            joined.contains("missing required file") ||
            joined.contains("failed to parse") ||
            joined.contains("invalid format_name") -> BackupResultDialog(
            title = "Backup Corrupted",
            message = "This backup file is incomplete, corrupted, or has been modified and cannot be restored."
        )
        errorType == BackupErrorType.INSUFFICIENT_STORAGE ||
            exMsg.contains("enospc") ||
            exMsg.contains("no space left") ||
            exMsg.contains("storage") -> BackupResultDialog(
            title = "Insufficient Storage",
            message = "There isn't enough storage space available to complete the restore."
        )
        else -> BackupResultDialog(
            title = "Restore Failed",
            message = "The backup could not be restored. Your existing data has not been modified."
        )
    }
}

/**
 * Reusable confirmation dialog for restoring an unencrypted backup archive.
 * Used consistently across Settings (Sync & Backup) and Journal Empty State.
 */
@Composable
fun BackupRestoreConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Restore Backup",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = "Restoring a backup will replace all current Voice Journal data on this device, including notes, media, tags, and settings.\n\nThis action cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Restore",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

/**
 * Passphrase creation dialog shown before saving an encrypted `.vjbackup.enc` export.
 * Uses `remember` (never `rememberSaveable`) so passphrases are never serialized into saved state.
 */
@Composable
fun BackupExportPasswordDialog(
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Encrypt Backup",
    description: String = "Set a password to protect this backup file (.vjbackup.enc). You will need it to restore your data."
) {
    val colors = AppTheme.colors
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val tooShort = password.isNotEmpty() && password.length < MIN_BACKUP_PASSPHRASE_LENGTH
    val onlySpaces = password.length >= MIN_BACKUP_PASSPHRASE_LENGTH && password.isBlank()
    val mismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val isValid = password.length >= MIN_BACKUP_PASSPHRASE_LENGTH &&
        password.isNotBlank() &&
        password == confirmPassword

    val submit = {
        if (isValid) {
            val chars = password.toCharArray()
            password = ""
            confirmPassword = ""
            onConfirm(chars)
        }
    }

    AppAlertDialog(
        onDismissRequest = {
            password = ""
            confirmPassword = ""
            onDismiss()
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    isError = tooShort || onlySpaces,
                    supportingText = when {
                        tooShort -> { { Text("Use at least $MIN_BACKUP_PASSPHRASE_LENGTH characters.") } }
                        onlySpaces -> { { Text("Password cannot contain only spaces.") } }
                        else -> null
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    ),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(
                                text = if (showPassword) "Hide" else "Show",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm password") },
                    singleLine = true,
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text("Passwords do not match.") }
                    } else null,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(top = 2.dp)
                    )
                    Text(
                        text = "If you forget this password, this backup cannot be recovered. VoiceJournal cannot reset it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = submit,
                enabled = isValid
            ) {
                Text(
                    text = "Continue",
                    color = if (isValid) colors.primary else colors.textSecondary.copy(alpha = 0.5f),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    confirmPassword = ""
                    onDismiss()
                }
            ) {
                Text(
                    text = "Cancel",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

/**
 * Passphrase prompt dialog shown when importing an encrypted `.vjbackup.enc` archive.
 * Supports inline wrong-password retry and decrypting progress without dismissing.
 */
@Composable
fun BackupImportPasswordDialog(
    isSubmitting: Boolean,
    errorMessage: String?,
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val canSubmit = password.isNotEmpty() && !isSubmitting

    val submit = {
        if (canSubmit) {
            val chars = password.toCharArray()
            password = ""
            onConfirm(chars)
        }
    }

    AppAlertDialog(
        onDismissRequest = {
            if (!isSubmitting) {
                password = ""
                onDismiss()
            }
        },
        title = {
            Text(
                text = "Restore Encrypted Backup",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the password used when this backup was created. Restoring will replace all current Voice Journal data on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Backup password") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        { Text(msg, color = colors.error) }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        TextButton(
                            onClick = { showPassword = !showPassword },
                            enabled = !isSubmitting
                        ) {
                            Text(
                                text = if (showPassword) "Hide" else "Show",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isSubmitting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Decrypting backup…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = submit,
                enabled = canSubmit
            ) {
                Text(
                    text = "Decrypt & Restore",
                    color = if (canSubmit) MaterialTheme.colorScheme.error else colors.textSecondary.copy(alpha = 0.5f),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    onDismiss()
                },
                enabled = !isSubmitting
            ) {
                Text(
                    text = "Cancel",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

/**
 * Reusable alert dialog for reporting backup and restore results (success / failure).
 */
@Composable
fun BackupResultAlertDialog(
    dialogInfo: BackupResultDialog,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = dialogInfo.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = dialogInfo.message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "OK",
                    color = colors.primary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

/**
 * Reusable progress overlay dialog while a restore operation is underway.
 */
@Composable
fun BackupRestoreProgressDialog(
    progressText: String?
) {
    val colors = AppTheme.colors
    AppAlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                text = "Restoring Backup",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.SpaceXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    modifier = Modifier.size(IconSize.IconXl)
                )
                Text(
                    text = progressText ?: "Restoring data…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        },
        confirmButton = {}
    )
}
