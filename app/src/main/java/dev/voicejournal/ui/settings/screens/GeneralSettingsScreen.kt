package dev.voicejournal.ui.settings.screens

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.transcription.model.DeviceCapabilityAdvisor
import dev.voicejournal.transcription.model.WhisperLanguage
import dev.voicejournal.transcription.model.WhisperModelSpec
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.settings.components.SettingSegmentedRow
import dev.voicejournal.ui.settings.components.SettingToggleRow
import dev.voicejournal.ui.settings.components.settingHighlight
import dev.voicejournal.ui.theme.AppThemeMode

@Composable
fun GeneralSettingsScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    var modelPendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var lowMemoryDownloadSpecId by rememberSaveable { mutableStateOf<String?>(null) }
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
        // App UI Theme
        val themeSubtitle = when (uiState.appThemeMode) {
            AppThemeMode.SYSTEM -> "System Default Theme"
            AppThemeMode.DARK -> "Sleek Dark Theme"
            AppThemeMode.LIGHT_PREMIUM -> "Warm Premium Journal Light Palette"
        }
        SettingSegmentedRow(
            title = "App UI Theme",
            subtitle = themeSubtitle,
            icon = Icons.Default.Settings,
            options = listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT_PREMIUM, AppThemeMode.DARK),
            selectedOption = uiState.appThemeMode,
            onOptionSelected = { viewModel.setAppThemeMode(it) },
            optionLabel = { mode ->
                when (mode) {
                    AppThemeMode.SYSTEM -> "System"
                    AppThemeMode.LIGHT_PREMIUM -> "Light"
                    AppThemeMode.DARK -> "Dark"
                }
            },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "app_theme")
        )

        // Time Format
        val timeFormatSubtitle = when (uiState.timeFormat) {
            TimeFormat.SYSTEM_DEFAULT -> "System Default"
            TimeFormat.TWELVE_HOUR -> "12-Hour (4:32 PM)"
            TimeFormat.TWENTY_FOUR_HOUR -> "24-Hour (16:32)"
        }
        SettingSegmentedRow(
            title = "Time format",
            subtitle = timeFormatSubtitle,
            icon = Icons.Default.Info,
            options = listOf(TimeFormat.SYSTEM_DEFAULT, TimeFormat.TWELVE_HOUR, TimeFormat.TWENTY_FOUR_HOUR),
            selectedOption = uiState.timeFormat,
            onOptionSelected = { viewModel.setTimeFormat(it) },
            optionLabel = { format ->
                when (format) {
                    TimeFormat.SYSTEM_DEFAULT -> "System"
                    TimeFormat.TWELVE_HOUR -> "12 Hr"
                    TimeFormat.TWENTY_FOUR_HOUR -> "24 Hr"
                }
            },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "time_format")
        )

        // Start of the Week
        val startOfWeekSubtitle = when (uiState.startOfWeek) {
            StartOfWeek.SYSTEM_DEFAULT -> "System Default"
            StartOfWeek.MONDAY -> "Monday"
            StartOfWeek.SUNDAY -> "Sunday"
        }
        SettingSegmentedRow(
            title = "Start of the week",
            subtitle = startOfWeekSubtitle,
            icon = Icons.Default.DateRange,
            options = listOf(StartOfWeek.SYSTEM_DEFAULT, StartOfWeek.MONDAY, StartOfWeek.SUNDAY),
            selectedOption = uiState.startOfWeek,
            onOptionSelected = { viewModel.setStartOfWeek(it) },
            optionLabel = { day ->
                when (day) {
                    StartOfWeek.SYSTEM_DEFAULT -> "System"
                    StartOfWeek.MONDAY -> "Mon"
                    StartOfWeek.SUNDAY -> "Sun"
                }
            },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "start_of_week")
        )

        // Insight Date Range Mode
        val dateRangeSubtitle = when (uiState.insightDateRangeMode) {
            InsightDateRangeMode.LAST_DAYS -> "Last 7 / 30 Days (Rolling window)"
            InsightDateRangeMode.CURRENT_CALENDAR -> "Current Calendar Week / Month"
        }
        SettingSegmentedRow(
            title = "Insight Date Range Mode",
            subtitle = dateRangeSubtitle,
            icon = Icons.Default.DateRange,
            options = listOf(InsightDateRangeMode.LAST_DAYS, InsightDateRangeMode.CURRENT_CALENDAR),
            selectedOption = uiState.insightDateRangeMode,
            onOptionSelected = { viewModel.setInsightDateRangeMode(it) },
            optionLabel = { mode ->
                when (mode) {
                    InsightDateRangeMode.LAST_DAYS -> "7 / 30 Days"
                    InsightDateRangeMode.CURRENT_CALENDAR -> "Month"
                }
            },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "insight_date_range")
        )

        // Rich Text Editor Toggle (3rd position from bottom)
        SettingToggleRow(
            title = "Rich text editor",
            subtitle = "Show rich text formatting toolbar when writing notes",
            icon = Icons.Default.Edit,
            checked = uiState.isMarkdownEnabled,
            onCheckedChange = { viewModel.setMarkdownEnabled(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "is_markdown_enabled")
        )

        // Audio Recording Quality
        val audioSubtitle = when (uiState.audioFormat) {
            AudioFormat.WAV_16KHZ -> "Uncompressed Lossless PCM · ~1.92 MB/min"
            AudioFormat.M4A_AAC_128KBPS -> "Compressed AAC 128kbps · ~0.96 MB/min"
        }
        SettingSegmentedRow(
            title = "Audio Recording Quality",
            subtitle = audioSubtitle,
            icon = Icons.Default.Share,
            options = listOf(AudioFormat.WAV_16KHZ, AudioFormat.M4A_AAC_128KBPS),
            selectedOption = uiState.audioFormat,
            onOptionSelected = { viewModel.setAudioFormat(it) },
            optionLabel = { format ->
                when (format) {
                    AudioFormat.WAV_16KHZ -> "WAV"
                    AudioFormat.M4A_AAC_128KBPS -> "M4A"
                }
            },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "audio_format")
        )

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
                            text = if (uiState.isSpeechToTextEnabled) {
                                "${uiState.selectedModelSpec.displayName} · ${selectedLanguage.displayName}"
                            } else {
                                "Offline transcription disabled"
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
                        WhisperModelSpec.entries.forEach { spec ->
                            val isSelected = spec == uiState.selectedModelSpec
                            val isRecommended = spec == uiState.recommendedModelSpec
                            val isDownloaded = spec in uiState.downloadedModels
                            val isDownloading = uiState.downloadingModelSpec == spec
                            val isAnotherDownloading = uiState.downloadingModelSpec != null && !isDownloading
                            val isError = uiState.downloadErrorModelSpec == spec
                            val isLowMemory = DeviceCapabilityAdvisor.isLowMemoryWarning(context, spec)

                            WhisperModelOptionCard(
                                spec = spec,
                                isSelected = isSelected,
                                isRecommended = isRecommended,
                                isDownloaded = isDownloaded,
                                isDownloading = isDownloading,
                                isAnotherDownloading = isAnotherDownloading,
                                downloadProgress = if (isDownloading) uiState.downloadProgress ?: 0f else 0f,
                                isError = isError,
                                isLowMemory = isLowMemory,
                                onSelect = { viewModel.selectWhisperModel(spec) },
                                onDownload = {
                                    if (isLowMemory) {
                                        lowMemoryDownloadSpecId = spec.id
                                    } else {
                                        viewModel.downloadWhisperModel(spec)
                                    }
                                },
                                onCancelDownload = { viewModel.cancelModelDownload() },
                                onDelete = { modelPendingDeleteId = spec.id }
                            )
                        }
                    }
                }
            }
        }

        // Transcription Language Selector Card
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

    WhisperModelSpec.fromId(modelPendingDeleteId)?.let { specToDelete ->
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

    WhisperModelSpec.fromId(lowMemoryDownloadSpecId)?.let { riskySpec ->
        AppAlertDialog(
            onDismissRequest = { lowMemoryDownloadSpecId = null },
            title = {
                Text(
                    text = "Low Memory Warning",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "${riskySpec.displayName} (${formatModelSizeMb(riskySpec.sizeBytes)}) is recommended for 6 GB+ RAM 64-bit devices and may run slowly or fail on constrained memory. Whisper Small (Q5) is recommended for this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        lowMemoryDownloadSpecId = null
                        viewModel.downloadWhisperModel(riskySpec)
                    }
                ) {
                    Text("Download Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { lowMemoryDownloadSpecId = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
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

@Composable
private fun WhisperModelOptionCard(
    spec: WhisperModelSpec,
    isSelected: Boolean,
    isRecommended: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isAnotherDownloading: Boolean,
    downloadProgress: Float,
    isError: Boolean,
    isLowMemory: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = AppTheme.colors
    val sizeLabel = formatModelSizeMb(spec.sizeBytes)
    val description = when (spec) {
        WhisperModelSpec.SMALL_Q5_1 -> "Fast & lightweight, works on all devices"
        WhisperModelSpec.LARGE_V3_TURBO_Q5_0 -> "Highest accuracy for Hindi, English & 99 languages"
    }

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

                    if (isRecommended) {
                        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                        Surface(
                            color = colors.primary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(Radius.RadiusPill)
                        ) {
                            Text(
                                text = "Recommended",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = Spacing.SpaceXs, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (isLowMemory && isSelected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = colors.error.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(Radius.RadiusSm)
                        )
                        .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                    Text(
                        text = "Low memory device: may run slowly. Whisper Small (Q5) is safer.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error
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
