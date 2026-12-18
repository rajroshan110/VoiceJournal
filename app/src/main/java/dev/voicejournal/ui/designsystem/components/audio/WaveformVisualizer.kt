package dev.voicejournal.ui.designsystem.components.audio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Radius
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WaveformVisualizer(
    amplitudes: List<Byte>,
    progress: Float,
    activeColor: Color = AppTheme.colors.primary,
    inactiveColor: Color = AppTheme.colors.textSecondary.copy(alpha = 0.28f),
    onSeekFraction: ((Float) -> Unit)? = null,
    onScrubChange: ((isScrubbing: Boolean, fraction: Float) -> Unit)? = null,
    isSeekable: Boolean = false,
    showPlayhead: Boolean = false,
    showScrubBubble: Boolean = true,
    durationMs: Long = 0L,
    barHeight: Dp = 32.dp,
    trackKey: Any? = null,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val targetProgress = progress.coerceIn(0f, 1f)
    val animatableProgress = remember(trackKey) { Animatable(targetProgress) }
    val latestTargetProgress by rememberUpdatedState(targetProgress)
    val isDraggingState by rememberUpdatedState(isDragging)

    LaunchedEffect(trackKey) {
        var animJob: Job? = null
        var isSkipGlideActive = false
        var activeSkipGoal = 0f

        snapshotFlow { latestTargetProgress to isDraggingState }
            .collect { (target, dragging) ->
                if (dragging) {
                    animJob?.cancel()
                    isSkipGlideActive = false
                    return@collect
                }

                if (target == 0f && animatableProgress.value > 0f) {
                    animJob?.cancel()
                    isSkipGlideActive = false
                    animatableProgress.snapTo(0f)
                    return@collect
                }

                if (isSkipGlideActive && animJob?.isActive == true && kotlin.math.abs(target - activeSkipGoal) <= 0.025f) {
                    // Keep the in-flight skip glide smooth; don't cancel on routine 60ms ticks
                    return@collect
                }

                val delta = kotlin.math.abs(target - animatableProgress.value)
                animJob?.cancel()
                if (delta > 0.035f) {
                    isSkipGlideActive = true
                    activeSkipGoal = target
                    animJob = launch {
                        animatableProgress.animateTo(
                            targetValue = target,
                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                        )
                        isSkipGlideActive = false
                    }
                } else {
                    isSkipGlideActive = false
                    animJob = launch {
                        animatableProgress.animateTo(
                            targetValue = target,
                            animationSpec = tween(durationMillis = 60, easing = LinearEasing)
                        )
                    }
                }
            }
    }

    val currentFraction = if (isDragging) dragFraction else animatableProgress.value

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight + 4.dp)
            .semantics {
                contentDescription = "Audio Waveform Visualizer"
                stateDescription = "${(currentFraction * 100).toInt()}% played"
                if (isSeekable && onSeekFraction != null) {
                    setProgress { targetProgressVal ->
                        onSeekFraction(targetProgressVal.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .pointerInput(isSeekable, onSeekFraction) {
                if (!isSeekable || onSeekFraction == null) return@pointerInput

                detectTapGestures { offset ->
                    if (size.width > 0) {
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        if (!fraction.isNaN()) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch { animatableProgress.snapTo(fraction) }
                            onSeekFraction(fraction)
                        }
                    }
                }
            }
            .pointerInput(isSeekable, onSeekFraction, onScrubChange) {
                if (!isSeekable || onSeekFraction == null) return@pointerInput

                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (size.width > 0) {
                            isDragging = true
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            if (!frac.isNaN()) {
                                dragFraction = frac
                                lastHapticBucket = (frac * 10f).toInt()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onScrubChange?.invoke(true, frac)
                            }
                        }
                    },
                    onDragEnd = {
                        if (isDragging) {
                            val committed = dragFraction
                            if (!committed.isNaN()) {
                                coroutineScope.launch {
                                    animatableProgress.snapTo(committed)
                                    isDragging = false
                                }
                                onSeekFraction(committed)
                            } else {
                                isDragging = false
                            }
                            lastHapticBucket = -1
                            onScrubChange?.invoke(false, committed)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        lastHapticBucket = -1
                        onScrubChange?.invoke(false, currentFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        if (size.width > 0) {
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            if (!frac.isNaN()) {
                                dragFraction = frac
                                val bucket = (frac * 10f).toInt()
                                if (bucket != lastHapticBucket) {
                                    lastHapticBucket = bucket
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onScrubChange?.invoke(true, frac)
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clipToBounds()
        ) {
            if (amplitudes.isEmpty()) return@Canvas

            val barCount = amplitudes.size
            val totalWidth = size.width
            val maxH = size.height
            val step = totalWidth / barCount
            val barWidth = (step * 0.52f).coerceIn(1.5.dp.toPx(), 3.dp.toPx())
            val minBarHeight = 3.dp.toPx()
            val playheadX = (currentFraction * totalWidth).coerceIn(0f, totalWidth)

            // 1. Inactive bars (full width)
            drawWaveformBars(
                amplitudes = amplitudes,
                step = step,
                barWidth = barWidth,
                maxH = maxH,
                minBarHeight = minBarHeight,
                color = inactiveColor
            )

            // 2. Active bars (sub-pixel clipped to playheadX)
            if (playheadX > 0.5f) {
                clipRect(left = 0f, top = 0f, right = playheadX, bottom = maxH) {
                    drawWaveformBars(
                        amplitudes = amplitudes,
                        step = step,
                        barWidth = barWidth,
                        maxH = maxH,
                        minBarHeight = minBarHeight,
                        color = activeColor
                    )
                }
            }

            // 3. Precision Playhead Needle
            if (showPlayhead || isDragging) {
                val needleWidth = if (isDragging) 2.dp.toPx() else 1.5.dp.toPx()
                val needleX = playheadX.coerceIn(needleWidth / 2f, (totalWidth - needleWidth / 2f).coerceAtLeast(needleWidth / 2f))
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(needleX - needleWidth / 2f, 0f),
                    size = Size(needleWidth, maxH),
                    cornerRadius = CornerRadius(needleWidth / 2f, needleWidth / 2f)
                )

                val capRadius = if (isDragging) 3.dp.toPx() else 2.2.dp.toPx()
                drawCircle(
                    color = activeColor,
                    radius = capRadius,
                    center = Offset(needleX, capRadius)
                )
            }
        }

        // 4. Floating Scrub Timestamp Bubble
        if (isDragging && showScrubBubble && durationMs > 0L) {
            val scrubMs = (dragFraction * durationMs).toLong().coerceIn(0L, durationMs)
            val sec = (scrubMs / 1000L).toInt()
            val label = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)
            val bubbleWidthPx = with(density) { 52.dp.toPx() }
            val rawX = (dragFraction * maxWidthPx) - (bubbleWidthPx / 2f)
            val clampedX = rawX.coerceIn(0f, (maxWidthPx - bubbleWidthPx).coerceAtLeast(0f))
            val offsetY = with(density) { (-barHeight / 2 - 16.dp).toPx().roundToInt() }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(clampedX.roundToInt(), offsetY) }
                    .background(colors.surface, RoundedCornerShape(Radius.RadiusPill))
                    .border(1.dp, colors.border, RoundedCornerShape(Radius.RadiusPill))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    maxLines = 1
                )
            }
        }
    }
}

private fun DrawScope.drawWaveformBars(
    amplitudes: List<Byte>,
    step: Float,
    barWidth: Float,
    maxH: Float,
    minBarHeight: Float,
    color: Color
) {
    val verticalInset = 3.dp.toPx()
    val usableHeight = (maxH - verticalInset * 2f).coerceAtLeast(minBarHeight)
    val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
    val centerOffset = (step - barWidth) / 2f

    amplitudes.forEachIndexed { index, ampByte ->
        val rawAmp = ampByte.toInt().coerceIn(10, 100)
        val barH = ((rawAmp / 100f) * usableHeight).coerceAtLeast(minBarHeight)
        val x = index * step + centerOffset
        val y = (maxH - barH) / 2f

        drawRoundRect(
            color = color,
            topLeft = Offset(x, y),
            size = Size(barWidth, barH),
            cornerRadius = radius
        )
    }
}
