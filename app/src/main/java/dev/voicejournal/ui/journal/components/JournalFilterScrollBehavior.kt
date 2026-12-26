package dev.voicejournal.ui.journal.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Clamps the filter bar vertical offset within [-maxHeightPx, 0f].
 */
fun clampFilterOffset(offsetPx: Float, maxHeightPx: Float): Float {
    if (maxHeightPx <= 0f) return 0f
    return offsetPx.coerceIn(-maxHeightPx, 0f)
}

/**
 * Computes the snap target (0f = expanded, -maxHeightPx = collapsed)
 * for the filter bar after a fling or drag ends.
 */
fun computeFilterSnapTarget(
    offsetPx: Float,
    maxHeightPx: Float,
    velocityY: Float = 0f
): Float {
    if (maxHeightPx <= 0f) return 0f
    if (velocityY > 300f) return 0f
    if (velocityY < -300f) return -maxHeightPx
    return if (offsetPx > -maxHeightPx / 2f) 0f else -maxHeightPx
}

@Stable
class JournalFilterScrollState internal constructor(
    private val scope: CoroutineScope,
    initialEnabled: Boolean,
    initialReducedMotion: Boolean,
    private val isAtTop: () -> Boolean,
    private val isPullToRefreshActive: () -> Boolean = { false },
    private val isPaused: () -> Boolean = { false }
) {
    var isEnabled: Boolean by mutableFloatStateEnabledDelegate(initialEnabled)
    var isReducedMotion: Boolean = initialReducedMotion

    var maxHeightPx: Float by mutableFloatStateOf(0f)
    var offsetPx: Float by mutableFloatStateOf(0f)
        private set

    private val snapAnimatable = Animatable(0f)

    val visibleFraction: Float
        get() = if (maxHeightPx <= 0f) 1f else (1f + offsetPx / maxHeightPx).coerceIn(0f, 1f)

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!isEnabled || maxHeightPx <= 0f || isPullToRefreshActive() || isPaused()) return Offset.Zero
            val dy = available.y
            if (dy == 0f) return Offset.Zero

            // When at the top of the list and the filter bar is fully expanded, do not intercept
            // downward pulls (preserves PullToRefreshBox) or tiny upward jitters before the list scrolls.
            if (isAtTop() && offsetPx >= 0f) {
                return Offset.Zero
            }

            val oldOffset = offsetPx
            val newOffset = clampFilterOffset(oldOffset + dy, maxHeightPx)
            val consumed = newOffset - oldOffset
            if (consumed != 0f) {
                offsetPx = newOffset
                scope.launch {
                    if (snapAnimatable.isRunning) {
                        snapAnimatable.snapTo(newOffset)
                    }
                }
            }
            return Offset(0f, consumed)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (!isEnabled || maxHeightPx <= 0f || isPullToRefreshActive() || isPaused()) return Velocity.Zero
            if (offsetPx >= 0f || offsetPx <= -maxHeightPx) return Velocity.Zero
            val effectiveVelocityY = if (available.y != 0f) available.y else consumed.y
            val target = computeFilterSnapTarget(offsetPx, maxHeightPx, effectiveVelocityY)
            if (offsetPx != target) {
                if (isReducedMotion) {
                    offsetPx = target
                } else {
                    snapAnimatable.snapTo(offsetPx)
                    snapAnimatable.animateTo(
                        targetValue = target,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) {
                        offsetPx = value
                    }
                }
            }
            return Velocity.Zero
        }
    }

    fun resetExpanded() {
        if (offsetPx == 0f) return
        if (isReducedMotion) {
            offsetPx = 0f
        } else {
            scope.launch {
                snapAnimatable.snapTo(offsetPx)
                snapAnimatable.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) {
                    offsetPx = value
                }
            }
        }
    }
}

private fun mutableFloatStateEnabledDelegate(initial: Boolean) =
    androidx.compose.runtime.mutableStateOf(initial)

@Composable
fun rememberJournalFilterScrollState(
    isEnabled: Boolean,
    isReducedMotion: Boolean,
    isAtTop: () -> Boolean,
    isPullToRefreshActive: () -> Boolean = { false },
    isPaused: () -> Boolean = { false }
): JournalFilterScrollState {
    val scope = rememberCoroutineScope()
    val state = remember(scope) {
        JournalFilterScrollState(
            scope = scope,
            initialEnabled = isEnabled,
            initialReducedMotion = isReducedMotion,
            isAtTop = isAtTop,
            isPullToRefreshActive = isPullToRefreshActive,
            isPaused = isPaused
        )
    }
    state.isEnabled = isEnabled
    state.isReducedMotion = isReducedMotion
    LaunchedEffect(isEnabled) {
        if (!isEnabled && state.offsetPx != 0f) {
            state.resetExpanded()
        }
    }
    return state
}
