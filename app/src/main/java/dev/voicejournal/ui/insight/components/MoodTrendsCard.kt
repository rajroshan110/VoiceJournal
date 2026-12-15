package dev.voicejournal.ui.insight.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.domain.usecase.DailyMoodPoint
import dev.voicejournal.domain.usecase.MoodMetric
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import java.util.Locale

private val EMOJI_LEVELS = listOf(
    "😊" to 5.0f,
    "😌" to 4.0f,
    "😔" to 3.0f,
    "😤" to 2.0f,
    "😡" to 1.0f
)

private val MOOD_NAMES = mapOf(
    "😊" to "Happy",
    "😌" to "Peaceful",
    "😔" to "Sad",
    "😤" to "Frustrated",
    "😡" to "Angry"
)

private fun emojiToScore(emoji: String): Float {
    return when (emoji) {
        "😊" -> 5.0f
        "😌" -> 4.0f
        "😔" -> 3.0f
        "😤" -> 2.0f
        "😡" -> 1.0f
        else -> 5.0f
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodTrendsCard(
    dominantMood: MoodMetric?,
    moodDistribution: List<MoodMetric>,
    dailyMoodPoints: List<DailyMoodPoint> = emptyList(),
    modifier: Modifier = Modifier,
    useCardSurface: Boolean = false
) {
    val colors = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val emojiFontSize = MaterialTheme.typography.bodyMedium.fontSize
    val labelFontSize = MaterialTheme.typography.labelSmall.fontSize

    var selectedIndex by remember(dailyMoodPoints) { mutableStateOf<Int?>(null) }
    val selectedPoint = selectedIndex?.let { dailyMoodPoints.getOrNull(it) }

    val dominantMoodName = dominantMood?.name ?: "No Data"
    val percentageStr = if (dominantMood != null) String.format(Locale.US, "%.0f", dominantMood.percentage) else "0"
    val accessibilityDesc = buildString {
        append("Mood journey chart. Dominant mood is $dominantMoodName at $percentageStr percent.")
        if (selectedPoint != null) {
            val moodDesc = selectedPoint.dominantEmoji?.let { MOOD_NAMES[it] ?: it } ?: "No entries"
            append(" Selected ${formatInspectDate(selectedPoint.date)}: $moodDesc.")
        }
    }

    val inspectionText = when {
        selectedPoint != null && selectedPoint.entryEmojis.isNotEmpty() -> {
            val dominant = selectedPoint.dominantEmoji ?: selectedPoint.entryEmojis.first()
            val moodLabel = MOOD_NAMES[dominant] ?: "Logged"
            val emojis = selectedPoint.entryEmojis.distinct().joinToString(" ")
            "${formatInspectDate(selectedPoint.date)} · $moodLabel $emojis"
        }
        selectedPoint != null -> "${formatInspectDate(selectedPoint.date)} · No entries"
        dominantMood != null -> "Mostly ${dominantMood.emoji} ${dominantMood.name} ($percentageStr%) · Tap curve to inspect"
        else -> "Moods from your voice entries will appear here"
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
            text = "Mood Journey",
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))

        Text(
            text = inspectionText,
            color = if (selectedPoint != null) colors.primary else colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.tabularNumbers().copy(fontSize = 13.sp),
            fontWeight = if (selectedPoint != null) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceMd))

        val activePoints = dailyMoodPoints.filter { it.entryEmojis.isNotEmpty() }
        if (dailyMoodPoints.isEmpty() || activePoints.isEmpty()) {
            Text(
                text = "No mood data recorded for this period",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = Spacing.SpaceMd)
            )
        } else {
            val primaryColor = colors.primary
            val groundColor = if (useCardSurface) colors.surface else colors.background
            val dividerColor = colors.divider
            val textSecondaryArgb = colors.textSecondary.toArgb()
            val textPrimaryArgb = colors.primary.toArgb()
            val leftMarginPx = with(LocalDensity.current) { 36.dp.toPx() }
            val emojiPaint = remember {
                android.graphics.Paint().apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
            }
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
                        key = dailyMoodPoints,
                        slotCount = dailyMoodPoints.size,
                        leftMarginPx = leftMarginPx,
                        selectedIndex = selectedIndex,
                        haptics = haptics,
                        onSelect = { selectedIndex = it }
                    )
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val leftMargin = leftMarginPx
                val labelPx = labelFontSize.toPx()
                val bottomPadding = labelPx + 10.dp.toPx()
                val topPadding = 12.dp.toPx()

                val chartWidth = (canvasWidth - leftMargin).coerceAtLeast(1f)
                val chartHeight = (canvasHeight - bottomPadding - topPadding).coerceAtLeast(24.dp.toPx())
                val baselineY = topPadding + chartHeight

                val levelCount = EMOJI_LEVELS.size
                val levelStep = chartHeight / (levelCount - 1)

                // Y-axis emoji markers & subtle horizontal guide lines
                emojiPaint.textSize = emojiFontSize.toPx()
                val emojiCenterOffset = -(emojiPaint.ascent() + emojiPaint.descent()) / 2f
                EMOJI_LEVELS.forEachIndexed { idx, (emoji, _) ->
                    val y = topPadding + (idx * levelStep)
                    drawLine(
                        color = dividerColor.copy(alpha = 0.4f),
                        start = Offset(leftMargin, y),
                        end = Offset(canvasWidth, y),
                        strokeWidth = 0.75.dp.toPx()
                    )
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(
                            emoji,
                            leftMargin / 2f,
                            y + emojiCenterOffset,
                            emojiPaint
                        )
                    }
                }

                fun scoreToY(score: Float): Float {
                    val clamped = score.coerceIn(1.0f, 5.0f)
                    val levelIdx = 5.0f - clamped
                    return topPadding + (levelIdx * levelStep)
                }

                val count = dailyMoodPoints.size
                val slotWidth = chartWidth / count

                data class ActiveNode(val index: Int, val offset: Offset)
                val activeNodes = mutableListOf<ActiveNode>()
                for (i in 0 until count) {
                    val point = dailyMoodPoints[i]
                    val x = leftMargin + (i * slotWidth) + (slotWidth / 2f)
                    if (point.entryEmojis.isNotEmpty()) {
                        val avgScore = point.entryEmojis.map { emojiToScore(it) }.average().toFloat()
                        activeNodes.add(ActiveNode(i, Offset(x, scoreToY(avgScore))))
                    }
                }

                // Selected day vertical guide
                selectedIndex?.let { selIdx ->
                    val selX = leftMargin + (selIdx * slotWidth) + (slotWidth / 2f)
                    drawLine(
                        color = dividerColor,
                        start = Offset(selX, topPadding),
                        end = Offset(selX, baselineY),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (activeNodes.size == 1) {
                    // Single-point baseline so 1-entry periods feel grounded
                    val only = activeNodes.first()
                    drawLine(
                        color = primaryColor.copy(alpha = 0.35f),
                        start = Offset(leftMargin, only.offset.y),
                        end = Offset(canvasWidth, only.offset.y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()), 0f)
                    )
                } else if (activeNodes.size > 1) {
                    val solidPath = Path()
                    val areaPath = Path()
                    val dottedPath = Path()

                    var inRun = false
                    var runStartX = 0f

                    for (k in 0 until activeNodes.size - 1) {
                        val curr = activeNodes[k]
                        val next = activeNodes[k + 1]

                        if (next.index - curr.index == 1) {
                            val midX = (curr.offset.x + next.offset.x) / 2f
                            if (!inRun) {
                                solidPath.moveTo(curr.offset.x, curr.offset.y)
                                areaPath.moveTo(curr.offset.x, baselineY)
                                areaPath.lineTo(curr.offset.x, curr.offset.y)
                                runStartX = curr.offset.x
                                inRun = true
                            }
                            solidPath.cubicTo(
                                midX, curr.offset.y,
                                midX, next.offset.y,
                                next.offset.x, next.offset.y
                            )
                            areaPath.cubicTo(
                                midX, curr.offset.y,
                                midX, next.offset.y,
                                next.offset.x, next.offset.y
                            )
                            if (k == activeNodes.size - 2) {
                                areaPath.lineTo(next.offset.x, baselineY)
                                areaPath.lineTo(runStartX, baselineY)
                                areaPath.close()
                            }
                        } else {
                            if (inRun) {
                                areaPath.lineTo(curr.offset.x, baselineY)
                                areaPath.lineTo(runStartX, baselineY)
                                areaPath.close()
                                inRun = false
                            }
                            dottedPath.moveTo(curr.offset.x, curr.offset.y)
                            dottedPath.lineTo(next.offset.x, next.offset.y)
                        }
                    }

                    // Soft gradient fill under consecutive curve runs
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            startY = topPadding,
                            endY = baselineY
                        )
                    )

                    drawPath(
                        path = solidPath,
                        color = primaryColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    drawPath(
                        path = dottedPath,
                        color = primaryColor.copy(alpha = 0.45f),
                        style = Stroke(
                            width = 1.75.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()), 0f)
                        )
                    )
                }

                // Draw active nodes (with emphasis on selected node)
                activeNodes.forEach { node ->
                    val isSelected = selectedIndex == node.index
                    if (isSelected) {
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.22f),
                            radius = 10.dp.toPx(),
                            center = node.offset
                        )
                    }
                    drawCircle(
                        color = primaryColor,
                        radius = if (isSelected) 5.5.dp.toPx() else 4.dp.toPx(),
                        center = node.offset
                    )
                    drawCircle(
                        color = groundColor,
                        radius = if (isSelected) 2.5.dp.toPx() else 2.dp.toPx(),
                        center = node.offset
                    )
                }

                // X-axis date labels
                for (i in 0 until count) {
                    val point = dailyMoodPoints[i]
                    val x = leftMargin + (i * slotWidth) + (slotWidth / 2f)
                    val isSelected = selectedIndex == i
                    val showLabel = when (count) {
                        in 0..7 -> true
                        else -> i % 5 == 0 || i == count - 1
                    }
                    if (showLabel) {
                        drawIntoCanvas { canvas ->
                            labelPaint.color = if (isSelected) textPrimaryArgb else textSecondaryArgb
                            labelPaint.textSize = labelPx
                            labelPaint.isFakeBoldText = isSelected
                            canvas.nativeCanvas.drawText(
                                point.dayLabel,
                                x,
                                canvasHeight - 4.dp.toPx(),
                                labelPaint
                            )
                        }
                    }
                }
            }
        }

        // Proportional Mood Distribution Strip + Inline Legend
        if (moodDistribution.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Spacing.SpaceMd))
            val weights = listOf(1.0f, 0.55f, 0.30f, 0.16f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(Radius.RadiusPill)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                moodDistribution.take(4).forEachIndexed { idx, mood ->
                    val fraction = (mood.percentage / 100f).coerceAtLeast(0.04f)
                    val alpha = weights.getOrElse(idx) { 0.15f }
                    Box(
                        modifier = Modifier
                            .weight(fraction)
                            .fillMaxHeight()
                            .background(colors.primary.copy(alpha = alpha))
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.SpaceXs))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
            ) {
                moodDistribution.take(4).forEachIndexed { idx, mood ->
                    val pct = String.format(Locale.US, "%.0f%%", mood.percentage)
                    val dotAlpha = weights.getOrElse(idx) { 0.15f }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(Radius.RadiusPill))
                                .background(colors.primary.copy(alpha = dotAlpha))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${mood.emoji} ${mood.name} $pct",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
