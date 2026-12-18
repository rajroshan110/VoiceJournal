package dev.voicejournal.ui.designsystem.components.audio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.TouchTarget
import java.util.Locale

private fun getPauseIcon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "Pause",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(tintColor)) {
            moveTo(6f, 19f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            horizontalLineTo(6f)
            verticalLineToRelative(14f)
            close()
            moveTo(14f, 5f)
            verticalLineToRelative(14f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            horizontalLineToRelative(-4f)
            close()
        }
    }.build()
}

private fun getReplay5Icon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "Replay5",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(tintColor)) {
            moveTo(11.99f, 5f)
            verticalLineTo(1f)
            lineToRelative(-5f, 5f)
            lineToRelative(5f, 5f)
            verticalLineTo(7f)
            curveToRelative(3.31f, 0f, 6f, 2.69f, 6f, 6f)
            reflectiveCurveToRelative(-2.69f, 6f, -6f, 6f)
            reflectiveCurveToRelative(-6f, -2.69f, -6f, -6f)
            horizontalLineToRelative(-2f)
            curveToRelative(0f, 4.42f, 3.58f, 8f, 8f, 8f)
            reflectiveCurveToRelative(8f, -3.58f, 8f, -8f)
            reflectiveCurveToRelative(-3.58f, -8f, -8f, -8f)
            close()
        }
    }.build()
}

private fun getForward5Icon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "Forward5",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(tintColor)) {
            moveTo(18f, 13f)
            curveToRelative(0f, 3.31f, -2.69f, 6f, -6f, 6f)
            reflectiveCurveToRelative(-6f, -2.69f, -6f, -6f)
            reflectiveCurveToRelative(2.69f, -6f, 6f, -6f)
            verticalLineToRelative(4f)
            lineToRelative(5f, -5f)
            lineToRelative(-5f, -5f)
            verticalLineToRelative(4f)
            curveToRelative(-4.42f, 0f, -8f, 3.58f, -8f, 8f)
            reflectiveCurveToRelative(3.58f, 8f, 8f, 8f)
            reflectiveCurveToRelative(8f, -3.58f, 8f, -8f)
            horizontalLineToRelative(-2f)
            close()
        }
    }.build()
}

private fun formatMillis(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
}

private fun resampleAmplitudes(source: List<Byte>, targetCount: Int): List<Byte> {
    if (source.size == targetCount) return source
    if (source.isEmpty()) {
        return List(targetCount) { i ->
            val subtle = kotlin.math.sin(i.toDouble() * 0.45) * 6 + 22
            subtle.coerceIn(14.0, 32.0).toInt().toByte()
        }
    }
    return List(targetCount) { idx ->
        val srcIdx = (idx * source.size) / targetCount
        source[srcIdx]
    }
}

/**
 * Unified Audio Player Bar (Direction B — Editorial Tape & Studio Detail):
 * - `compact = true`: Whisper-quiet inline Editorial Tape for Journal feed cards.
 * - `compact = false`: Studio Detail stage with live scrub header, -10s/+10s skip, 1x/1.5x/2x speed, and trailing slot.
 */
