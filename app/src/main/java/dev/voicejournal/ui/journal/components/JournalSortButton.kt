package dev.voicejournal.ui.journal.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

private fun getFeedSortIcon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "FeedSort",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(tintColor)) {
            moveTo(3f, 18f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(-2f)
            horizontalLineTo(3f)
            verticalLineToRelative(2f)
            close()
            moveTo(3f, 6f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(18f)
            verticalLineTo(6f)
            horizontalLineTo(3f)
            close()
            moveTo(3f, 13f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(-2f)
            horizontalLineTo(3f)
            verticalLineToRelative(2f)
            close()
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
    val pillShape = RoundedCornerShape(Radius.RadiusPill)

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = "Sort notes, currently ${currentSortOption.label}"
                }
                .clip(pillShape)
                .clickable { sortMenuExpanded = true },
            contentAlignment = Alignment.CenterEnd
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
                modifier = Modifier
                    .defaultMinSize(minHeight = 28.dp)
                    .background(color = colors.surfaceVariant, shape = pillShape)
                    .border(
                        width = Border.WidthThin,
                        color = colors.border.copy(alpha = 0.6f),
                        shape = pillShape
                    )
                    .padding(horizontal = Spacing.SpaceXs, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = getFeedSortIcon(colors.primary),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(IconSize.IconXs)
                )
                Text(
                    text = currentSortOption.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(IconSize.IconXs)
                )
            }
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
