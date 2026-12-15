package dev.voicejournal.ui.insight.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.usecase.DailyActivityCount
import dev.voicejournal.domain.usecase.TimePeriod
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import java.util.Locale

@Composable
fun RecordingActivityCard(
    dailyCounts: List<DailyActivityCount>,
    totalEntries: Int,
    averagePerDay: Float,
    activeStreak: Int,
    period: TimePeriod,
    peakDay: String,
    peakCount: Int,
    modifier: Modifier = Modifier,
    useCardSurface: Boolean = false
) {
    val colors = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val isReducedMotion = rememberIsReducedMotion()
    val labelFontSize = MaterialTheme.typography.labelSmall.fontSize

    var selectedIndex by remember(dailyCounts, period) { mutableStateOf<Int?>(null) }
    var animateTrigger by remember(dailyCounts, period) { mutableStateOf(isReducedMotion) }
    LaunchedEffect(dailyCounts, period, isReducedMotion) {
        animateTrigger = true
    }

    val barGrowth by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0.05f,
        animationSpec = if (isReducedMotion) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = MotionSpecs.DurationStandard, easing = MotionSpecs.EasingStandard)
        },
        label = "BarGrowth"
    )

    val selectedItem = selectedIndex?.let { dailyCounts.getOrNull(it) }
    val inspectionText = when {
        selectedItem != null -> {
            val base = "${formatInspectDate(selectedItem.date)} · ${formatEntryCount(selectedItem.count)}"
            if (selectedItem.totalDurationMs > 0L) {
                "$base · ${formatDetailedDuration(selectedItem.totalDurationMs)}"
            } else {
                base
            }
        }
        peakCount > 0 -> "Tap or hold a bar to inspect · Peak $peakDay (${formatEntryCount(peakCount)})"
        else -> "Tap or hold a bar to inspect daily activity"
    }

    val periodLabel = if (period == TimePeriod.WEEK) "this week" else "this month"
    val accessibilityDesc = buildString {
        append("Recording cadence chart. Total $totalEntries entries $periodLabel")
        if (peakCount > 0) append(", highest on $peakDay with $peakCount entries")
        if (selectedItem != null) {
            append(". Selected: ${formatInspectDate(selectedItem.date)}, ${formatEntryCount(selectedItem.count)}")
        }
    }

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

    Column(
        modifier = containerModifier.semantics { contentDescription = accessibilityDesc }
    ) {
        Text(
            text = "Recording Cadence",
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))

        Text(
            text = inspectionText,
            color = if (selectedItem != null) colors.primary else colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.tabularNumbers().copy(fontSize = 13.sp),
            fontWeight = if (selectedItem != null) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceMd))

        if (dailyCounts.isEmpty() || totalEntries == 0) {
            val emptyMessage = if (period == TimePeriod.WEEK) {
                "No entries recorded this week"
            } else {
                "No entries recorded this month"
            }
            Text(
                text = emptyMessage,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = Spacing.SpaceMd)
            )
        } else {
            val maxCount = (dailyCounts.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
            val primaryColor = colors.primary
            val mutedBarColor = colors.primary.copy(alpha = 0.28f)
            val zeroTickColor = colors.divider
            val guideColor = colors.divider.copy(alpha = 0.7f)
            val textSecondaryArgb = colors.textSecondary.toArgb()
            val textPrimaryArgb = colors.primary.toArgb()
            val labelPaint = remember {
                android.graphics.Paint().apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .chartSlotInspection(
                        key = dailyCounts to period,
                        slotCount = dailyCounts.size,
                        selectedIndex = selectedIndex,
                        haptics = haptics,
                        onSelect = { selectedIndex = it }
                    )
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val labelPx = labelFontSize.toPx()
                val bottomLabelPadding = labelPx + 10.dp.toPx()
                val topPadding = labelPx + 8.dp.toPx()
                val chartHeight = (canvasHeight - bottomLabelPadding - topPadding).coerceAtLeast(24.dp.toPx())
                val baselineY = topPadding + chartHeight

                // Subtle baseline hairline
                drawLine(
                    color = guideColor,
                    start = Offset(0f, baselineY),
                    end = Offset(canvasWidth, baselineY),
                    strokeWidth = 1.dp.toPx()
                )

                val count = dailyCounts.size
                val slotWidth = canvasWidth / count
                val barWidth = (slotWidth * 0.56f).coerceAtMost(26.dp.toPx()).coerceAtLeast(5.dp.toPx())

                for (i in 0 until count) {
                    val item = dailyCounts[i]
                    val isSelected = selectedIndex == i
                    val hasSelection = selectedIndex != null

                    val targetBarHeight = if (item.count > 0) {
                        ((item.count.toFloat() / maxCount.toFloat()) * chartHeight).coerceAtLeast(6.dp.toPx())
                    } else {
                        3.dp.toPx()
                    }
                    val barHeight = if (item.count > 0) targetBarHeight * barGrowth else targetBarHeight

                    val left = (i * slotWidth) + (slotWidth - barWidth) / 2f
                    val centerX = left + (barWidth / 2f)
                    val top = baselineY - barHeight

                    if (isSelected) {
                        drawLine(
                            color = guideColor,
                            start = Offset(centerX, topPadding),
                            end = Offset(centerX, baselineY),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val barColor = when {
                        item.count == 0 -> if (isSelected) primaryColor.copy(alpha = 0.5f) else zeroTickColor
                        isSelected -> primaryColor
                        hasSelection -> mutedBarColor
                        else -> primaryColor.copy(alpha = 0.86f)
                    }

                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )

                    // Count label above selected bar, or peak bar in Week mode when nothing is selected
                    val showCountAbove = item.count > 0 && (isSelected || (!hasSelection && item.count == maxCount && period == TimePeriod.WEEK))
                    if (showCountAbove) {
                        drawIntoCanvas { canvas ->
                            labelPaint.color = if (isSelected) textPrimaryArgb else textSecondaryArgb
                            labelPaint.textSize = labelPx
                            labelPaint.isFakeBoldText = isSelected
                            canvas.nativeCanvas.drawText(
                                "${item.count}",
                                centerX,
                                (top - 5.dp.toPx()).coerceAtLeast(labelPx),
                                labelPaint
                            )
                        }
                    }

                    // X-axis date label
                    val showLabel = when (period) {
                        TimePeriod.WEEK -> true
                        TimePeriod.MONTH -> i % 5 == 0 || i == count - 1
                    }

                    if (showLabel) {
                        drawIntoCanvas { canvas ->
                            labelPaint.color = if (isSelected) textPrimaryArgb else textSecondaryArgb
                            labelPaint.textSize = labelPx
                            labelPaint.isFakeBoldText = isSelected
                            canvas.nativeCanvas.drawText(
                                item.dayLabel,
                                centerX,
                                canvasHeight - 4.dp.toPx(),
                                labelPaint
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(Spacing.SpaceMd))

        val avgText = String.format(Locale.US, "%.1f", averagePerDay)
        val footerText = buildString {
            append("Average $avgText / day")
            if (activeStreak > 0) {
                append(" · ${formatDayCount(activeStreak)} streak")
            }
        }
        Text(
            text = footerText,
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.tabularNumbers().copy(fontSize = 13.sp),
            fontWeight = FontWeight.Medium
        )
    }
}
