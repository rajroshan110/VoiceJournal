package dev.voicejournal.ui.journal.components

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import dev.voicejournal.ui.components.getTagIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.designsystem.components.SearchBar
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers

enum class SortOption(val label: String) {
    CREATED_DESC("Created Date (Newest First)"),
    CREATED_ASC("Created Date (Oldest First)"),
    MODIFIED_DESC("Modified Date (Newest First)"),
    MODIFIED_ASC("Modified Date (Oldest First)")
}

private fun getSortIcon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "Sort",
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

internal fun getPinIcon(tintColor: Color, filled: Boolean = true): ImageVector {
    return ImageVector.Builder(
        name = if (filled) "PushPinFilled" else "PushPinOutlined",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        if (filled) {
            path(fill = SolidColor(tintColor)) {
                moveTo(16f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(17f)
                curveTo(17.55f, 4f, 18f, 3.55f, 18f, 3f)
                curveTo(18f, 2.45f, 17.55f, 2f, 17f, 2f)
                horizontalLineTo(7f)
                curveTo(6.45f, 2f, 6f, 2.45f, 6f, 3f)
                curveTo(6f, 3.55f, 6.45f, 4f, 7f, 4f)
                horizontalLineTo(8f)
                verticalLineTo(9f)
                curveTo(8f, 10.66f, 6.66f, 12f, 5f, 12f)
                verticalLineTo(14f)
                horizontalLineTo(10.97f)
                verticalLineTo(21f)
                lineTo(11.97f, 22f)
                lineTo(12.97f, 21f)
                verticalLineTo(14f)
                horizontalLineTo(19f)
                verticalLineTo(12f)
                curveTo(17.34f, 12f, 16f, 10.66f, 16f, 9f)
                close()
            }
        } else {
            path(
                fill = SolidColor(tintColor),
                pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            ) {
                moveTo(14f, 4f)
                verticalLineTo(9f)
                curveTo(14f, 10.12f, 14.37f, 11.16f, 15f, 12f)
                horizontalLineTo(9f)
                curveTo(9.65f, 11.14f, 10f, 10.1f, 10f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(14f)
                close()
                moveTo(17f, 2f)
                horizontalLineTo(7f)
                curveTo(6.45f, 2f, 6f, 2.45f, 6f, 3f)
                curveTo(6f, 3.55f, 6.45f, 4f, 7f, 4f)
                horizontalLineTo(8f)
                verticalLineTo(9f)
                curveTo(8f, 10.66f, 6.66f, 12f, 5f, 12f)
                verticalLineTo(14f)
                horizontalLineTo(10.97f)
                verticalLineTo(21f)
                lineTo(11.97f, 22f)
                lineTo(12.97f, 21f)
                verticalLineTo(14f)
                horizontalLineTo(19f)
                verticalLineTo(12f)
                curveTo(17.34f, 12f, 16f, 10.66f, 16f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(17f)
                curveTo(17.55f, 4f, 18f, 3.55f, 18f, 3f)
                curveTo(18f, 2.45f, 17.55f, 2f, 17f, 2f)
                close()
            }
        }
    }.build()
}

private fun getFilterListIcon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "FilterList",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(tintColor)) {
            moveTo(10f, 18f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(2f)
            close()
            moveTo(3f, 6f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(18f)
            verticalLineTo(6f)
            horizontalLineTo(3f)
            close()
            moveTo(6f, 13f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(-2f)
            horizontalLineTo(6f)
            verticalLineToRelative(2f)
            close()
        }
    }.build()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalHeader(
    isSearchActive: Boolean,
    searchQuery: String,
    currentSortOption: SortOption,
    onSearchToggle: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOptionSelect: (SortOption) -> Unit,
    onSettingsClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    hasFilterBar: Boolean = false,
    isFilterBarVisible: Boolean = false,
    activeFilterCount: Int = 0,
    onFilterToggle: () -> Unit = {},
    isSelectionMode: Boolean = false,
    selectedCount: Int = 0,
    areAllSelectedPinned: Boolean = false,
    isNotesOrganisationEnabled: Boolean = true,
    isFolderEnabled: Boolean = true,
    isTopicsEnabled: Boolean = true,
    isPeopleEnabled: Boolean = true,
    onPinSelected: () -> Unit = {},
    onCategorizeSelected: () -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    filterContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var sortMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = colors.background,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isSearchActive) {
                SearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    placeholder = "Search notes...",
                    showLeadingIcon = false,
                    requestFocusOnLaunch = true,
                    onClose = onSearchToggle,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (filterContent == null || isSelectionMode) {
                        Modifier.weight(1f, fill = false)
                    } else {
                        Modifier
                    }
                ) {
                    IconButton(
                        onClick = if (isSelectionMode) onClearSelection else onMenuClick,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Icon(
                            imageVector = if (isSelectionMode) Icons.Default.Close else Icons.Default.Menu,
                            contentDescription = if (isSelectionMode) "Exit selection mode" else "Open navigation menu",
                            tint = colors.textPrimary
                        )
                    }

                    Text(
                        text = if (isSelectionMode) "$selectedCount selected" else "Voice",
                        style = if (isSelectionMode) {
                            MaterialTheme.typography.titleMedium.tabularNumbers()
                        } else {
                            MaterialTheme.typography.headlineSmall.copy(letterSpacing = (-0.3).sp)
                        },
                        color = if (isSelectionMode) colors.primary else colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (filterContent != null && !isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = Spacing.SpaceXs),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        filterContent()
                    }
                }

                if (isSelectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedCount > 0) {
                            IconButton(
                                onClick = onPinSelected,
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = getPinIcon(
                                        tintColor = if (areAllSelectedPinned) colors.primary else colors.textSecondary,
                                        filled = areAllSelectedPinned
                                    ),
                                    contentDescription = if (areAllSelectedPinned) "Unpin selected notes" else "Pin selected notes",
                                    tint = if (areAllSelectedPinned) colors.primary else colors.textSecondary
                                )
                            }

                            val canOrganise = isNotesOrganisationEnabled && (isFolderEnabled || isTopicsEnabled || isPeopleEnabled)
                            if (canOrganise) {
                                IconButton(
                                    onClick = onCategorizeSelected,
                                    modifier = Modifier.physicalMinTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = getTagIcon(colors.primary),
                                        contentDescription = "Organise selected notes"
                                    )
                                }
                            }

                            IconButton(
                                onClick = onDeleteSelected,
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete selected notes",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Filter Toggle Button
                        if (hasFilterBar) {
                            val isFilterHighlighted = isFilterBarVisible || activeFilterCount > 0
                            val pillShape = RoundedCornerShape(Radius.RadiusPill)
                            Box(
                                modifier = Modifier
                                    .physicalMinTouchTarget()
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = if (isFilterBarVisible) "Hide filters" else "Show filters"
                                    }
                                    .clip(pillShape)
                                    .clickable(onClick = onFilterToggle),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = ComponentDimens.ChipMinHeight)
                                        .then(
                                            if (isFilterHighlighted) {
                                                Modifier.background(
                                                    color = colors.primaryContainer,
                                                    shape = pillShape
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s)
                                ) {
                                    Icon(
                                        imageVector = getFilterListIcon(
                                            if (isFilterHighlighted) colors.primary else colors.textSecondary
                                        ),
                                        contentDescription = null,
                                        tint = if (isFilterHighlighted) colors.primary else colors.textSecondary,
                                        modifier = Modifier.size(IconSize.IconMd)
                                    )
                                    if (activeFilterCount > 0) {
                                        Text(
                                            text = "$activeFilterCount",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        // Sort Button
                        Box {
                            IconButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = getSortIcon(colors.primary),
                                    contentDescription = "Sort notes",
                                    tint = colors.primary
                                )
                            }

                            AppDropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                SortOption.values().forEach { option ->
                                    AppDropdownMenuItem(
                                        text = option.label,
                                        isSelected = option == currentSortOption,
                                        onClick = {
                                            onSortOptionSelect(option)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Search Button (next to Settings for easy reach)
                        IconButton(
                            onClick = onSearchToggle,
                            modifier = Modifier.physicalMinTouchTarget()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search notes and transcriptions",
                                tint = colors.textSecondary
                            )
                        }

                        // Settings Button
                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier.physicalMinTouchTarget()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Open settings",
                                tint = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
        if (isSearchActive || isSelectionMode) {
            HorizontalDivider(color = colors.divider)
        }
        }
    }
}
