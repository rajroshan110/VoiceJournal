package dev.voicejournal.ui.settings.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.DarkColors
import dev.voicejournal.ui.designsystem.theme.LightPremiumColors
import dev.voicejournal.ui.designsystem.theme.MorningAlabasterColors
import dev.voicejournal.ui.designsystem.theme.NocturneStudioColors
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App UI Theme (Dropdown selector)
        val colors = AppTheme.colors
        val isSystemDark = isSystemInDarkTheme()
        var themeMenuExpanded by rememberSaveable { mutableStateOf(false) }

        fun themeLabel(mode: AppThemeMode): String = when (mode) {
            AppThemeMode.SYSTEM -> "System Default"
            AppThemeMode.LIGHT_PREMIUM -> "Light Paper"
            AppThemeMode.DARK -> "Dark Charcoal"
            AppThemeMode.MORNING_ALABASTER -> "Morning Alabaster"
            AppThemeMode.NOCTURNE_STUDIO -> "Nocturne Studio"
        }

        fun themePalettePreview(mode: AppThemeMode) = when (mode) {
            AppThemeMode.SYSTEM -> if (isSystemDark) DarkColors else LightPremiumColors
            AppThemeMode.LIGHT_PREMIUM -> LightPremiumColors
            AppThemeMode.DARK -> DarkColors
            AppThemeMode.MORNING_ALABASTER -> MorningAlabasterColors
            AppThemeMode.NOCTURNE_STUDIO -> NocturneStudioColors
        }

        val themeSubtitle = when (uiState.appThemeMode) {
            AppThemeMode.SYSTEM -> "System Default · Follows device appearance"
            AppThemeMode.DARK -> "Dark Charcoal · Classic charcoal & olive"
            AppThemeMode.LIGHT_PREMIUM -> "Light Paper · Warm journal cream & oxblood"
            AppThemeMode.NOCTURNE_STUDIO -> "Nocturne Studio · Deep slate & acoustic sage"
            AppThemeMode.MORNING_ALABASTER -> "Morning Alabaster · Crisp alabaster & terracotta"
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .settingHighlight(uiState.highlightedSettingKey == "app_theme")
                    .clickable { themeMenuExpanded = true }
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
                            text = "App UI Theme",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = themeSubtitle,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val activePreview = themePalettePreview(uiState.appThemeMode)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(activePreview.background)
                                .border(1.dp, colors.border, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(activePreview.primary)
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Choose theme",
                            tint = colors.textSecondary
                        )
                    }
                }
            }

            AppDropdownMenu(
                expanded = themeMenuExpanded,
                onDismissRequest = { themeMenuExpanded = false }
            ) {
                listOf(
                    AppThemeMode.SYSTEM,
                    AppThemeMode.LIGHT_PREMIUM,
                    AppThemeMode.DARK,
                    AppThemeMode.MORNING_ALABASTER,
                    AppThemeMode.NOCTURNE_STUDIO
                ).forEach { mode ->
                    val isSelected = mode == uiState.appThemeMode
                    val preview = themePalettePreview(mode)
                    AppDropdownMenuItem(
                        text = themeLabel(mode),
                        isSelected = isSelected,
                        leadingIcon = {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(preview.background)
                                        .border(1.dp, colors.border, CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(preview.primary)
                                )
                            }
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            viewModel.setAppThemeMode(mode)
                            themeMenuExpanded = false
                        }
                    )
                }
            }
        }

        // Journal Feed Layout (Dropdown selector matching App UI Theme)
        var feedStyleMenuExpanded by rememberSaveable { mutableStateOf(false) }

        fun feedStyleLabel(style: JournalFeedStyle): String = when (style) {
            JournalFeedStyle.EDITORIAL -> "Editorial"
            JournalFeedStyle.CLASSIC -> "Classic"
            JournalFeedStyle.COMPACT -> "Compact"
        }

        val feedStyleSubtitle = when (uiState.journalFeedStyle) {
            JournalFeedStyle.EDITORIAL -> "Editorial · Clean open rows with dividers"
            JournalFeedStyle.CLASSIC -> "Classic · Bordered entry cards"
            JournalFeedStyle.COMPACT -> "Compact · Single-line notes with modified age"
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .settingHighlight(uiState.highlightedSettingKey == "journal_feed_style")
                    .clickable { feedStyleMenuExpanded = true }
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
                            imageVector = Icons.Default.Menu,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Journal feed layout",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = feedStyleSubtitle,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = feedStyleLabel(uiState.journalFeedStyle),
                            color = colors.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Choose journal feed layout",
                            tint = colors.textSecondary
                        )
                    }
                }
            }

            AppDropdownMenu(
                expanded = feedStyleMenuExpanded,
                onDismissRequest = { feedStyleMenuExpanded = false }
            ) {
                listOf(
                    JournalFeedStyle.EDITORIAL,
                    JournalFeedStyle.CLASSIC,
                    JournalFeedStyle.COMPACT
                ).forEach { style ->
                    val isSelected = style == uiState.journalFeedStyle
                    AppDropdownMenuItem(
                        text = feedStyleLabel(style),
                        isSelected = isSelected,
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            viewModel.setJournalFeedStyle(style)
                            feedStyleMenuExpanded = false
                        }
                    )
                }
            }
        }

        // Navigation Bar
        val navConfig = uiState.navigationBarConfig
        val navStyleLabel = if (navConfig.isGlassEnabled) "Glass capsule" else "Standard bar"
        val navAutoHideLabel = if (navConfig.disableAutoHide) "Always visible" else "Auto-hide on"
        val navSwipeLabel = if (navConfig.enableTabSwipe) " · Swipe on" else ""
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .settingHighlight(uiState.highlightedSettingKey == "navigation_bar")
                .clickable { viewModel.setViewingNavigationBarDetail(true) }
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
                        imageVector = Icons.Default.Menu,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Navigation bar",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$navStyleLabel · $navAutoHideLabel$navSwipeLabel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary
                )
            }
        }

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
    }
}
