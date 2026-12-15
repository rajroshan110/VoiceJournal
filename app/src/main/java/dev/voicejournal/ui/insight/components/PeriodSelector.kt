package dev.voicejournal.ui.insight.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.usecase.TimePeriod
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

@Composable
fun PeriodSelector(
    selectedPeriod: TimePeriod,
    onPeriodSelect: (TimePeriod) -> Unit,
    modifier: Modifier = Modifier,
    dateRangeLabel: String = ""
) {
    val colors = AppTheme.colors
    val isReducedMotion = rememberIsReducedMotion()
    val periods = TimePeriod.entries
    val selectedIndex = periods.indexOf(selectedPeriod).coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(Radius.RadiusPill))
                .background(colors.surfaceVariant)
                .border(1.dp, colors.divider, RoundedCornerShape(Radius.RadiusPill))
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / periods.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = if (isReducedMotion) {
                    tween(durationMillis = 0)
                } else {
                    tween(durationMillis = MotionSpecs.DurationFast, easing = MotionSpecs.EasingStandard)
                },
                label = "PeriodIndicatorOffset"
            )

            // Sliding tonal pill indicator
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(Radius.RadiusPill))
                    .background(colors.primary)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                periods.forEach { period ->
                    val isSelected = period == selectedPeriod
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) colors.onPrimary else colors.textSecondary,
                        animationSpec = tween(durationMillis = if (isReducedMotion) 0 else MotionSpecs.DurationFast),
                        label = "PeriodTextColor"
                    )
                    val label = when (period) {
                        TimePeriod.WEEK -> "Week"
                        TimePeriod.MONTH -> "Month"
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(Radius.RadiusPill))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onPeriodSelect(period) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (dateRangeLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
            AnimatedContent(
                targetState = dateRangeLabel,
                transitionSpec = {
                    fadeIn(tween(MotionSpecs.DurationFast)) togetherWith fadeOut(tween(MotionSpecs.DurationInstant))
                },
                label = "DateRangeSubtitle"
            ) { label ->
                Text(
                    text = label,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
