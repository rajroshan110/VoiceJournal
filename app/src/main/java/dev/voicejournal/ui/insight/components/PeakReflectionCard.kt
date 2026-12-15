package dev.voicejournal.ui.insight.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.usecase.TimeOfDayMetric
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import java.util.Locale

private val TIME_WINDOW_SUBLABELS = mapOf(
    "Morning" to "5–11a",
    "Afternoon" to "12–4p",
    "Evening" to "5–8p",
    "Night" to "9p–4a"
)

@Composable
fun PeakReflectionCard(
    timeOfDayDistribution: List<TimeOfDayMetric>,
    modifier: Modifier = Modifier,
    useCardSurface: Boolean = false
) {
    val colors = AppTheme.colors
    val peakPeriod = timeOfDayDistribution.maxByOrNull { it.count }?.takeIf { it.count > 0 }
    val rankedIds = timeOfDayDistribution
        .sortedByDescending { it.count }
        .mapIndexed { rank, item -> item.periodName to rank }
        .toMap()
    val rankAlphas = listOf(1.0f, 0.52f, 0.28f, 0.14f)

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
            text = "Reflection Rhythm",
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))

        Text(
            text = if (peakPeriod != null) {
                val window = TIME_WINDOW_SUBLABELS[peakPeriod.periodName] ?: ""
                "Most active in the ${peakPeriod.periodName} ($window)"
            } else {
                "Time-of-day distribution across your entries"
            },
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceMd))

        // Proportional 4-Segment Horizon Bar (replaces 4 nested boxes)
        val nonZeroSegments = timeOfDayDistribution.filter { it.count > 0 }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(Radius.RadiusPill))
                .background(colors.surfaceVariant),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (nonZeroSegments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .background(colors.divider)
                )
            } else {
                timeOfDayDistribution.forEach { item ->
                    if (item.count > 0) {
                        val rank = rankedIds[item.periodName] ?: 3
                        val alpha = rankAlphas.getOrElse(rank) { 0.14f }
                        Box(
                            modifier = Modifier
                                .weight(item.percentage.coerceAtLeast(3f))
                                .fillMaxHeight()
                                .background(colors.primary.copy(alpha = alpha))
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(Spacing.SpaceMd))

        // 4-Column Typographic Ledger
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
        ) {
            timeOfDayDistribution.forEach { item ->
                val isPeak = peakPeriod?.periodName == item.periodName
                val pctStr = String.format(Locale.US, "%.0f%%", item.percentage)
                val sublabel = TIME_WINDOW_SUBLABELS[item.periodName] ?: ""

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = pctStr,
                        color = if (isPeak) colors.primary else colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = item.periodName,
                        color = if (isPeak) colors.textPrimary else colors.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isPeak) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (sublabel.isNotBlank()) {
                        Text(
                            text = sublabel,
                            color = colors.textSecondary.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
