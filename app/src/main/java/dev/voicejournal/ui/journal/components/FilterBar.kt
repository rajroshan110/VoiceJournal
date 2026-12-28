package dev.voicejournal.ui.journal.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget

@Composable
fun FilterBar(
    selectedTagsCount: Int,
    selectedPeopleCount: Int,
    selectedMoodsCount: Int,
    selectedTags: Set<String> = emptySet(),
    selectedPeople: Set<String> = emptySet(),
    selectedMoods: Set<String> = emptySet(),
    isTopicsEnabled: Boolean = true,
    isPeopleEnabled: Boolean = true,
    isMoodEnabled: Boolean = true,
    onAllClick: () -> Unit,
    onTagsClick: () -> Unit,
    onPeopleClick: () -> Unit,
    onMoodClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasActiveFilters = (isTopicsEnabled && selectedTagsCount > 0) ||
        (isPeopleEnabled && selectedPeopleCount > 0) ||
        (isMoodEnabled && selectedMoodsCount > 0)

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.SpaceLg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isTopicsEnabled) {
            item(key = "topics") {
                val label = when {
                    selectedTagsCount == 1 && selectedTags.isNotEmpty() -> Tag.sanitizeName(selectedTags.first())
                    selectedTagsCount > 0 -> "Topics · $selectedTagsCount"
                    else -> "Topics"
                }
                SlimFilterPill(
                    label = label,
                    isSelected = selectedTagsCount > 0,
                    contentDescription = "Select Topics Filter",
                    onClick = onTagsClick
                )
            }
        }

        if (isPeopleEnabled) {
            item(key = "people") {
                val label = when {
                    selectedPeopleCount == 1 && selectedPeople.isNotEmpty() -> Tag.sanitizeName(selectedPeople.first())
                    selectedPeopleCount > 0 -> "People · $selectedPeopleCount"
                    else -> "People"
                }
                SlimFilterPill(
                    label = label,
                    isSelected = selectedPeopleCount > 0,
                    contentDescription = "Select People Filter",
                    onClick = onPeopleClick
                )
            }
        }

        if (isMoodEnabled) {
            item(key = "mood") {
                val label = when {
                    selectedMoodsCount == 1 && selectedMoods.isNotEmpty() -> selectedMoods.first()
                    selectedMoodsCount > 0 -> "Mood · $selectedMoodsCount"
                    else -> "Mood"
                }
                SlimFilterPill(
                    label = label,
                    isSelected = selectedMoodsCount > 0,
                    contentDescription = "Select Mood Filter",
                    onClick = onMoodClick
                )
            }
        }

        if (hasActiveFilters) {
            item(key = "clear") {
                ClearFiltersPill(onClick = onAllClick)
            }
        }
    }
}

@Composable
private fun SlimFilterPill(
    label: String,
    isSelected: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val pillShape = RoundedCornerShape(Radius.RadiusPill)
    val containerColor = if (isSelected) colors.primaryContainer else colors.surfaceVariant
    val borderColor = if (isSelected) colors.primary else colors.border.copy(alpha = 0.6f)
    val textColor = if (isSelected) colors.primary else colors.textPrimary

    Box(
        modifier = Modifier
            .physicalMinTouchTarget()
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clip(pillShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
            modifier = Modifier
                .defaultMinSize(minHeight = ComponentDimens.ChipMinHeight)
                .widthIn(max = ComponentDimens.DropdownMinWidth)
                .background(color = containerColor, shape = pillShape)
                .border(width = Border.WidthThin, color = borderColor, shape = pillShape)
                .padding(
                    start = Spacing.SpaceMd,
                    top = Spacing.SpaceX2s,
                    end = Spacing.SpaceXs,
                    bottom = Spacing.SpaceX2s
                )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = if (isSelected) colors.primary else colors.textSecondary,
                modifier = Modifier.size(IconSize.IconXs)
            )
        }
    }
}

@Composable
private fun ClearFiltersPill(
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val pillShape = RoundedCornerShape(Radius.RadiusPill)

    Box(
        modifier = Modifier
            .physicalMinTouchTarget()
            .semantics {
                role = Role.Button
                contentDescription = "Clear all filters"
            }
            .clip(pillShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX3s),
            modifier = Modifier
                .defaultMinSize(minHeight = ComponentDimens.ChipMinHeight)
                .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(IconSize.IconXs)
            )
            Text(
                text = "Clear",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
