package dev.voicejournal.ui.navigation

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.voicejournal.domain.model.LocalNavigationBarConfig
import dev.voicejournal.domain.model.NavigationBarConfig
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Spacing

val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

@Stable
class BottomNavScrollState internal constructor(
    private val hideThresholdPx: Float,
    private val showThresholdPx: Float,
    initialDisableAutoHide: Boolean
) {
    var disableAutoHide: Boolean by mutableStateOf(initialDisableAutoHide)
        internal set

    var isVisible: Boolean by mutableStateOf(true)
        private set

    var visibilityFraction: Float by mutableFloatStateOf(1f)
        internal set

    private var accumulatedDeltaY: Float = 0f

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (disableAutoHide) {
                if (!isVisible) isVisible = true
                accumulatedDeltaY = 0f
                return Offset.Zero
            }

            // Only react to actual scroll consumption by child scrollables so non-scrollable
            // screens or lists that fit in the viewport never hide the navigation bar.
            val dy = consumed.y
            if (dy == 0f) return Offset.Zero

            if (dy < 0f) {
                // Scrolling down (content moves up)
                if (accumulatedDeltaY > 0f) accumulatedDeltaY = 0f
                accumulatedDeltaY += dy
                if (-accumulatedDeltaY > hideThresholdPx && isVisible) {
                    isVisible = false
                    accumulatedDeltaY = 0f
                }
            } else {
                // Scrolling up (content moves down)
                if (accumulatedDeltaY < 0f) accumulatedDeltaY = 0f
                accumulatedDeltaY += dy
                if (accumulatedDeltaY > showThresholdPx && !isVisible) {
                    isVisible = true
                    accumulatedDeltaY = 0f
                }
            }

            return Offset.Zero
        }
    }

    fun resetVisible() {
        isVisible = true
        accumulatedDeltaY = 0f
    }
}

@Composable
fun rememberBottomNavScrollState(
    disableAutoHide: Boolean,
    isReducedMotion: Boolean
): BottomNavScrollState {
    val density = LocalDensity.current
    val hideThresholdPx = with(density) { 16.dp.toPx() }
    val showThresholdPx = with(density) { 6.dp.toPx() }

    val state = remember(hideThresholdPx, showThresholdPx) {
        BottomNavScrollState(
            hideThresholdPx = hideThresholdPx,
            showThresholdPx = showThresholdPx,
            initialDisableAutoHide = disableAutoHide
        )
    }

    state.disableAutoHide = disableAutoHide
    if (disableAutoHide && !state.isVisible) {
        state.resetVisible()
    }

    val targetFraction = if (disableAutoHide || state.isVisible) 1f else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (isReducedMotion) {
            snap()
        } else {
            spring(stiffness = Spring.StiffnessMediumLow)
        },
        label = "bottom_nav_visibility"
    )
    state.visibilityFraction = animatedFraction

    return state
}

@Composable
fun BottomNavHostOverlay(
    navController: NavController,
    scrollState: BottomNavScrollState,
    modifier: Modifier = Modifier,
    configOverride: NavigationBarConfig? = null,
    selectedPositionFloat: Float? = null,
    onTabIndexSelected: ((Int) -> Unit)? = null,
    onJournalReselected: (() -> Unit)? = null,
    floatingActionButton: (@Composable () -> Unit)? = null,
    snackbarHost: (@Composable () -> Unit)? = null,
    content: @Composable (bottomContentClearance: Dp) -> Unit
) {
    val config = configOverride ?: LocalNavigationBarConfig.current
    val isCompactLandscape = AppTheme.windowInfo.isCompactLandscape
    val density = LocalDensity.current
    val navBarInsetsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val navBarHeight = if (!config.isGlassEnabled) {
        if (isCompactLandscape) 56.dp else 80.dp
    } else {
        val baseHeight = if (isCompactLandscape) 52.dp else 64.dp
        val capsuleHeight = baseHeight * (config.heightPercent.coerceIn(60, 150) / 100f)
        capsuleHeight + config.bottomMarginDp.coerceAtLeast(0).dp
    }

    val totalNavHeight = navBarHeight + navBarInsetsBottom
    val bottomContentClearance = totalNavHeight + Spacing.SpaceMd
    val totalNavHeightPx = with(density) { totalNavHeight.toPx() }

    val hazeState = rememberHazeState()

    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState)
            ) {
                content(bottomContentClearance)
            }

            if (snackbarHost != null) {
                val snackbarBottomOffset = lerp(
                    start = navBarInsetsBottom + Spacing.SpaceMd,
                    stop = totalNavHeight + Spacing.SpaceXs,
                    fraction = scrollState.visibilityFraction
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = snackbarBottomOffset)
                ) {
                    snackbarHost()
                }
            }

            if (floatingActionButton != null) {
                val fabBottomOffset = lerp(
                    start = navBarInsetsBottom + Spacing.SpaceLg,
                    stop = totalNavHeight + Spacing.SpaceMd,
                    fraction = scrollState.visibilityFraction
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = Spacing.SpaceLg, bottom = fabBottomOffset)
                ) {
                    floatingActionButton()
                }
            }

            BottomNavBar(
                navController = navController,
                configOverride = configOverride,
                selectedPositionFloat = selectedPositionFloat,
                onTabIndexSelected = onTabIndexSelected,
                onJournalReselected = onJournalReselected,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        translationY = (1f - scrollState.visibilityFraction) * totalNavHeightPx
                    }
            )
        }
    }
}