@Composable
fun UnifiedAudioPlayerBar(
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isAudioError: Boolean = false,
    isActive: Boolean = isPlaying,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    waveformAmplitudes: List<Byte> = emptyList(),
    onPlayPauseClick: () -> Unit,
    onSeekFraction: ((Float) -> Unit)? = null,
    compact: Boolean = true,
    playbackSpeed: Float = 1.0f,
    onCycleSpeed: (() -> Unit)? = null,
    onSkipBackward: (() -> Unit)? = null,
    onSkipForward: (() -> Unit)? = null,
    trackKey: Any? = null,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = AppTheme.colors
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val progress = remember(currentPositionMs, durationMs) {
        if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }

    val effectivePositionMs = if (isScrubbing && durationMs > 0L) {
        (scrubFraction * durationMs).toLong().coerceIn(0L, durationMs)
    } else {
        currentPositionMs
    }

    val showActiveState = isActive || isPlaying || isScrubbing
    val canSeek = onSeekFraction != null && !isBuffering && !isAudioError

    val borderColor by animateColorAsState(
        targetValue = if (showActiveState) colors.primary.copy(alpha = 0.35f) else colors.border.copy(alpha = 0.75f),
        animationSpec = MotionSpecs.tweenFast(),
        label = "AudioBarBorder"
    )

    if (compact) {
        val barAmplitudes = remember(waveformAmplitudes) { resampleAmplitudes(waveformAmplitudes, 48) }
        val durationText = remember(durationMs) { formatMillis(durationMs) }
        val activeTimeText = remember(effectivePositionMs, durationMs) {
            "${formatMillis(effectivePositionMs)} / ${formatMillis(durationMs)}"
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.SpaceX3s)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ComponentDimens.AudioBarMinHeight)
                    .clip(RoundedCornerShape(Radius.RadiusMd))
                    .background(colors.surfaceVariant.copy(alpha = 0.62f))
                    .border(1.dp, borderColor, RoundedCornerShape(Radius.RadiusMd))
                    .padding(horizontal = Spacing.SpaceXs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayPauseCircleButton(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isAudioError = isAudioError,
                    visualSize = 32.dp,
                    onClick = onPlayPauseClick
                )

                Spacer(modifier = Modifier.width(Spacing.SpaceX2s))

                WaveformVisualizer(
                    amplitudes = barAmplitudes,
                    progress = progress,
                    activeColor = colors.primary,
                    inactiveColor = colors.textSecondary.copy(alpha = 0.28f),
                    onSeekFraction = if (canSeek) onSeekFraction else null,
                    onScrubChange = { dragging, frac ->
                        isScrubbing = dragging
                        scrubFraction = frac
                    },
                    isSeekable = canSeek,
                    showPlayhead = showActiveState,
                    showScrubBubble = true,
                    durationMs = durationMs,
                    barHeight = 28.dp,
                    trackKey = trackKey,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(Spacing.SpaceXs))

                AnimatedContent(
                    targetState = showActiveState,
                    transitionSpec = { fadeIn(MotionSpecs.tweenFast()) togetherWith fadeOut(MotionSpecs.tweenFast()) },
                    label = "CompactTimerTransition"
                ) { active ->
                    Text(
                        text = if (active) activeTimeText else durationText,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = if (active) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                    trailingContent()
                }
            }
        }
    } else {
        // Option 1: Progressive Disclosure Tape (NoteDetailScreen)
        // Compact ~52dp strip at rest; expands slim 34dp transport row only when active (Playing or Paused).
        val detailAmplitudes = remember(waveformAmplitudes) { resampleAmplitudes(waveformAmplitudes, 64) }
        val durationText = remember(durationMs) { formatMillis(durationMs) }
        val activeTimeText = remember(effectivePositionMs, durationMs) {
            "${formatMillis(effectivePositionMs)} / ${formatMillis(durationMs)}"
        }
        val showNeedleOrPosition = showActiveState || progress > 0f

        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.RadiusMd))
                .background(colors.surfaceVariant.copy(alpha = 0.62f))
                .border(1.dp, borderColor, RoundedCornerShape(Radius.RadiusMd))
        ) {
            // Primary Strip (~52dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = Spacing.SpaceXs, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayPauseCircleButton(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isAudioError = isAudioError,
                    visualSize = 34.dp,
                    onClick = onPlayPauseClick
                )

                Spacer(modifier = Modifier.width(Spacing.SpaceX2s))

                WaveformVisualizer(
                    amplitudes = detailAmplitudes,
                    progress = progress,
                    activeColor = colors.primary,
                    inactiveColor = colors.textSecondary.copy(alpha = 0.28f),
                    onSeekFraction = if (canSeek) onSeekFraction else null,
                    onScrubChange = { dragging, frac ->
                        isScrubbing = dragging
                        scrubFraction = frac
                    },
                    isSeekable = canSeek,
                    showPlayhead = showNeedleOrPosition,
                    showScrubBubble = true,
                    durationMs = durationMs,
                    barHeight = 32.dp,
                    trackKey = trackKey,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(Spacing.SpaceXs))

                AnimatedContent(
                    targetState = showNeedleOrPosition,
                    transitionSpec = { fadeIn(MotionSpecs.tweenFast()) togetherWith fadeOut(MotionSpecs.tweenFast()) },
                    label = "DetailTimerTransition"
                ) { showActiveTimer ->
                    Text(
                        text = if (showActiveTimer) activeTimeText else durationText,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        fontWeight = if (showActiveTimer) FontWeight.Medium else FontWeight.Normal,
                        color = if (showActiveTimer) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                    trailingContent()
                }
            }

            // Slim Expandable Transport Footer (only visible when active: Playing or Paused)
            AnimatedVisibility(
                visible = isActive,
                enter = expandVertically(MotionSpecs.tweenFast()) + fadeIn(MotionSpecs.tweenFast()),
                exit = shrinkVertically(MotionSpecs.tweenFast()) + fadeOut(MotionSpecs.tweenFast())
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = colors.divider.copy(alpha = 0.5f),
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = Spacing.SpaceXs)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 36.dp)
                            .padding(horizontal = Spacing.SpaceMd, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                    ) {
                        if (onSkipBackward != null) {
                            SkipTransportButton(
                                secondsLabel = "5",
                                contentDesc = "Rewind 5 seconds",
                                icon = getReplay5Icon(colors.textPrimary),
                                textColor = colors.textPrimary,
                                enabled = !isAudioError,
                                onClick = onSkipBackward
                            )
                        }

                        if (onSkipForward != null) {
                            SkipTransportButton(
                                secondsLabel = "5",
                                contentDesc = "Fast forward 5 seconds",
                                icon = getForward5Icon(colors.textPrimary),
                                textColor = colors.textPrimary,
                                enabled = !isAudioError,
                                onClick = onSkipForward
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        if (onCycleSpeed != null) {
                            val speedLabel = when {
                                kotlin.math.abs(playbackSpeed - 1.25f) < 0.01f -> "1.25x"
                                kotlin.math.abs(playbackSpeed - 1.5f) < 0.01f -> "1.5x"
                                kotlin.math.abs(playbackSpeed - 1.75f) < 0.01f -> "1.75x"
                                kotlin.math.abs(playbackSpeed - 2.0f) < 0.01f -> "2x"
                                else -> "1x"
                            }
                            val isAccelerated = playbackSpeed != 1.0f
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 44.dp, minHeight = 28.dp)
                                    .clip(RoundedCornerShape(Radius.RadiusPill))
                                    .background(if (isAccelerated) colors.primaryContainer else colors.surface.copy(alpha = 0.7f))
                                    .border(
                                        width = 1.dp,
                                        color = if (isAccelerated) colors.primary.copy(alpha = 0.45f) else colors.border,
                                        shape = RoundedCornerShape(Radius.RadiusPill)
                                    )
                                    .clickable(onClick = onCycleSpeed)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Playback speed $speedLabel"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isAccelerated) colors.primary else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayPauseCircleButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    isAudioError: Boolean,
    visualSize: Dp,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val playButtonDesc = when {
        isBuffering -> "Audio buffering"
        isAudioError -> "Audio playback error"
        isPlaying -> "Pause audio track"
        else -> "Play audio track"
    }

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = TouchTarget.MinTouchTargetSize, minHeight = TouchTarget.MinTouchTargetSize)
            .semantics {
                role = Role.Button
                contentDescription = playButtonDesc
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                isBuffering -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(IconSize.IconMd),
                        color = colors.onPrimary,
                        strokeWidth = 2.dp
                    )
                }
                isAudioError -> {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }
                isPlaying -> {
                    Icon(
                        imageVector = getPauseIcon(colors.onPrimary),
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }
            }
        }
    }
}

@Composable
private fun SkipTransportButton(
    secondsLabel: String,
    contentDesc: String,
    icon: ImageVector,
    textColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = TouchTarget.MinTouchTargetSize)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = contentDesc
            },
        contentAlignment = Alignment.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = secondsLabel,
                style = MaterialTheme.typography.labelSmall.tabularNumbers().copy(
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = textColor,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
