package dev.voicejournal.ui.insight.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.usecase.InsightsSummary
import dev.voicejournal.domain.usecase.TimePeriod
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Spacing
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightEditorialHero(
    summary: InsightsSummary,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val headlineText = buildAnnotatedString {
        withStyle(
            SpanStyle(
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        ) {
            append("${summary.totalEntries} ${formatReflectionCount(summary.totalEntries)}")
        }
        if (summary.totalDurationMs > 0L) {
            withStyle(
                SpanStyle(
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Normal
                )
            ) {
                append(" · ${formatCompactDuration(summary.totalDurationMs)} spoken")
            }
        }
    }

    val avgFormatted = String.format(Locale.US, "%.1f", summary.averagePerDay)
    val metaParts = buildList {
        add("Avg $avgFormatted / day")
        if (summary.activeStreak > 0) {
            add("${formatDayCount(summary.activeStreak)} streak")
        }
        if (summary.peakCount > 0 && summary.peakDay.isNotBlank()) {
            add("Peak on ${summary.peakDay}")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(top = Spacing.SpaceXs, bottom = Spacing.SpaceXs)
    ) {
        Text(
            text = headlineText,
            style = MaterialTheme.typography.headlineSmall.tabularNumbers().copy(
                fontSize = 26.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.3).sp
            )
        )

        Spacer(modifier = Modifier.height(6.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX3s)
        ) {
            metaParts.forEachIndexed { index, part ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) {
                        Text(
                            text = "·",
                            color = colors.textSecondary.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                    }
                    Text(
                        text = part,
                        color = if (part.contains("streak")) colors.primary else colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        fontWeight = if (part.contains("streak")) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
fun InsightsEmptyPeriodState(
    period: TimePeriod,
    onSwitchToMonth: () -> Unit,
    onNavigateToJournal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val headline = when (period) {
        TimePeriod.WEEK -> "No reflections this week"
        TimePeriod.MONTH -> "No reflections this month"
    }
    val subcopy = "Record a voice note in Journal to see your cadence, mood arc, and recurring themes."

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.SpaceXl, vertical = Spacing.Space2Xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle geometric voice-waveform motif
        val barColor = colors.primary.copy(alpha = 0.35f)
        val centerBarColor = colors.primary.copy(alpha = 0.75f)
        Canvas(
            modifier = Modifier
                .width(96.dp)
                .height(36.dp)
        ) {
            val heights = listOf(0.32f, 0.58f, 0.85f, 1.0f, 0.72f, 0.48f, 0.28f)
            val count = heights.size
            val barWidth = 4.dp.toPx()
            val gap = (size.width - (count * barWidth)) / (count - 1).coerceAtLeast(1)
            heights.forEachIndexed { idx, fraction ->
                val h = size.height * fraction
                val x = idx * (barWidth + gap)
                val y = (size.height - h) / 2f
                drawRoundRect(
                    color = if (idx == 3) centerBarColor else barColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }

        Spacer(modifier = Modifier.height(Spacing.SpaceLg))

        Text(
            text = headline,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXs))

        Text(
            text = subcopy,
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Spacing.SpaceMd)
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXl))

        if (period == TimePeriod.WEEK) {
            AppPrimaryButton(onClick = onSwitchToMonth) {
                Text(
                    text = "View Month",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(Spacing.SpaceXs))
            TextButton(onClick = onNavigateToJournal) {
                Text(
                    text = "Go to Journal",
                    color = colors.primary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            AppPrimaryButton(onClick = onNavigateToJournal) {
                Text(
                    text = "Go to Journal",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
