package dev.voicejournal.ui.insight.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

@Composable
fun InsightsShimmerSkeleton(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val shimmerColors = listOf(
        colors.surfaceVariant.copy(alpha = 0.6f),
        colors.divider.copy(alpha = 0.8f),
        colors.surfaceVariant.copy(alpha = 0.6f)
    )

    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = MotionSpecs.DurationShimmer, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslation"
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset.Zero,
        end = Offset(x = translateAnim.value, y = translateAnim.value)
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)
    ) {
        // Period selector pill skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(Radius.RadiusPill))
                .background(brush)
        )

        // Editorial Hero skeleton
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(Radius.RadiusSm))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(Radius.RadiusXs))
                    .background(brush)
            )
        }

        HorizontalDivider(color = colors.sectionDivider)

        // Recording Cadence chart skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(Radius.RadiusMd))
                .background(brush)
        )

        HorizontalDivider(color = colors.sectionDivider)

        // Mood Journey chart skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(Radius.RadiusMd))
                .background(brush)
        )

        HorizontalDivider(color = colors.sectionDivider)

        // Reflection Rhythm strip skeleton
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(Radius.RadiusPill))
                    .background(brush)
            )
            Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(Radius.RadiusSm))
                    .background(brush)
            )
        }
    }
}
