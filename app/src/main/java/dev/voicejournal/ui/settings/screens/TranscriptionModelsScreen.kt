package dev.voicejournal.ui.settings.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.WhisperLanguage
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.settings.components.settingHighlight

/**
 * Settings screen for managing on-device speech-to-text models and transcription language.
 */
@Composable
fun TranscriptionModelsScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var modelPendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var variantPendingDeleteCode by rememberSaveable { mutableStateOf<String?>(null) }
    var showIndicVariantSheet by rememberSaveable { mutableStateOf(false) }
    var showLanguagePickerDialog by rememberSaveable { mutableStateOf(false) }

    val selectedLanguage = remember(uiState.transcriptionLanguageCode) {
        WhisperLanguage.fromCode(uiState.transcriptionLanguageCode)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Local Speech-to-Text Model Section
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .settingHighlight(uiState.highlightedSettingKey == "whisper_model")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(colors.secondaryBackground, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Speech-to-Text Model",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                !uiState.isSpeechToTextEnabled -> "Offline transcription disabled"
                                uiState.selectedModelSpec == SttModelSpec.WHISPER_SMALL ->
                                    "${uiState.selectedModelSpec.displayName} · ${selectedLanguage.displayName}"
                                uiState.selectedModelSpec == SttModelSpec.INDIC_CONFORMER ->
                                    "${uiState.selectedModelSpec.displayName} · ${uiState.selectedIndicVariant.displayName}"
                                else -> uiState.selectedModelSpec.displayName
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Switch(
                        checked = uiState.isSpeechToTextEnabled,
                        onCheckedChange = { viewModel.setSpeechToTextEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surfaceVariant
                        )
                    )
                }

                if (uiState.isSpeechToTextEnabled) {
                    Spacer(modifier = Modifier.height(Spacing.SpaceMd))

                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)) {
                        SttModelSpec.entries.forEach { spec ->
                            val isSelected = spec == uiState.selectedModelSpec
                            val isIndic = spec == SttModelSpec.INDIC_CONFORMER
                            val activeIndicVariant = uiState.selectedIndicVariant
                            val isDownloaded = if (isIndic) {
                                activeIndicVariant in uiState.downloadedIndicVariants
                            } else {
                                spec in uiState.downloadedModels
                            }
                            val isDownloading = if (isIndic) {
                                uiState.downloadingModelSpec == SttModelSpec.INDIC_CONFORMER &&
                                    (uiState.downloadingIndicVariant == null || uiState.downloadingIndicVariant == activeIndicVariant)
                            } else {
                                uiState.downloadingModelSpec == spec
                            }
                            val isAnotherDownloading = (uiState.downloadingModelSpec != null || uiState.downloadingIndicVariant != null) && !isDownloading
                            val isError = uiState.downloadErrorModelSpec == spec

                            SttModelOptionCard(
                                spec = spec,
                                isSelected = isSelected,
                                isDownloaded = isDownloaded,
                                isDownloading = isDownloading,
                                isAnotherDownloading = isAnotherDownloading,
                                downloadProgress = if (isDownloading) uiState.downloadProgress ?: 0f else 0f,
                                isError = isError,
                                selectedIndicVariant = if (isIndic) activeIndicVariant else null,
                                downloadedIndicVariants = if (isIndic) uiState.downloadedIndicVariants else emptySet(),
                                downloadingIndicVariant = if (isIndic) uiState.downloadingIndicVariant else null,
                                onOpenIndicVariantPicker = { showIndicVariantSheet = true },
                                onSelectIndicVariant = { variant ->
                                    viewModel.selectIndicVariant(variant)
                                    viewModel.selectWhisperModel(SttModelSpec.INDIC_CONFORMER)
                                },
                                onSelect = { viewModel.selectWhisperModel(spec) },
                                onDownload = {
                                    if (isIndic) {
                                        viewModel.downloadIndicVariant(activeIndicVariant)
                                    } else {
                                        viewModel.downloadWhisperModel(spec)
                                    }
                                },
                                onCancelDownload = { viewModel.cancelModelDownload() },
                                onDelete = {
                                    if (isIndic) {
                                        variantPendingDeleteCode = activeIndicVariant.code
                                    } else {
                                        modelPendingDeleteId = spec.id
                                    }
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Spacing.SpaceMd))

                    Text(
                        text = "Parakeet Ultra (English & 24 EU), IndicConformer (22 Indian languages), Oriserve Hinglish (Romanized), and SenseVoiceSmall (zh/en/ja/ko/yue) auto-detect or transcribe directly with no language setup needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // Transcription Language Selector Card (only applicable to Whisper Small)
        if (uiState.selectedModelSpec == SttModelSpec.WHISPER_SMALL) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .settingHighlight(uiState.highlightedSettingKey == "transcription_language")
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showLanguagePickerDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(colors.secondaryBackground, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transcription Language",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val langLabel = if (!selectedLanguage.nativeName.isNullOrBlank() &&
                            selectedLanguage.nativeName != selectedLanguage.displayName
                        ) {
                            "${selectedLanguage.displayName} (${selectedLanguage.nativeName})"
                        } else {
                            selectedLanguage.displayName
                        }
                        Text(
                            text = if (uiState.isSpeechToTextEnabled) {
                                langLabel
                            } else {
                                "$langLabel · Speech-to-text disabled"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Choose transcription language",
                        tint = colors.textSecondary
                    )
                }
            }
        }
    }

    SttModelSpec.fromId(modelPendingDeleteId)?.let { specToDelete ->
        AppAlertDialog(
            onDismissRequest = { modelPendingDeleteId = null },
            title = {
                Text(
                    text = "Delete ${specToDelete.displayName}?",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This will remove ${specToDelete.displayName} (${formatModelSizeMb(specToDelete.sizeBytes)}) from your device. You will need an internet connection to download it again for offline transcription.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        modelPendingDeleteId = null
                        viewModel.deleteWhisperModel(specToDelete)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onPrimary
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { modelPendingDeleteId = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    variantPendingDeleteCode?.let { code ->
        val variantToDelete = IndicConformerVariant.fromCode(code)
        val variantSizeBytes = variantToDelete.modelFileSpec.expectedSizeBytes +
            IndicConformerVariant.TOKENS_FILE_SPEC.expectedSizeBytes
        AppAlertDialog(
            onDismissRequest = { variantPendingDeleteCode = null },
            title = {
                Text(
                    text = "Delete IndicConformer — ${variantToDelete.displayName}?",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This will remove IndicConformer (${variantToDelete.displayName}, ${formatModelSizeMb(variantSizeBytes)}) from your device. You will need an internet connection to download it again for offline transcription.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        variantPendingDeleteCode = null
                        viewModel.deleteIndicVariant(variantToDelete)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onPrimary
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { variantPendingDeleteCode = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showIndicVariantSheet) {
        IndicVariantPickerBottomSheet(
            selectedVariant = uiState.selectedIndicVariant,
            downloadedVariants = uiState.downloadedIndicVariants,
            downloadingVariant = uiState.downloadingIndicVariant,
            isAnyDownloading = uiState.downloadingModelSpec != null || uiState.downloadingIndicVariant != null,
            onSelectVariant = { variant ->
                viewModel.selectIndicVariant(variant)
                viewModel.selectWhisperModel(SttModelSpec.INDIC_CONFORMER)
                showIndicVariantSheet = false
            },
            onDownloadVariant = { variant ->
                viewModel.downloadIndicVariant(variant)
                showIndicVariantSheet = false
            },
            onDeleteVariant = { variant ->
                showIndicVariantSheet = false
                variantPendingDeleteCode = variant.code
            },
            onDismiss = { showIndicVariantSheet = false }
        )
    }

    if (showLanguagePickerDialog) {
        WhisperLanguagePickerDialog(
            selectedLanguageCode = uiState.transcriptionLanguageCode,
            onLanguageSelected = { code ->
                viewModel.setTranscriptionLanguage(code)
                showLanguagePickerDialog = false
            },
            onDismiss = { showLanguagePickerDialog = false }
        )
    }
}

private fun formatModelSizeMb(sizeBytes: Long): String =
    "~${(sizeBytes + 500_000L) / 1_000_000L} MB"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SttModelOptionCard(
    spec: SttModelSpec,
    isSelected: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isAnotherDownloading: Boolean,
    downloadProgress: Float,
    isError: Boolean,
    selectedIndicVariant: IndicConformerVariant? = null,
    downloadedIndicVariants: Set<IndicConformerVariant> = emptySet(),
    downloadingIndicVariant: IndicConformerVariant? = null,
    onOpenIndicVariantPicker: () -> Unit = {},
    onSelectIndicVariant: (IndicConformerVariant) -> Unit = {},
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    val sizeBytes = if (spec == SttModelSpec.INDIC_CONFORMER && selectedIndicVariant != null) {
        selectedIndicVariant.modelFileSpec.expectedSizeBytes + IndicConformerVariant.TOKENS_FILE_SPEC.expectedSizeBytes
    } else {
        spec.sizeBytes
    }
    val sizeLabel = formatModelSizeMb(sizeBytes)
    val badgeLabel = when (spec) {
        SttModelSpec.PARAKEET_ULTRA -> "Fast • English & 24 EU"
        SttModelSpec.INDIC_CONFORMER -> "Fast • 22 Indian Langs"
        SttModelSpec.HINGLISH_SWIFT -> "Fast • Romanized Hinglish"
        SttModelSpec.SENSE_VOICE -> "Ultra-Fast • Asian & English"
        SttModelSpec.WHISPER_SMALL -> "Global • 99 Languages"
    }
    val description = spec.subtitle

    Surface(
        shape = RoundedCornerShape(Radius.RadiusMd),
        color = if (isSelected) colors.primaryContainer.copy(alpha = 0.35f) else colors.secondaryBackground,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.RadiusMd))
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = onSelect,
                    colors = RadioButtonDefaults.colors(
                        selectedColor = colors.primary,
                        unselectedColor = colors.textSecondary
                    ),
                    modifier = Modifier.size(20.dp)
                )

                Spacer(modifier = Modifier.width(Spacing.SpaceXs))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                    ) {
                        Text(
                            text = spec.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = sizeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                    Surface(
                        color = colors.primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(Radius.RadiusPill)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = Spacing.SpaceXs, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (spec == SttModelSpec.INDIC_CONFORMER && selectedIndicVariant != null) {
                Surface(
                    shape = RoundedCornerShape(Radius.RadiusSm),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.RadiusSm))
                        .clickable(onClick = onOpenIndicVariantPicker)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.SpaceMd, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Language: ${selectedIndicVariant.displayName} (${selectedIndicVariant.code})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Choose IndicConformer language",
                            tint = colors.textSecondary
                        )
                    }
                }

                if (downloadedIndicVariants.isNotEmpty()) {
                    val sortedDownloaded = remember(downloadedIndicVariants) {
                        downloadedIndicVariants.sortedBy { it.displayName }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                    ) {
                        sortedDownloaded.forEach { variant ->
                            val isActiveVariant = variant == selectedIndicVariant
                            FilterChip(
                                selected = isActiveVariant,
                                onClick = { onSelectIndicVariant(variant) },
                                label = {
                                    Text(
                                        text = "${variant.displayName} (${variant.code})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                leadingIcon = if (isActiveVariant) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                if (downloadingIndicVariant != null && downloadingIndicVariant != selectedIndicVariant) {
                    Text(
                        text = "Downloading ${downloadingIndicVariant.displayName} (${downloadingIndicVariant.code})...",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary
                    )
                }
            }

            when {
                isDownloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Downloading... ${(downloadProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            TextButton(onClick = onCancelDownload) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                isDownloaded -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                            Text(
                                text = "Ready ($sizeLabel)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        TextButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete ${spec.displayName}",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                isError -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                            Text(
                                text = "Download failed",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error
                            )
                        }

                        TextButton(
                            onClick = onDownload,
                            enabled = !isAnotherDownloading
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                else -> {
                    if (isSelected) {
                        AppPrimaryButton(
                            onClick = onDownload,
                            enabled = !isAnotherDownloading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                            Text(
                                text = "Download ($sizeLabel)",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        AppSecondaryOutlinedButton(
                            onClick = onDownload,
                            enabled = !isAnotherDownloading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                            Text(
                                text = "Download ($sizeLabel)",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WhisperLanguagePickerDialog(
    selectedLanguageCode: String,
    onLanguageSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val filteredLanguages = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            WhisperLanguage.ALL
        } else {
            WhisperLanguage.ALL.filter { lang ->
                lang.displayName.lowercase().contains(q) ||
                    (lang.nativeName?.lowercase()?.contains(q) == true) ||
                    lang.code.lowercase().contains(q)
            }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Transcription Language",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search 99 languages...",
                            color = colors.textSecondary
                        )
                    },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (filteredLanguages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching languages",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredLanguages, key = { it.code }) { language ->
                            val isSelected = language.code.equals(selectedLanguageCode, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.RadiusSm))
                                    .background(
                                        if (isSelected) colors.primaryContainer.copy(alpha = 0.4f)
                                        else colors.secondaryBackground.copy(alpha = 0.4f)
                                    )
                                    .clickable { onLanguageSelected(language.code) }
                                    .padding(horizontal = Spacing.SpaceMd, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = language.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) colors.primary else colors.textPrimary,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (!language.nativeName.isNullOrBlank() &&
                                        language.nativeName != language.displayName
                                    ) {
                                        Text(
                                            text = language.nativeName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }

                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IndicVariantPickerBottomSheet(
    selectedVariant: IndicConformerVariant,
    downloadedVariants: Set<IndicConformerVariant>,
    downloadingVariant: IndicConformerVariant?,
    isAnyDownloading: Boolean,
    onSelectVariant: (IndicConformerVariant) -> Unit,
    onDownloadVariant: (IndicConformerVariant) -> Unit,
    onDeleteVariant: (IndicConformerVariant) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val filteredVariants = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            IndicConformerVariant.entries
        } else {
            IndicConformerVariant.entries.filter { variant ->
                variant.displayName.lowercase().contains(q) ||
                    variant.nativeName.lowercase().contains(q) ||
                    variant.code.lowercase().contains(q)
            }
        }
    }

    val downloadedList = remember(filteredVariants, downloadedVariants) {
        filteredVariants.filter { it in downloadedVariants }.sortedBy { it.displayName }
    }
    val availableList = remember(filteredVariants, downloadedVariants) {
        filteredVariants.filter { it !in downloadedVariants }.sortedBy { it.displayName }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.SpaceMd)
                .padding(bottom = Spacing.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceSm)
        ) {
            Text(
                text = "IndicConformer Languages (22)",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search 22 Indian languages...",
                        color = colors.textSecondary
                    )
                },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear",
                                tint = colors.textSecondary
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (downloadedList.isEmpty() && availableList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching languages",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (downloadedList.isNotEmpty()) {
                        item(key = "header_downloaded") {
                            Text(
                                text = "Downloaded",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(downloadedList, key = { "dl_${it.code}" }) { variant ->
                            val isActive = variant == selectedVariant
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.RadiusSm))
                                    .background(
                                        if (isActive) colors.primaryContainer.copy(alpha = 0.4f)
                                        else colors.secondaryBackground.copy(alpha = 0.6f)
                                    )
                                    .clickable { onSelectVariant(variant) }
                                    .padding(horizontal = Spacing.SpaceMd, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                                    ) {
                                        Text(
                                            text = "${variant.displayName} (${variant.code})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isActive) colors.primary else colors.textPrimary,
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                        if (isActive) {
                                            Surface(
                                                color = colors.primary.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(Radius.RadiusPill)
                                            ) {
                                                Text(
                                                    text = "Active",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (variant.nativeName.isNotBlank() && variant.nativeName != variant.displayName) {
                                        Text(
                                            text = variant.nativeName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }

                                IconButton(onClick = { onDeleteVariant(variant) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete ${variant.displayName}",
                                        tint = colors.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (availableList.isNotEmpty()) {
                        item(key = "header_available") {
                            Text(
                                text = "Available to Download",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }
                        items(availableList, key = { "avail_${it.code}" }) { variant ->
                            val isVariantDownloading = downloadingVariant == variant
                            val sizeMb = formatModelSizeMb(
                                variant.modelFileSpec.expectedSizeBytes + IndicConformerVariant.TOKENS_FILE_SPEC.expectedSizeBytes
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.RadiusSm))
                                    .background(colors.secondaryBackground.copy(alpha = 0.4f))
                                    .padding(horizontal = Spacing.SpaceMd, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${variant.displayName} (${variant.code})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    val sub = if (variant.nativeName.isNotBlank() && variant.nativeName != variant.displayName) {
                                        "${variant.nativeName} · $sizeMb"
                                    } else {
                                        sizeMb
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }

                                TextButton(
                                    onClick = { onDownloadVariant(variant) },
                                    enabled = !isAnyDownloading
                                ) {
                                    Text(
                                        text = if (isVariantDownloading) "Downloading..." else "Download",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (!isAnyDownloading) colors.primary else colors.textSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
