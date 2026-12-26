package dev.voicejournal.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.motion.NavigationMotion
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import java.text.NumberFormat
import java.util.Locale

enum class CollectionSortOption(val label: String) {
    NAME_ASC("Name (A–Z)"),
    MOST_NOTES("Most notes"),
    RECENT("Recently active")
}

internal fun <T> sortCollectionItems(
    items: List<T>,
    sortOption: CollectionSortOption,
    nameSelector: (T) -> String,
    countSelector: (T) -> Int,
    latestDateSelector: (T) -> Long
): List<T> = when (sortOption) {
    CollectionSortOption.NAME_ASC -> items.sortedBy { nameSelector(it).lowercase(Locale.ROOT) }
    CollectionSortOption.MOST_NOTES -> items.sortedWith(
        compareByDescending<T> { countSelector(it) }
            .thenBy { nameSelector(it).lowercase(Locale.ROOT) }
    )
    CollectionSortOption.RECENT -> items.sortedWith(
        compareByDescending<T> { latestDateSelector(it) }
            .thenByDescending { countSelector(it) }
            .thenBy { nameSelector(it).lowercase(Locale.ROOT) }
    )
}

/**
 * Shared 2-column grid card for organizing Folders and Tags.
 * Keeps the top row strictly to the leading icon and overflow button and omits
 * note previews so titles remain scannable and cards stay uniform across rows.
 */
@Composable
fun CollectionCardGrid(
    title: String,
    noteCount: Int,
    itemLabel: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val density = LocalDensity.current
    val cardShape = RoundedCornerShape(Radius.RadiusLg)
    val noteCountLabel = remember(noteCount) { formatNoteCountLabel(noteCount) }
    val normalizedTitle = remember(title) { title.replace('\n', ' ').trim() }
    val titleLineHeight = MaterialTheme.typography.titleMedium.lineHeight
    val titleSlotHeight = remember(density, titleLineHeight) {
        with(density) { (titleLineHeight * 2).toDp() }
    }

    Surface(
        color = colors.surface,
        shape = cardShape,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .border(Border.WidthThin, colors.border.copy(alpha = 0.6f), cardShape)
            .semantics(mergeDescendants = false) {}
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Spacing.SpaceLg,
                        top = Spacing.SpaceMd,
                        end = Spacing.SpaceXs
                    )
            ) {
                Surface(
                    color = colors.primary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(Radius.RadiusMd),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        icon()
                    }
                }

                CardOverflowMenu(
                    itemLabel = itemLabel,
                    onRename = onRename,
                    onMerge = onMerge,
                    onDelete = onDelete
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Spacing.SpaceLg,
                        end = Spacing.SpaceLg,
                        top = Spacing.SpaceMd,
                        bottom = Spacing.SpaceLg
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(titleSlotHeight),
                    contentAlignment = Alignment.TopStart
                ) {
                    Text(
                        text = normalizedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(Spacing.SpaceMd))

                HorizontalDivider(color = colors.border.copy(alpha = 0.35f))

                Spacer(modifier = Modifier.height(Spacing.SpaceXs))

                Text(
                    text = noteCountLabel,
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    fontWeight = FontWeight.Medium,
                    color = if (noteCount > 0) colors.textSecondary else colors.textSecondary.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Shared full-width list row card for Folders and Tags.
 */
@Composable
fun CollectionCardList(
    title: String,
    noteCount: Int,
    itemLabel: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val cardShape = RoundedCornerShape(Radius.RadiusLg)
    val formattedCount = remember(noteCount) { formatNoteCountNumber(noteCount) }
    val normalizedTitle = remember(title) { title.replace('\n', ' ').trim() }

    Surface(
        color = colors.surface,
        shape = cardShape,
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clip(cardShape)
            .border(Border.WidthThin, colors.border.copy(alpha = 0.5f), cardShape)
            .semantics(mergeDescendants = false) {}
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.SpaceMd, top = Spacing.SpaceXs, end = Spacing.SpaceXs, bottom = Spacing.SpaceXs)
        ) {
            Surface(
                color = colors.primary.copy(alpha = 0.14f),
                shape = RoundedCornerShape(Radius.RadiusMd),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    icon()
                }
            }

            Spacer(modifier = Modifier.width(Spacing.SpaceMd))

            Text(
                text = normalizedTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(Spacing.SpaceXs))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(Radius.RadiusMd)
                ) {
                    Text(
                        text = formattedCount,
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        color = if (noteCount > 0) colors.primary else colors.textSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceX2s)
                    )
                }

                CardOverflowMenu(
                    itemLabel = itemLabel,
                    onRename = onRename,
                    onMerge = onMerge,
                    onDelete = onDelete
                )
            }
        }
    }
}

