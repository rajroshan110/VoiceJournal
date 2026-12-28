package dev.voicejournal.ui.journal.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Spacing

private val FeedSortIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FeedSort",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // Three horizontal sort bars on the left
            moveTo(3f, 7f)
            lineTo(13f, 7f)
            moveTo(3f, 12f)
            lineTo(10f, 12f)
            moveTo(3f, 17f)
            lineTo(8f, 17f)
            // Vertical up-arrow on the right
            moveTo(17.5f, 18.5f)
            lineTo(17.5f, 5.5f)
            moveTo(14f, 9f)
            lineTo(17.5f, 5.5f)
            lineTo(21f, 9f)
        }
    }.build()
}

private val EditorialLayoutIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LayoutEditorial",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Two open editorial rows separated by a thin divider
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(3.5f, 6.5f)
            lineTo(15f, 6.5f)
            moveTo(3.5f, 15.5f)
            lineTo(15f, 15.5f)
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.3f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(3.5f, 11f)
            lineTo(20.5f, 11f)
            moveTo(3.5f, 19.5f)
            lineTo(20.5f, 19.5f)
        }
    }.build()
}

private val ClassicLayoutIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LayoutClassic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Top bordered card
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 4f)
            lineTo(19f, 4f)
            quadTo(20.5f, 4f, 20.5f, 5.5f)
            lineTo(20.5f, 9.2f)
            quadTo(20.5f, 10.7f, 19f, 10.7f)
            lineTo(5f, 10.7f)
            quadTo(3.5f, 10.7f, 3.5f, 9.2f)
            lineTo(3.5f, 5.5f)
            quadTo(3.5f, 4f, 5f, 4f)
            close()
        }
        // Bottom bordered card
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 13.3f)
            lineTo(19f, 13.3f)
            quadTo(20.5f, 13.3f, 20.5f, 14.8f)
            lineTo(20.5f, 18.5f)
            quadTo(20.5f, 20f, 19f, 20f)
            lineTo(5f, 20f)
            quadTo(3.5f, 20f, 3.5f, 18.5f)
            lineTo(3.5f, 14.8f)
            quadTo(3.5f, 13.3f, 5f, 13.3f)
            close()
        }
    }.build()
}

private val CompactLayoutIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LayoutCompact",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round
        ) {
            // Four crisp dense single-line rows
            moveTo(3.5f, 6f)
            lineTo(20.5f, 6f)
            moveTo(3.5f, 10f)
            lineTo(20.5f, 10f)
            moveTo(3.5f, 14f)
            lineTo(20.5f, 14f)
            moveTo(3.5f, 18f)
            lineTo(20.5f, 18f)
        }
    }.build()
}

@Composable
fun FeedSortButton(
    currentSortOption: SortOption,
    onSortOptionSelect: (SortOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var sortMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                .clip(CircleShape)
                .semantics {
                    role = Role.Button
                    contentDescription = "Sort notes, currently ${currentSortOption.label}"
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, radius = 20.dp)
                ) { sortMenuExpanded = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = FeedSortIcon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(IconSize.IconMd)
            )
        }

        AppDropdownMenu(
            expanded = sortMenuExpanded,
            onDismissRequest = { sortMenuExpanded = false }
        ) {
            val groups = SortGroup.entries
            groups.forEachIndexed { groupIndex, group ->
                Text(
                    text = group.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(
                        horizontal = Spacing.SpaceLg,
                        vertical = Spacing.SpaceX2s
                    )
                )
                SortOption.entries
                    .filter { it.group == group }
                    .forEach { option ->
                        val isSelected = option == currentSortOption
                        AppDropdownMenuItem(
                            text = option.label,
                            isSelected = isSelected,
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = colors.primary,
                                        modifier = Modifier.size(IconSize.IconSm)
                                    )
                                }
                            } else null,
                            onClick = {
                                onSortOptionSelect(option)
                                sortMenuExpanded = false
                            }
                        )
                    }
                if (groupIndex < groups.lastIndex) {
                    HorizontalDivider(
                        color = colors.divider.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = Spacing.SpaceX2s)
                    )
                }
            }
        }
    }
}

@Composable
fun FeedLayoutButton(
    currentFeedStyle: JournalFeedStyle,
    onCycleFeedStyle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val haptic = LocalHapticFeedback.current
    val (currentLabel, nextLabel, icon) = when (currentFeedStyle) {
        JournalFeedStyle.EDITORIAL -> Triple("Editorial", "Classic", EditorialLayoutIcon)
        JournalFeedStyle.CLASSIC -> Triple("Classic", "Compact", ClassicLayoutIcon)
        JournalFeedStyle.COMPACT -> Triple("Compact", "Editorial", CompactLayoutIcon)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = "Feed layout: $currentLabel. Tap to switch to $nextLabel"
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, radius = 20.dp)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCycleFeedStyle()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(IconSize.IconMd)
        )
    }
}
