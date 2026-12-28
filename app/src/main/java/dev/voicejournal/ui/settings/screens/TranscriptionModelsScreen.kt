package dev.voicejournal.ui.settings.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.settings.components.settingHighlight

/**
 * Settings screen for managing on-device speech-to-text models.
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
    var expandedModelId by rememberSaveable { mutableStateOf<String?>(null) }

    val installedSpecs = remember(uiState.downloadedModels, uiState.downloadedIndicVariants) {
        SttModelSpec.entries.filter { spec ->
            if (spec == SttModelSpec.INDIC_CONFORMER) {
                uiState.downloadedIndicVariants.isNotEmpty()
            } else {
                spec in uiState.downloadedModels
            }
        }
    }
    val availableSpecs = remember(installedSpecs) {
        val installedSet = installedSpecs.toSet()
        SttModelSpec.entries.filterNot { it in installedSet }
    }
    val installedTotalBytes = remember(uiState.downloadedModels, uiState.downloadedIndicVariants) {
        computeInstalledModelsSizeBytes(uiState.downloadedModels, uiState.downloadedIndicVariants)
    }

    val isSelectedReady = if (uiState.selectedModelSpec == SttModelSpec.INDIC_CONFORMER) {
        uiState.selectedIndicVariant in uiState.downloadedIndicVariants
    } else {
        uiState.selectedModelSpec in uiState.downloadedModels
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Spacing.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)
    ) {
        // Master Toggle Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .settingHighlight(uiState.highlightedSettingKey == "stt_model")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.SpaceLg)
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
                    val selectedMeta = sttModelUiMeta(uiState.selectedModelSpec)
                    Text(
                        text = when {
                            !uiState.isSpeechToTextEnabled -> "Offline transcription disabled"
                            uiState.selectedModelSpec == SttModelSpec.INDIC_CONFORMER && isSelectedReady ->
                                "Active · ${selectedMeta.shortTitle} (${uiState.selectedIndicVariant.displayName})"
                            isSelectedReady -> "Active · ${selectedMeta.shortTitle}"
                            else -> "${selectedMeta.shortTitle} (not downloaded)"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(Spacing.SpaceXs))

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
        }

        AnimatedVisibility(
            visible = !uiState.isSpeechToTextEnabled,
            enter = expandVertically(tween(MotionSpecs.DurationFast, easing = MotionSpecs.EasingStandard)) +
                fadeIn(tween(MotionSpecs.DurationFast)),
            exit = shrinkVertically(tween(MotionSpecs.DurationFast, easing = MotionSpecs.EasingExit)) +
                fadeOut(tween(MotionSpecs.DurationInstant))
        ) {
            Text(
                text = "Your voice recordings are still saved privately on your device without automatic transcription.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = Spacing.SpaceX2s)
            )
        }

        AnimatedVisibility(
            visible = uiState.isSpeechToTextEnabled,
            enter = expandVertically(tween(MotionSpecs.DurationFast, easing = MotionSpecs.EasingStandard)) +
                fadeIn(tween(MotionSpecs.DurationFast)),
            exit = shrinkVertically(tween(MotionSpecs.DurationFast, easing = MotionSpecs.EasingExit)) +
                fadeOut(tween(MotionSpecs.DurationInstant))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)) {
                // Installed Section
                ModelSection(
                    title = "Installed",
                    trailingLabel = if (installedTotalBytes > 0L) formatModelSize(installedTotalBytes) else null
                ) {
                    if (installedSpecs.isEmpty()) {
                        Text(
                            text = "No models downloaded yet. Expand a model below to download it for offline use.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceLg)
                        )
                    } else {
                        installedSpecs.forEachIndexed { index, spec ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = colors.border.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(start = 52.dp, end = Spacing.SpaceLg)
                                )
                            }
                            ModelRowEntry(
                                spec = spec,
                                isExpanded = expandedModelId == spec.id,
                                onToggleExpand = {
                                    expandedModelId = if (expandedModelId == spec.id) null else spec.id
                                },
                                uiState = uiState,
                                onOpenIndicVariantPicker = { showIndicVariantSheet = true },
                                onSelectIndicVariant = { variant ->
                                    viewModel.selectIndicVariant(variant)
                                    viewModel.selectSttModel(SttModelSpec.INDIC_CONFORMER)
                                },
                                onSelect = { viewModel.selectSttModel(spec) },
                                onDownload = {
                                    if (spec == SttModelSpec.INDIC_CONFORMER) {
                                        viewModel.downloadIndicVariant(uiState.selectedIndicVariant)
                                    } else {
                                        viewModel.downloadSttModel(spec)
                                    }
                                },
                                onCancelDownload = { viewModel.cancelModelDownload() },
                                onDelete = {
                                    if (spec == SttModelSpec.INDIC_CONFORMER) {
                                        variantPendingDeleteCode = uiState.selectedIndicVariant.code
                                    } else {
                                        modelPendingDeleteId = spec.id
                                    }
                                }
                            )
                        }
                    }
                }

                // Available to Download Section
                if (availableSpecs.isNotEmpty()) {
                    ModelSection(title = "Available to download") {
                        availableSpecs.forEachIndexed { index, spec ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = colors.border.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(start = 52.dp, end = Spacing.SpaceLg)
                                )
                            }
                            ModelRowEntry(
                                spec = spec,
                                isExpanded = expandedModelId == spec.id,
                                onToggleExpand = {
                                    expandedModelId = if (expandedModelId == spec.id) null else spec.id
                                },
                                uiState = uiState,
                                onOpenIndicVariantPicker = { showIndicVariantSheet = true },
                                onSelectIndicVariant = { variant ->
                                    viewModel.selectIndicVariant(variant)
                                    viewModel.selectSttModel(SttModelSpec.INDIC_CONFORMER)
                                },
                                onSelect = { viewModel.selectSttModel(spec) },
                                onDownload = {
                                    if (spec == SttModelSpec.INDIC_CONFORMER) {
                                        viewModel.downloadIndicVariant(uiState.selectedIndicVariant)
                                    } else {
                                        viewModel.downloadSttModel(spec)
                                    }
                                },
                                onCancelDownload = { viewModel.cancelModelDownload() },
                                onDelete = {
                                    if (spec == SttModelSpec.INDIC_CONFORMER) {
                                        variantPendingDeleteCode = uiState.selectedIndicVariant.code
                                    } else {
                                        modelPendingDeleteId = spec.id
                                    }
                                }
                            )
                        }
                    }
                }

                Text(
                    text = "All models run offline on your device. Download once and remove anytime to free up space.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = Spacing.SpaceX2s)
                )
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
                    text = "This will remove ${specToDelete.displayName} (${formatModelSize(specToDelete.sizeBytes)}) from your device. You will need an internet connection to download it again for offline transcription.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        modelPendingDeleteId = null
                        viewModel.deleteSttModel(specToDelete)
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
        val variantSizeBytes = computeIndicVariantSizeBytes(
            variant = variantToDelete,
            downloadedIndicVariants = uiState.downloadedIndicVariants,
            isDeleteAction = true
        )
        val removesSharedPunctuation = uiState.downloadedIndicVariants.size == 1 &&
            variantToDelete in uiState.downloadedIndicVariants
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
                val punctNote = if (removesSharedPunctuation) " and shared neural punctuation" else ""
                Text(
                    text = "This will remove IndicConformer (${variantToDelete.displayName}$punctNote, ${formatModelSize(variantSizeBytes)}) from your device. You will need an internet connection to download it again for offline transcription.",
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

    if (uiState.pendingInternetDownloadSpec != null || uiState.pendingInternetDownloadIndicVariant != null) {
        val pendingIndic = uiState.pendingInternetDownloadIndicVariant
        val pendingSpec = uiState.pendingInternetDownloadSpec
        val targetLabel = when {
            pendingIndic != null -> "IndicConformer — ${pendingIndic.displayName}"
            pendingSpec != null -> pendingSpec.displayName
            else -> "transcription model"
        }
        AppAlertDialog(
            onDismissRequest = { viewModel.dismissInternetRequiredPrompt() },
            title = {
                Text(
                    text = "Internet Access Is Off",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Internet Access is turned off in Privacy & Security. Enable it to download $targetLabel for offline transcription?",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.enableInternetAndResumeDownload() }) {
                    Text(
                        text = "Enable & Download",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissInternetRequiredPrompt() }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    if (showIndicVariantSheet) {
        IndicVariantPickerBottomSheet(
            selectedVariant = uiState.selectedIndicVariant,
            downloadedVariants = uiState.downloadedIndicVariants,
            downloadingVariant = uiState.downloadingIndicVariant,
            downloadProgress = uiState.downloadProgress,
            isAnyDownloading = uiState.downloadingModelSpec != null || uiState.downloadingIndicVariant != null,
            onSelectVariant = { variant ->
                viewModel.selectIndicVariant(variant)
                viewModel.selectSttModel(SttModelSpec.INDIC_CONFORMER)
                showIndicVariantSheet = false
            },
            onDownloadVariant = { variant ->
                viewModel.downloadIndicVariant(variant)
            },
            onCancelDownload = { viewModel.cancelModelDownload() },
            onDeleteVariant = { variant ->
                showIndicVariantSheet = false
                variantPendingDeleteCode = variant.code
            },
            onDismiss = { showIndicVariantSheet = false }
        )
    }
}

internal fun formatModelSize(sizeBytes: Long): String {
    val roundedMb = (sizeBytes + 500_000L) / 1_000_000L
    return if (roundedMb >= 1_000L) {
        val gbTenths = (sizeBytes + 50_000_000L) / 100_000_000L
        "~${gbTenths / 10}.${gbTenths % 10} GB"
    } else {
        "~$roundedMb MB"
    }
}

/**
 * Returns the accurate download or freed size for an IndicConformer variant.
 * Shared tokens and neural punctuation weights are counted only for the first
 * downloaded variant (or when deleting the last remaining variant).
 */
