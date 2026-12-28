package dev.voicejournal.ui.insight.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.usecase.PersonMetric
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

@Composable
fun PeopleMentionedCard(
    topPeople: List<PersonMetric>,
    onPersonClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    useCardSurface: Boolean = false
) {
    val colors = AppTheme.colors
    val displayedPeople = topPeople.take(20)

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
            text = "People Mentioned",
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))

        Text(
            text = if (displayedPeople.isEmpty()) "No people tagged in this period" else "Tap a person to filter journal entries",
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
        )

        if (displayedPeople.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Spacing.SpaceMd))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = Spacing.SpaceX2s),
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
            ) {
                displayedPeople.forEach { person ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .widthIn(min = 68.dp, max = 88.dp)
                            .clip(RoundedCornerShape(Radius.RadiusMd))
                            .clickable { onPersonClick(person.name) }
                            .padding(vertical = Spacing.SpaceX2s, horizontal = Spacing.SpaceX2s)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Spacing.Space3Xl)
                                .clip(CircleShape)
                                .background(colors.primaryContainer)
                                .border(1.dp, colors.primary.copy(alpha = 0.28f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!person.avatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = person.avatarUri,
                                    contentDescription = person.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = person.name.take(1).uppercase(),
                                    color = colors.primary,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = Tag.sanitizeName(person.name),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = if (person.count == 1) "1 mention" else "${person.count} mentions",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
