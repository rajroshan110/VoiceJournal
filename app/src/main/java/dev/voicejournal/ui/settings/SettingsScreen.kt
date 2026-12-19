package dev.voicejournal.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme

@Composable
fun SettingsScreen(
    navController: NavController,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = AppTheme.colors


    SettingsHomeScreen(
        onBackClick = { navController.popBackStack() },
        viewModel = viewModel,
        uiState = uiState
    )

    // Modal Progress Overlay during Database Wipe
    if (uiState.isWipingData) {
        AppAlertDialog(
            onDismissRequest = {},
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = colors.error, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Wiping Journal Data",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Text(
                    text = "Wiping database and local media files...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {}
        )
    }

    // Set Custom PIN Dialog
    if (uiState.showPinSetupDialog) {
        val pinLength = dev.voicejournal.data.local.datastore.UserPreferencesManager.CUSTOM_PIN_LENGTH
        // Use remember (not rememberSaveable) so plaintext PIN digits are never written to saved instance state.
        var pinInput by remember { mutableStateOf("") }
        var confirmInput by remember { mutableStateOf("") }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        AppAlertDialog(
            onDismissRequest = { viewModel.dismissPinSetupDialog() },
            title = {
                Text(
                    text = "Set Custom PIN",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Enter a $pinLength-digit security PIN for locking your journal.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            if (it.length <= pinLength && it.all { char -> char.isDigit() }) {
                                pinInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Enter $pinLength-digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            autoCorrectEnabled = false
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = {
                            if (it.length <= pinLength && it.all { char -> char.isDigit() }) {
                                confirmInput = it
                                errorMessage = null
                            }
                        },
                        label = { Text("Confirm $pinLength-digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            autoCorrectEnabled = false
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    }
                }
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        if (pinInput.length < pinLength) {
                            errorMessage = "PIN must be $pinLength digits"
                        } else if (pinInput != confirmInput) {
                            errorMessage = "PINs do not match"
                        } else {
                            viewModel.saveCustomPin(pinInput)
                        }
                    }
                ) {
                    Text("Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPinSetupDialog() }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Two-Step Explicit Text Confirmation Dialog ("DELETE") for Delete All Journals
    if (uiState.showDeleteConfirmationDialog) {
        var inputCode by rememberSaveable { mutableStateOf("") }
        val isConfirmEnabled = inputCode.trim() == "DELETE"

        AppAlertDialog(
            onDismissRequest = { viewModel.dismissDeleteConfirmation() },
            title = {
                Text(
                    text = "Delete All Journal Entries?",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = colors.error,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "This action will permanently erase all journal entries, tags, cross-references, and local audio recordings from storage.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Type \"DELETE\" below to confirm:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = inputCode,
                        onValueChange = { inputCode = it },
                        singleLine = true,
                        placeholder = { Text("DELETE", color = colors.textSecondary.copy(alpha = 0.5f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.error,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = { viewModel.confirmDeleteAllJournals() },
                    enabled = isConfirmEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.error.copy(alpha = 0.3f),
                        disabledContentColor = colors.onPrimary.copy(alpha = 0.5f)
                    )
                ) {
                    Text("Permanently Wipe All Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDeleteConfirmation() }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
