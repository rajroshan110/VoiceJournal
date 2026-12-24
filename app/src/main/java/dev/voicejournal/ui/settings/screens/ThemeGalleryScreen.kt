package dev.voicejournal.ui.settings.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.AppThemeCatalog
import dev.voicejournal.ui.designsystem.theme.ThemeDescriptor
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.theme.AppThemeMode

@Composable
fun ThemeGalleryScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val isSystemMode = uiState.appThemeMode == AppThemeMode.SYSTEM

    val activeLightMode = AppThemeCatalog.normalizeLightMode(uiState.systemLightTheme)
    val activeDarkMode = AppThemeCatalog.normalizeDarkMode(uiState.systemDarkTheme)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Follow System Card with Day/Night pairing preview
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isSystemMode) {
                        val fallback = if (colors.isLight) activeLightMode else activeDarkMode
                        viewModel.setAppThemeMode(fallback)
                    } else {
                        viewModel.setAppThemeMode(AppThemeMode.SYSTEM)
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            text = "Follow system theme",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isSystemMode) {
                                "Tap any theme below to pair your day and night look"
                            } else {
                                "Switch automatically between your day and night themes"
                            },
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Switch(
                        checked = isSystemMode,
                        onCheckedChange = { enable ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (enable) {
                                viewModel.setAppThemeMode(AppThemeMode.SYSTEM)
                            } else {
                                val fallback = if (colors.isLight) activeLightMode else activeDarkMode
                                viewModel.setAppThemeMode(fallback)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surfaceVariant
                        )
                    )
                }

                if (isSystemMode) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SystemPairBadge(
                            slotLabel = "Day",
                            descriptor = AppThemeCatalog.descriptorFor(activeLightMode) ?: AppThemeCatalog.lightThemes.first(),
                            modifier = Modifier.weight(1f)
                        )
                        SystemPairBadge(
                            slotLabel = "Night",
                            descriptor = AppThemeCatalog.descriptorFor(activeDarkMode) ?: AppThemeCatalog.darkThemes.first(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Light Themes Section
        ThemeSection(
            title = "Light themes",
            subtitle = "Paper, daylight, linen & stationery palettes",
            themes = AppThemeCatalog.lightThemes,
            selectedMode = if (isSystemMode) activeLightMode else uiState.appThemeMode,
            pairBadgeLabel = if (isSystemMode) "Day" else null,
            onSelectTheme = { mode ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (isSystemMode) {
                    viewModel.setSystemLightTheme(mode)
                } else {
                    viewModel.setAppThemeMode(mode)
                }
            }
        )

        // Dark Themes Section
        ThemeSection(
            title = "Dark themes",
            subtitle = "Studio, midnight, plum, espresso & true OLED black",
            themes = AppThemeCatalog.darkThemes,
            selectedMode = if (isSystemMode) activeDarkMode else uiState.appThemeMode,
            pairBadgeLabel = if (isSystemMode) "Night" else null,
            onSelectTheme = { mode ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (isSystemMode) {
                    viewModel.setSystemDarkTheme(mode)
                } else {
                    viewModel.setAppThemeMode(mode)
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SystemPairBadge(
    slotLabel: String,
    descriptor: ThemeDescriptor,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.secondaryBackground)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(descriptor.colors.background)
                .border(1.dp, colors.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(descriptor.colors.primary)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slotLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = descriptor.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ThemeSection(
    title: String,
    subtitle: String,
    themes: List<ThemeDescriptor>,
    selectedMode: AppThemeMode,
    pairBadgeLabel: String?,
    onSelectTheme: (AppThemeMode) -> Unit
) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 560.dp) 3 else 2
            val rows = themes.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { descriptor ->
                            ThemePreviewCard(
                                descriptor = descriptor,
                                isSelected = descriptor.mode == selectedMode,
                                pairBadgeLabel = if (descriptor.mode == selectedMode) pairBadgeLabel else null,
                                onClick = { onSelectTheme(descriptor.mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    descriptor: ThemeDescriptor,
    isSelected: Boolean,
    pairBadgeLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = AppTheme.colors
    val p = descriptor.colors
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) appColors.primary else p.border,
        animationSpec = tween(durationMillis = 180),
        label = "themeCardBorder"
    )
    val shape = RoundedCornerShape(16.dp)
    val selectionLabel = buildString {
        append(descriptor.label)
        append(", ")
        append(descriptor.shortDescription)
        if (isSelected) {
            append(", selected")
            if (pairBadgeLabel != null) {
                append(" for ")
                append(pairBadgeLabel)
            }
        }
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(p.background)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(onClick = onClick)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
                contentDescription = selectionLabel
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mini Top Row: Journal label + Check / Day-Night badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Journal",
                color = p.textPrimary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isSelected) {
                if (pairBadgeLabel != null) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.primary)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = p.onPrimary,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = pairBadgeLabel,
                            color = p.onPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(p.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = p.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(18.dp))
            }
        }

        // Mini Filter Pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(p.primary)
            )
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(p.surfaceVariant)
                    .border(0.5.dp, p.border, CircleShape)
            )
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(p.primaryContainer)
            )
        }

        // Mini Entry Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(p.surface)
                .border(0.75.dp, p.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(p.textPrimary.copy(alpha = 0.88f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(p.textSecondary.copy(alpha = 0.6f))
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(p.secondaryBackground)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(p.primary)
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val heights = listOf(4, 8, 12, 7, 10, 6, 9, 5, 8, 4)
                    heights.forEachIndexed { index, h ->
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(h.dp)
                                .clip(CircleShape)
                                .background(if (index < 5) p.primary else p.divider)
                        )
                    }
                }
            }
        }

        // Bottom Name, Mood & Mini Swatch Row
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = descriptor.label,
                color = p.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = descriptor.shortDescription,
                color = p.textSecondary,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(p.background, p.surface, p.primary, p.primaryContainer).forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(0.5.dp, p.divider, CircleShape)
                )
            }
        }
    }
}