@Composable
fun CollectionSortMenuButton(
    currentSortOption: CollectionSortOption,
    onSelectSortOption: (CollectionSortOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var expanded by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.physicalMinTouchTarget()
        ) {
            Icon(
                imageVector = getSortIcon(colors.textSecondary),
                contentDescription = "Sort (${currentSortOption.label})",
                tint = if (currentSortOption == CollectionSortOption.NAME_ASC) colors.textSecondary else colors.primary
            )
        }

        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            CollectionSortOption.entries.forEach { option ->
                val isSelected = option == currentSortOption
                AppDropdownMenuItem(
                    text = option.label,
                    isSelected = isSelected,
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelectSortOption(option)
                    }
                )
            }
        }
    }
}

@Composable
fun CollectionEmptyState(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    ctaLabel: String? = null,
    onCtaClick: (() -> Unit)? = null
) {
    val colors = AppTheme.colors

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(Spacing.Space2Xl)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = colors.primary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(Radius.RadiusPill),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    icon()
                }
            }
            Spacer(modifier = Modifier.height(Spacing.SpaceLg))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Spacing.SpaceXs))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (!ctaLabel.isNullOrBlank() && onCtaClick != null) {
                Spacer(modifier = Modifier.height(Spacing.SpaceXl))
                AppPrimaryButton(onClick = onCtaClick) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                    Text(ctaLabel)
                }
            }
        }
    }
}

@Composable
fun CollectionGridShimmer(
    columns: Int,
    bottomClearance: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }

    val brush = if (isReducedMotion) {
        SolidColor(colors.surfaceVariant.copy(alpha = 0.6f))
    } else {
        val transition = rememberInfiniteTransition(label = "collectionShimmer")
        val translateAnim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 900f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = MotionSpecs.DurationShimmer, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "collectionShimmerTranslate"
        )
        Brush.linearGradient(
            colors = listOf(
                colors.surfaceVariant.copy(alpha = 0.55f),
                colors.divider.copy(alpha = 0.85f),
                colors.surfaceVariant.copy(alpha = 0.55f)
            ),
            start = Offset(translateAnim - 200f, translateAnim - 200f),
            end = Offset(translateAnim, translateAnim)
        )
    }

    val cardShape = RoundedCornerShape(Radius.RadiusLg)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(
            start = Spacing.SpaceLg,
            end = Spacing.SpaceLg,
            top = Spacing.SpaceLg,
            bottom = bottomClearance
        ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
        userScrollEnabled = false,
        modifier = modifier.fillMaxSize()
    ) {
        items(6) {
            Surface(
                color = colors.surface,
                shape = cardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(Border.WidthThin, colors.border.copy(alpha = 0.5f), cardShape)
            ) {
                Column(modifier = Modifier.padding(Spacing.SpaceLg)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(Radius.RadiusMd))
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.height(Spacing.SpaceMd))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(Radius.RadiusXs))
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.height(Spacing.SpaceXl))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(Radius.RadiusXs))
                            .background(brush)
                    )
                }
            }
        }
    }
}

internal fun formatNoteCountNumber(
    noteCount: Int,
    locale: Locale = Locale.getDefault()
): String = NumberFormat.getIntegerInstance(locale).format(noteCount)

internal fun formatNoteCountLabel(
    noteCount: Int,
    locale: Locale = Locale.getDefault()
): String {
    val formatted = formatNoteCountNumber(noteCount, locale)
    val unit = if (noteCount == 1) "note" else "notes"
    return "$formatted $unit"
}
