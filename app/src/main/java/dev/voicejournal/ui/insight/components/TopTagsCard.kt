package dev.voicejournal.ui.insight.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.usecase.TagMetric
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

private const val DEFAULT_VISIBLE_TAG_COUNT = 5

@Composable
fun TopTagsCard(
    topTags: List<TagMetric>,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    useCardSurface: Boolean = false
) {
    val colors = AppTheme.colors
    var showAll by rememberSaveable { mutableStateOf(false) }
    val hasMoreTags = topTags.size > DEFAULT_VISIBLE_TAG_COUNT
    val displayedTags = if (showAll || !hasMoreTags) topTags else topTags.take(DEFAULT_VISIBLE_TAG_COUNT)

    val containerModifier = if (useCardSurface) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.RadiusLg))
            .background(colors.surface)
            .border(1.dp, colors.border.copy(alpha = 0.5f), RoundedCornerShape(Radius.RadiusLg))
            .padding(Spacing.SpaceLg)
    } else {
        modifier.fillMaxWidth()
    }

    Column(modifier = containerModifier) {
        Text(
            text = "Top Tags",
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))

        Text(
            text = if (displayedTags.isEmpty()) "No tags recorded in this period" else "Tap a tag to filter journal entries",
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
        )

        if (displayedTags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Spacing.SpaceMd))

            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
            ) {
                displayedTags.forEach { tag ->
                    val plainName = Tag.sanitizeName(tag.name)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(Radius.RadiusSm))
                            .clickable { onTagClick(plainName) }
                            .padding(vertical = Spacing.SpaceXs, horizontal = Spacing.SpaceX2s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = plainName,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                                Text(
                                    text = formatEntryCount(tag.count),
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Thin editorial progress hairline
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(Radius.RadiusPill))
                                    .background(colors.divider)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction = (tag.percentage / 100f).coerceIn(0.05f, 1f))
                                        .clip(RoundedCornerShape(Radius.RadiusPill))
                                        .background(colors.primary)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(Spacing.SpaceXs))

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (hasMoreTags) {
                TextButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier.padding(top = Spacing.SpaceX3s)
                ) {
                    Text(
                        text = if (showAll) "Show less" else "Show all (${topTags.size})",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
