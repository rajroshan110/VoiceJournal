package dev.voicejournal.ui.journal.components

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.motion.NavigationMotion
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

@Composable
fun JournalFeedSkeleton(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }

    val brush = if (isReducedMotion) {
        SolidColor(colors.surfaceVariant.copy(alpha = 0.6f))
    } else {
        val transition = rememberInfiniteTransition(label = "journalShimmer")
        val translateAnim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1000f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = MotionSpecs.DurationShimmer, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "journalShimmerTranslate"
        )
        Brush.linearGradient(
            colors = listOf(
                colors.surfaceVariant.copy(alpha = 0.6f),
                colors.divider.copy(alpha = 0.8f),
                colors.surfaceVariant.copy(alpha = 0.6f)
            ),
            start = Offset(translateAnim - 200f, translateAnim - 200f),
            end = Offset(translateAnim, translateAnim)
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = Spacing.SpaceXs)
    ) {
        // Section header placeholder + rule
        Box(
            modifier = Modifier
                .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceXs)
                .width(72.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(Radius.RadiusXs))
                .background(brush)
        )
        HorizontalDivider(
            color = colors.sectionDivider,
            modifier = Modifier.padding(horizontal = Spacing.SpaceLg)
        )

        repeat(4) { index ->
            ShimmerSkeletonCard(showAudio = index % 2 == 0, sharedBrush = brush)
            if (index < 3) {
                HorizontalDivider(
                    color = colors.divider,
                    modifier = Modifier.padding(horizontal = Spacing.SpaceLg)
                )
            }
        }
    }
}

@Composable
fun ShimmerSkeletonCard(
    modifier: Modifier = Modifier,
    showAudio: Boolean = true,
    sharedBrush: Brush? = null
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }

    val brush = sharedBrush ?: if (isReducedMotion) {
        SolidColor(colors.surfaceVariant.copy(alpha = 0.6f))
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val translateAnim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1000f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = MotionSpecs.DurationShimmer, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerTranslate"
        )
        Brush.linearGradient(
            colors = listOf(
                colors.surfaceVariant.copy(alpha = 0.6f),
                colors.divider.copy(alpha = 0.8f),
                colors.surfaceVariant.copy(alpha = 0.6f)
            ),
            start = Offset(translateAnim - 200f, translateAnim - 200f),
            end = Offset(translateAnim, translateAnim)
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(Radius.RadiusXs))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(Radius.RadiusXs))
                    .background(brush)
            )
        }

        Spacer(modifier = Modifier.height(Spacing.SpaceXs))

        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(16.dp)
                .clip(RoundedCornerShape(Radius.RadiusXs))
                .background(brush)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .height(13.dp)
                .clip(RoundedCornerShape(Radius.RadiusXs))
                .background(brush)
        )

        if (showAudio) {
            Spacer(modifier = Modifier.height(Spacing.SpaceXs))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(Radius.RadiusPill))
                    .background(brush)
            )
        }

        Spacer(modifier = Modifier.height(Spacing.SpaceXs))

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(Radius.RadiusXs))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .width(58.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(Radius.RadiusXs))
                    .background(brush)
            )
        }
    }
}