internal fun computeIndicVariantSizeBytes(
    variant: IndicConformerVariant,
    downloadedIndicVariants: Set<IndicConformerVariant>,
    isDeleteAction: Boolean = false
): Long {
    val includesSharedAssets = if (isDeleteAction) {
        downloadedIndicVariants.size == 1 && variant in downloadedIndicVariants
    } else {
        downloadedIndicVariants.isEmpty() ||
            (downloadedIndicVariants.size == 1 && variant in downloadedIndicVariants)
    }
    return if (includesSharedAssets) variant.totalSizeBytes else variant.modelFileSpec.expectedSizeBytes
}

private data class SttModelUiMeta(
    val shortTitle: String,
    val scopeSummary: String,
    val speedTag: String,
    val featureTag: String
)

private fun sttModelUiMeta(spec: SttModelSpec): SttModelUiMeta = when (spec) {
    SttModelSpec.PARAKEET_ULTRA -> SttModelUiMeta(
        shortTitle = "Parakeet Ultra",
        scopeSummary = "English & 24 EU",
        speedTag = "Fast",
        featureTag = "Native punctuation"
    )
    SttModelSpec.INDIC_CONFORMER -> SttModelUiMeta(
        shortTitle = "IndicConformer",
        scopeSummary = "22 Indian langs",
        speedTag = "Fast",
        featureTag = "Shared neural punctuation"
    )
    SttModelSpec.HINGLISH_SWIFT -> SttModelUiMeta(
        shortTitle = "Oriserve Hinglish",
        scopeSummary = "Romanized Hinglish",
        speedTag = "Fast",
        featureTag = "Code-switched + punctuation"
    )
    SttModelSpec.SENSE_VOICE -> SttModelUiMeta(
        shortTitle = "SenseVoiceSmall",
        scopeSummary = "zh, en, ja, ko, yue",
        speedTag = "Ultra-fast",
        featureTag = "Punctuation & ITN"
    )
}

