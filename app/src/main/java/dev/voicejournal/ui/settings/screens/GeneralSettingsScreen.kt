package dev.voicejournal.ui.settings.screens

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.voicejournal.reminder.ReminderConfig
import dev.voicejournal.reminder.formatReminderTime
import dev.voicejournal.ui.notedetail.components.AppTimePickerDialog
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.AppThemeCatalog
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
        // App UI Theme (Opens visual Theme Gallery)
        val colors = AppTheme.colors
        val isSystemDark = isSystemInDarkTheme()
        val themeSubtitle = AppThemeCatalog.subtitleFor(
            mode = uiState.appThemeMode,
            preferredLightMode = uiState.systemLightTheme,
            preferredDarkMode = uiState.systemDarkTheme
        )
        val activePreview = AppThemeCatalog.resolveColors(
            mode = uiState.appThemeMode,
            isSystemDark = isSystemDark,
            preferredLightMode = uiState.systemLightTheme,
            preferredDarkMode = uiState.systemDarkTheme
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .settingHighlight(uiState.highlightedSettingKey == "app_theme")
                .clickable { viewModel.setViewingThemeGallery(true) }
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.width(34.dp).height(16.dp)) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .zIndex(1f)
                                .clip(CircleShape)
                                .background(activePreview.background)
                                .border(1.dp, colors.border, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = 9.dp)
                                .size(15.dp)
                                .zIndex(2f)
                                .clip(CircleShape)
                                .background(activePreview.surface)
                                .border(1.dp, colors.border, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = 18.dp)
                                .size(15.dp)
                                .zIndex(3f)
                                .clip(CircleShape)
                                .background(activePreview.primary)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open theme gallery",
                        tint = colors.textSecondary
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

        // --- Ordered by daily usage & requirement (top 3 unchanged above) ---

        // 4. Daily Reminder (OFF by default; daily habit trigger)
        val context = LocalContext.current
        val reminder = uiState.reminderConfig
        var showReminderTimePicker by rememberSaveable { mutableStateOf(false) }
        val use24Hour = when (uiState.timeFormat) {
            TimeFormat.TWELVE_HOUR -> false
            TimeFormat.TWENTY_FOUR_HOUR -> true
            TimeFormat.SYSTEM_DEFAULT -> DateFormat.is24HourFormat(context)
        }
        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                viewModel.setReminderEnabled(true)
            } else {
                Toast.makeText(
                    context,
                    "Notification permission is required for daily reminders. Enable it in App Settings.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        fun areReminderNotificationsAllowed(): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPerm) return false
            }
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = nm.getNotificationChannel(ReminderConfig.CHANNEL_ID)
            return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
        }
        var notificationsAllowed by remember { mutableStateOf(areReminderNotificationsAllowed()) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, context) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    notificationsAllowed = areReminderNotificationsAllowed()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        val formattedReminderTime = formatReminderTime(reminder.hour, reminder.minute, use24Hour)
        val reminderSubtitle = if (reminder.enabled) {
            "$formattedReminderTime · ${reminder.formatDaysSummary()}"
        } else {
            "Off · Get a gentle nudge to record your day"
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .settingHighlight(uiState.highlightedSettingKey == "daily_reminder")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily reminder",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = reminderSubtitle,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Switch(
                        checked = reminder.enabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    viewModel.setReminderEnabled(true)
                                } else {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                viewModel.setReminderEnabled(wantEnabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary
                        )
                    )
                }

                AnimatedVisibility(visible = reminder.enabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(color = colors.border.copy(alpha = 0.5f))

                        if (!notificationsAllowed) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.error.copy(alpha = 0.10f))
                                    .clickable {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                        runCatching { context.startActivity(intent) }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Notifications are blocked in system settings",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.error,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Enable",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.error
                                )
                            }
                        }

                        // Time picker row (opens VoiceJournal's themed AppTimePickerDialog)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showReminderTimePicker = true }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Reminder time",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Surface(
                                color = colors.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = formattedReminderTime,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Days of week selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReminderConfig.ORDERED_DAYS.forEach { (dayConst, label) ->
                                val isSelected = dayConst in reminder.activeDays
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) colors.primary else colors.secondaryBackground
                                        )
                                        .clickable { viewModel.toggleReminderDay(dayConst) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) colors.onPrimary else colors.textSecondary
                                    )
                                }
                            }
                        }

                        // Smart skip toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Skip if I already journaled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "No nudge if you added a note earlier today",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = reminder.smartSkipIfJournaledToday,
                                onCheckedChange = { viewModel.setReminderSmartSkip(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onPrimary,
                                    checkedTrackColor = colors.primary
                                )
                            )
                        }
                    }
                }
            }
        }

        if (showReminderTimePicker) {
            AppTimePickerDialog(
                initialHour = reminder.hour,
                initialMinute = reminder.minute,
                is24Hour = use24Hour,
                title = "Reminder Time",
                onTimeSelected = { hour, minute ->
                    viewModel.setReminderTime(hour, minute)
                    showReminderTimePicker = false
                },
                onDismiss = { showReminderTimePicker = false }
            )
        }

        // 5. Audio Recording Quality (core daily capture format)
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

        // 6. Rich Text Editor Toggle (used every time a note is written/edited)
        SettingToggleRow(
            title = "Rich text editor",
            subtitle = "Show rich text formatting toolbar when writing notes",
            icon = Icons.Default.Edit,
            checked = uiState.isMarkdownEnabled,
            onCheckedChange = { viewModel.setMarkdownEnabled(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "is_markdown_enabled")
        )

        // 7. Time Format (global display preference)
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

        // 8. Start of the Week (occasional calendar preference)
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

        // 9. Insight Date Range Mode (occasional analytics preference)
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
    }
}