/**
 * Computes total on-device size for installed models while counting IndicConformer's
 * shared tokens and neural punctuation weights only once across downloaded variants.
 */
internal fun computeInstalledModelsSizeBytes(
    downloadedModels: Set<SttModelSpec>,
    downloadedIndicVariants: Set<IndicConformerVariant>
): Long {
    val nonIndicBytes = downloadedModels
        .asSequence()
        .filter { it != SttModelSpec.INDIC_CONFORMER }
        .sumOf { it.sizeBytes }

    val indicBytes = if (downloadedIndicVariants.isEmpty()) {
        0L
    } else {
        val variantWeightsBytes = downloadedIndicVariants.sumOf { it.modelFileSpec.expectedSizeBytes }
        val sharedTokensBytes = IndicConformerVariant.TOKENS_FILE_SPEC.expectedSizeBytes
        val sharedPunctBytes = IndicConformerVariant.PUNCT_FILE_SPECS.sumOf { it.expectedSizeBytes }
        variantWeightsBytes + sharedTokensBytes + sharedPunctBytes
    }

    return nonIndicBytes + indicBytes
}

@Composable
private fun ModelSection(
    title: String,
    trailingLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.SpaceX2s),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingLabel != null) {
                Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                Text(
                    text = trailingLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun ModelRowEntry(
    spec: SttModelSpec,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    uiState: SettingsUiState,
    onOpenIndicVariantPicker: () -> Unit,
    onSelectIndicVariant: (IndicConformerVariant) -> Unit,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val isIndic = spec == SttModelSpec.INDIC_CONFORMER
    val activeIndicVariant = uiState.selectedIndicVariant
    val isSelected = spec == uiState.selectedModelSpec
    val isDownloaded = if (isIndic) {
        activeIndicVariant in uiState.downloadedIndicVariants
    } else {
        spec in uiState.downloadedModels
    }
    val isInstalled = if (isIndic) {
        uiState.downloadedIndicVariants.isNotEmpty()
    } else {
        isDownloaded
    }
    val isDownloading = if (isIndic) {
        uiState.downloadingModelSpec == SttModelSpec.INDIC_CONFORMER &&
            (uiState.downloadingIndicVariant == null || uiState.downloadingIndicVariant == activeIndicVariant)
    } else {
        uiState.downloadingModelSpec == spec
    }
    val isAnyDownloadingOnThisRow = isDownloading ||
        (isIndic && uiState.downloadingIndicVariant != null)
    val isAnotherDownloading = (uiState.downloadingModelSpec != null || uiState.downloadingIndicVariant != null) &&
        !isAnyDownloadingOnThisRow
    val isError = uiState.downloadErrorModelSpec == spec
    val progress = if (isAnyDownloadingOnThisRow) {
        (uiState.downloadProgress ?: 0f).coerceIn(0f, 1f)
    } else {
        0f
    }

    ExpandableSttModelRow(
        spec = spec,
        isExpanded = isExpanded,
        isSelected = isSelected,
        isDownloaded = isDownloaded,
        isInstalled = isInstalled,
        isDownloading = isDownloading,
        isAnyDownloadingOnThisRow = isAnyDownloadingOnThisRow,
        isAnotherDownloading = isAnotherDownloading,
        downloadProgress = progress,
        isError = isError,
        errorMessage = if (isError) uiState.downloadErrorMessage else null,
        selectedIndicVariant = if (isIndic) activeIndicVariant else null,
        downloadedIndicVariants = if (isIndic) uiState.downloadedIndicVariants else emptySet(),
        downloadingIndicVariant = if (isIndic) uiState.downloadingIndicVariant else null,
        onToggleExpand = onToggleExpand,
        onOpenIndicVariantPicker = onOpenIndicVariantPicker,
        onSelectIndicVariant = onSelectIndicVariant,
        onSelect = onSelect,
        onDownload = onDownload,
        onCancelDownload = onCancelDownload,
        onDelete = onDelete
    )
}

@Composable
private fun ModelMetaPill(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(Radius.RadiusPill),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandableSttModelRow(
    spec: SttModelSpec,
    isExpanded: Boolean,
    isSelected: Boolean,
    isDownloaded: Boolean,
    isInstalled: Boolean,
    isDownloading: Boolean,
    isAnyDownloadingOnThisRow: Boolean,
    isAnotherDownloading: Boolean,
    downloadProgress: Float,
    isError: Boolean,
    errorMessage: String?,
    selectedIndicVariant: IndicConformerVariant? = null,
    downloadedIndicVariants: Set<IndicConformerVariant> = emptySet(),
    downloadingIndicVariant: IndicConformerVariant? = null,
    onToggleExpand: () -> Unit,
    onOpenIndicVariantPicker: () -> Unit = {},
    onSelectIndicVariant: (IndicConformerVariant) -> Unit = {},
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    val meta = sttModelUiMeta(spec)
    val isActiveAndReady = isSelected && isDownloaded
    val isSecondaryIndicDownloading = spec == SttModelSpec.INDIC_CONFORMER &&
        downloadingIndicVariant != null &&
        downloadingIndicVariant != selectedIndicVariant

    val sizeBytes = if (spec == SttModelSpec.INDIC_CONFORMER && selectedIndicVariant != null) {
        computeIndicVariantSizeBytes(
            variant = selectedIndicVariant,
            downloadedIndicVariants = downloadedIndicVariants
        )
    } else {
        spec.sizeBytes
    }
    val showSharedPunctuationTag = spec != SttModelSpec.INDIC_CONFORMER || downloadedIndicVariants.isEmpty()
    val sizeLabel = formatModelSize(sizeBytes)
    val progressPercent = (downloadProgress * 100).toInt().coerceIn(0, 100)

    val collapsedSubtitle = when {
        isSecondaryIndicDownloading ->
            "Downloading ${downloadingIndicVariant.displayName}… $progressPercent%"
        isDownloading -> "Downloading… $progressPercent%"
        isError -> "Download failed"
        spec == SttModelSpec.INDIC_CONFORMER && downloadedIndicVariants.isNotEmpty() -> {
            val extraCount = downloadedIndicVariants.size - 1
            val activeLabel = if (selectedIndicVariant != null && selectedIndicVariant in downloadedIndicVariants) {
                selectedIndicVariant.displayName
            } else {
                downloadedIndicVariants.minByOrNull { it.displayName }?.displayName ?: meta.scopeSummary
            }
            if (extraCount > 0) "$activeLabel (+$extraCount) · $sizeLabel" else "$activeLabel · $sizeLabel"
        }
        else -> "${meta.scopeSummary} · $sizeLabel"
    }

    val subtitleColor = when {
        isAnyDownloadingOnThisRow -> colors.primary
        isError -> colors.error
        else -> colors.textSecondary
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = MotionSpecs.tweenFast(),
        label = "modelRowChevronRotation"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // Collapsed / Header Row (always >= 68dp tall, pure 2-line anatomy)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .semantics {
                    stateDescription = if (isExpanded) "Expanded" else "Collapsed"
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 68.dp)
                    .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Consistent 24.dp leading status slot so all titles align on one vertical axis
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isAnyDownloadingOnThisRow -> {
                            CircularProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.primary,
                                trackColor = colors.border.copy(alpha = 0.6f)
                            )
                        }
                        isError -> {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Download failed",
                                tint = colors.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        isActiveAndReady -> {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .background(colors.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Active model",
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        isInstalled -> {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .background(colors.primary.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Downloaded",
                                    tint = colors.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .border(1.5.dp, colors.border, CircleShape)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(Spacing.SpaceMd))

                // Title & concise 1-line metadata
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.shortTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = collapsedSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Trailing slot: subtle Active pill (fixed width, zero collision) + rotating chevron
                if (isActiveAndReady) {
                    Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                    Surface(
                        color = colors.primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(Radius.RadiusPill)
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = Spacing.SpaceXs, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Collapse ${meta.shortTitle}" else "Expand ${meta.shortTitle}",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation)
                )
            }

            // Slim bottom edge progress indicator when downloading while collapsed
            if (isAnyDownloadingOnThisRow && !isExpanded) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = colors.primary,
                    trackColor = colors.primary.copy(alpha = 0.14f)
                )
            }
        }

        // Expandable Details Drawer
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(MotionSpecs.DurationFast, easing = MotionSpecs.EasingStandard)) +
                fadeIn(tween(MotionSpecs.DurationFast)),
            exit = shrinkVertically(tween(MotionSpecs.DurationFast, easing = MotionSpecs.EasingExit)) +
                fadeOut(tween(MotionSpecs.DurationInstant))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.secondaryBackground.copy(alpha = 0.45f))
                    .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
            ) {
                // Description
                Text(
                    text = spec.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = colors.textPrimary
                )

                // Quiet capability tags
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                ) {
                    ModelMetaPill(text = meta.speedTag)
                    if (showSharedPunctuationTag) {
                        ModelMetaPill(text = meta.featureTag)
                    }
                    ModelMetaPill(text = sizeLabel)
                }

                // IndicConformer language selector & quick-switch chips
                if (spec == SttModelSpec.INDIC_CONFORMER && selectedIndicVariant != null) {
                    Surface(
                        shape = RoundedCornerShape(Radius.RadiusSm),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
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
                            Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Choose IndicConformer language",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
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

                    if (isSecondaryIndicDownloading) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)) {
                            Text(
                                text = "Downloading ${downloadingIndicVariant.displayName} (${downloadingIndicVariant.code})…",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primary
                            )
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary,
                                trackColor = colors.border.copy(alpha = 0.5f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$progressPercent%",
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
                }

                // Contextual Primary Action Row
                when {
                    isDownloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary,
                                trackColor = colors.border.copy(alpha = 0.5f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading… $progressPercent%",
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
                            if (isSelected) {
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
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Active for offline transcription",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                AppPrimaryButton(
                                    onClick = onSelect,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Use this model",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(Spacing.SpaceXs))

                            TextButton(
                                onClick = onDelete,
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete ${meta.shortTitle}",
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
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = colors.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = errorMessage?.takeIf { it.isNotBlank() }
                                        ?: "Download failed — check connection or storage",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.error
                                )
                            }
                            AppSecondaryOutlinedButton(
                                onClick = onDownload,
                                enabled = !isAnotherDownloading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Retry download",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isAnotherDownloading) {
                                Text(
                                    text = "Another download is in progress",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)) {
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
                                    text = "Download",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isAnotherDownloading) {
                                Text(
                                    text = "Another download is in progress",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IndicVariantPickerBottomSheet(
    selectedVariant: IndicConformerVariant,
    downloadedVariants: Set<IndicConformerVariant>,
    downloadingVariant: IndicConformerVariant?,
    downloadProgress: Float?,
    isAnyDownloading: Boolean,
    onSelectVariant: (IndicConformerVariant) -> Unit,
    onDownloadVariant: (IndicConformerVariant) -> Unit,
    onCancelDownload: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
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
                                    val downloadedSub = buildList {
                                        if (variant.nativeName.isNotBlank() && variant.nativeName != variant.displayName) {
                                            add(variant.nativeName)
                                        }
                                    }.joinToString(" · ")
                                    if (downloadedSub.isNotEmpty()) {
                                        Text(
                                            text = downloadedSub,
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
                            val needsSharedPunctuation = downloadedVariants.isEmpty() && variant.includesNeuralPunctuation
                            val sizeLabel = formatModelSize(
                                computeIndicVariantSizeBytes(
                                    variant = variant,
                                    downloadedIndicVariants = downloadedVariants
                                )
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.RadiusSm))
                                    .background(colors.secondaryBackground.copy(alpha = 0.4f))
                                    .padding(horizontal = Spacing.SpaceMd, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${variant.displayName} (${variant.code})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        val sub = buildList {
                                            if (variant.nativeName.isNotBlank() && variant.nativeName != variant.displayName) {
                                                add(variant.nativeName)
                                            }
                                            add(sizeLabel)
                                            if (needsSharedPunctuation) {
                                                add("Includes shared neural punctuation")
                                            }
                                        }.joinToString(" · ")
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }

                                    if (isVariantDownloading) {
                                        TextButton(onClick = onCancelDownload) {
                                            Text(
                                                text = "Cancel",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.error,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        TextButton(
                                            onClick = { onDownloadVariant(variant) },
                                            enabled = !isAnyDownloading
                                        ) {
                                            Text(
                                                text = "Download",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (!isAnyDownloading) colors.primary else colors.textSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (isVariantDownloading) {
                                    val progress = downloadProgress ?: 0f
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = colors.primary
                                    )
                                    Text(
                                        text = "${(progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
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
