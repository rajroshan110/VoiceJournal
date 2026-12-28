package dev.voicejournal.ui.navigation

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.voicejournal.domain.model.LocalNavigationBarConfig
import dev.voicejournal.domain.model.NavigationBarConfig
import dev.voicejournal.ui.designsystem.motion.NavigationMotion
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private const val GLASS_HORIZONTAL_PADDING_DP = 12f
private const val NOMINAL_NAV_BUTTON_WIDTH_DP = 76f
private const val MIN_NAV_BUTTON_WIDTH_DP = 64f

/**
 * Calculates the 100% baseline capsule width in dp at [buttonSpacingDp], capped by [availableWidthDp].
 * At the default 20dp spacing for 3 tabs, 100% equals 280dp.
 */
fun calculateGlassNominalWidthDp(
    availableWidthDp: Float,
    buttonSpacingDp: Int,
    totalButtons: Int
): Float {
    if (totalButtons <= 0 || availableWidthDp <= 0f) return 0f
    val spacing = buttonSpacingDp.coerceAtLeast(0).toFloat()
    val desired = GLASS_HORIZONTAL_PADDING_DP +
        (totalButtons * NOMINAL_NAV_BUTTON_WIDTH_DP) +
        ((totalButtons - 1) * spacing)
    return desired.coerceAtMost(availableWidthDp)
}

/**
 * Calculates the target capsule width in dp from the interdependent [maxWidthPercent]
 * and [buttonSpacingDp] settings.
 */
fun calculateGlassTargetWidthDp(
    availableWidthDp: Float,
    maxWidthPercent: Int,
    buttonSpacingDp: Int,
    totalButtons: Int
): Float {
    val nominal = calculateGlassNominalWidthDp(availableWidthDp, buttonSpacingDp, totalButtons)
    return nominal * (maxWidthPercent.coerceIn(0, 100) / 100f)
}

/**
 * Calculates how many navigation buttons can fit inside the glass capsule
 * given [availableWidthDp], [maxWidthPercent], [buttonSpacingDp], and [totalButtons].
 * Buttons that do not fit within the constrained capsule width are hidden.
 */
fun calculateVisibleNavButtonCount(
    availableWidthDp: Float,
    maxWidthPercent: Int,
    buttonSpacingDp: Int,
    totalButtons: Int
): Int {
    if (totalButtons <= 0 || availableWidthDp <= 0f || maxWidthPercent <= 0) return 0
    val targetWidthDp = calculateGlassTargetWidthDp(
        availableWidthDp = availableWidthDp,
        maxWidthPercent = maxWidthPercent,
        buttonSpacingDp = buttonSpacingDp,
        totalButtons = totalButtons
    )
    val spacing = buttonSpacingDp.coerceAtLeast(0).toFloat()
    for (count in totalButtons downTo 1) {
        val minRequired = GLASS_HORIZONTAL_PADDING_DP +
            (count * MIN_NAV_BUTTON_WIDTH_DP) +
            ((count - 1) * spacing)
        if (minRequired <= targetWidthDp + 0.5f) {
            return count
        }
    }
    return 0
}

private val BookIcon: ImageVector = ImageVector.Builder(
    name = "Book",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(18f, 2f)
        horizontalLineTo(6f)
        curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
        verticalLineToRelative(16f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(12f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
        verticalLineTo(4f)
        curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
        close()
        moveTo(6f, 4f)
        horizontalLineToRelative(5f)
        verticalLineToRelative(8f)
        lineTo(8.5f, 10.5f)
        lineTo(6f, 12f)
        verticalLineTo(4f)
        close()
    }
}.build()

private val CalendarIcon: ImageVector = ImageVector.Builder(
    name = "CalendarToday",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(20f, 3f)
        horizontalLineToRelative(-1f)
        verticalLineTo(1f)
        horizontalLineToRelative(-2f)
        verticalLineToRelative(2f)
        horizontalLineTo(7f)
        verticalLineTo(1f)
        horizontalLineTo(5f)
        verticalLineToRelative(2f)
        horizontalLineTo(4f)
        curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
        verticalLineToRelative(16f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(16f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
        verticalLineTo(5f)
        curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
        close()
        moveTo(20f, 21f)
        horizontalLineTo(4f)
        verticalLineTo(8f)
        horizontalLineToRelative(16f)
        verticalLineToRelative(13f)
        close()
    }
}.build()

private val AnalyticsIcon: ImageVector = ImageVector.Builder(
    name = "Analytics",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(19f, 3f)
        horizontalLineTo(5f)
        curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
        verticalLineToRelative(14f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(14f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
        verticalLineTo(5f)
        curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
        close()
        moveTo(9f, 17f)
        horizontalLineTo(7f)
        verticalLineToRelative(-5f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(5f)
        close()
        moveTo(13f, 17f)
        horizontalLineToRelative(-2f)
        verticalLineTo(7f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(10f)
        close()
        moveTo(17f, 17f)
        horizontalLineToRelative(-2f)
        verticalLineToRelative(-7f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(7f)
        close()
    }
}.build()

@Composable
fun BottomNavBar(
    navController: NavController? = null,
    modifier: Modifier = Modifier,
    configOverride: NavigationBarConfig? = null,
    isPreview: Boolean = false,
    selectedPositionFloat: Float? = null,
    onTabIndexSelected: ((Int) -> Unit)? = null,
    onJournalReselected: (() -> Unit)? = null
) {
    val config = configOverride ?: LocalNavigationBarConfig.current
    val items = listOf(Screen.Journal, Screen.Calendar, Screen.Insight)
    val navBackStackEntry = navController?.currentBackStackEntryAsState()?.value
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Journal.route
    val colors = AppTheme.colors
    val isCompactLandscape = AppTheme.windowInfo.isCompactLandscape
    val context = LocalContext.current
    val density = LocalDensity.current
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }

    val selectedIndexFromRoute = if (selectedPositionFloat != null) {
        selectedPositionFloat.roundToInt().coerceIn(0, items.lastIndex)
    } else {
        items.indexOfFirst { isRouteSelected(it, currentRoute) }.coerceAtLeast(0)
    }

    val onSelectTab: (Int) -> Unit = { index ->
        val screen = items[index]
        val isSelected = index == selectedIndexFromRoute
        if (onTabIndexSelected != null) {
            if (isSelected && screen is Screen.Journal) {
                onJournalReselected?.invoke()
            } else {
                onTabIndexSelected(index)
            }
        } else if (isSelected) {
            if (screen is Screen.Journal) {
                onJournalReselected?.invoke()
            }
        } else if (navController != null) {
            val targetRoute = when (screen) {
                is Screen.Journal -> Screen.MainTabs.createRoute(tab = 0)
                is Screen.Calendar -> Screen.MainTabs.createRoute(tab = 1)
                is Screen.Insight -> Screen.MainTabs.createRoute(tab = 2)
                else -> screen.route
            }
            navController.navigate(targetRoute) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    if (!config.isGlassEnabled) {
        NavigationBar(
            containerColor = colors.secondaryBackground,
            tonalElevation = 0.dp,
            windowInsets = if (isPreview) WindowInsets(0, 0, 0, 0) else WindowInsets.navigationBars,
            modifier = if (isCompactLandscape) modifier.height(56.dp) else modifier
        ) {
            items.forEachIndexed { index, screen ->
                val isSelected = index == selectedIndexFromRoute
                val (icon, label) = navItemMeta(screen)

                NavigationBarItem(
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            modifier = Modifier.size(IconSize.IconLg)
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    alwaysShowLabel = !isCompactLandscape,
                    selected = isSelected,
                    onClick = { onSelectTab(index) },
                    modifier = Modifier.physicalMinTouchTarget(),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.primary,
                        selectedTextColor = colors.primary,
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary,
                        indicatorColor = colors.primaryContainer
                    )
                )
            }
        }
        return
    }

    val shape = if (config.isRoundGlass) CircleShape else RoundedCornerShape(Radius.RadiusLg)
    val glassAlpha = config.glassOpacityPercent.coerceIn(0, 100) / 100f
    val glassTintBase = if (colors.isLight) {
        lerp(Color.White, colors.secondaryBackground, 0.30f)
    } else {
        colors.secondaryBackground
    }
    val hazeState = LocalHazeState.current
    val useRealBlur = hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val sheenAlpha = when {
        config.glassOpacityPercent <= 0 || config.glassOpacityPercent >= 100 -> 0f
        else -> (if (colors.isLight) 0.12f else 0.08f) * (1f - glassAlpha)
    }
    val sheenBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = sheenAlpha.coerceIn(0f, 0.20f)),
            Color.Transparent
        )
    )
    val edgeBrush = if (colors.isLight) {
        Brush.verticalGradient(
            colors = listOf(
                colors.textPrimary.copy(alpha = 0.16f),
                colors.primary.copy(alpha = 0.14f),
                colors.textPrimary.copy(alpha = 0.26f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.28f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isPreview) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            .padding(bottom = config.bottomMarginDp.coerceAtLeast(0).dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val availableWidthDp = maxWidth.value
            val targetCapsuleWidth = calculateGlassTargetWidthDp(
                availableWidthDp = availableWidthDp,
                maxWidthPercent = config.maxWidthPercent,
                buttonSpacingDp = config.buttonSpacingDp,
                totalButtons = items.size
            ).dp
            val baseHeight = if (isCompactLandscape) 52.dp else 64.dp
            val capsuleHeight = baseHeight * (config.heightPercent.coerceIn(60, 150) / 100f)
            val visibleCount = calculateVisibleNavButtonCount(
                availableWidthDp = availableWidthDp,
                maxWidthPercent = config.maxWidthPercent,
                buttonSpacingDp = config.buttonSpacingDp,
                totalButtons = items.size
            )
            val visibleItems = items.take(visibleCount)

            val blurModifier = when {
                config.glassOpacityPercent <= 0 -> {
                    Modifier
                }
                config.glassOpacityPercent >= 100 -> {
                    Modifier.background(glassTintBase)
                }
                useRealBlur -> {
                    val effectiveBlur = when {
                        glassAlpha < 0.30f -> 22.dp * (glassAlpha / 0.30f).coerceIn(0f, 1f)
                        glassAlpha <= 0.85f -> 22.dp
                        else -> 22.dp * ((1f - glassAlpha) / 0.15f).coerceIn(0f, 1f)
                    }
                    Modifier.hazeBlur(
                        input = HazeInput.Sources(state = hazeState!!),
                        style = HazeBlurStyle {
                            backgroundColor(glassTintBase.copy(alpha = glassAlpha))
                            colorEffects(listOf(HazeColorEffect.tint(glassTintBase.copy(alpha = glassAlpha))))
                            blurRadius(effectiveBlur)
                        }
                    )
                }
                else -> {
                    Modifier.background(glassTintBase.copy(alpha = glassAlpha))
                }
            }

            val edgeModifier = if (config.isGlassEdgeEnabled) {
                Modifier.border(width = 1.25.dp, brush = edgeBrush, shape = shape)
            } else {
                Modifier
            }

            var barDragFraction by remember { mutableStateOf<Float?>(null) }
            val animatedFallbackPosition by animateFloatAsState(
                targetValue = selectedIndexFromRoute.toFloat(),
                animationSpec = if (isReducedMotion) {
                    snap()
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                },
                label = "nav_pill_position"
            )
            val maxTabIndex = (visibleCount - 1).coerceAtLeast(0).toFloat()
            val activePositionFloat = (
                barDragFraction ?: selectedPositionFloat ?: animatedFallbackPosition
            ).coerceIn(0f, maxTabIndex)

            val slotBounds = remember(visibleCount) { mutableStateMapOf<Int, Pair<Float, Float>>() }
            val barSwipeEnabled = config.enableTabSwipe && !isPreview && visibleCount >= 2 && onTabIndexSelected != null

            Box(
                modifier = Modifier
                    .width(targetCapsuleWidth)
                    .height(capsuleHeight)
                    .clip(shape)
                    .then(blurModifier)
                    .background(sheenBrush)
                    .then(edgeModifier)
                    .then(
                        if (barSwipeEnabled) {
                            Modifier.pointerInput(visibleCount, onTabIndexSelected) {
                                var dragPos = activePositionFloat
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        dragPos = activePositionFloat
                                        barDragFraction = dragPos
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val avgSlotWidth = slotBounds.values
                                            .takeIf { it.isNotEmpty() }
                                            ?.map { it.second }
                                            ?.average()
                                            ?.toFloat()
                                            ?.coerceAtLeast(48f)
                                            ?: (size.width.toFloat() / visibleCount.coerceAtLeast(1))
                                        val step = (avgSlotWidth + with(density) { config.buttonSpacingDp.dp.toPx() }).coerceAtLeast(48f)
                                        dragPos = (dragPos + dragAmount / step).coerceIn(0f, (visibleCount - 1).toFloat())
                                        barDragFraction = dragPos
                                    },
                                    onDragEnd = {
                                        val target = dragPos.roundToInt().coerceIn(0, visibleCount - 1)
                                        barDragFraction = null
                                        onSelectTab(target)
                                    },
                                    onDragCancel = {
                                        barDragFraction = null
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp)
                ) {
                    val pillShape = if (config.isRoundGlass) CircleShape else RoundedCornerShape(Radius.RadiusMd)
                    val pillBackground = colors.primaryContainer.copy(alpha = if (colors.isLight) 0.80f else 0.72f)

                    if (visibleCount > 0) {
                        val leftIdx = floor(activePositionFloat).toInt().coerceIn(0, visibleCount - 1)
                        val rightIdx = ceil(activePositionFloat).toInt().coerceIn(0, visibleCount - 1)
                        val t = (activePositionFloat - leftIdx).coerceIn(0f, 1f)
                        val leftBounds = slotBounds[leftIdx]
                        val rightBounds = slotBounds[rightIdx]
                        if (leftBounds != null && rightBounds != null) {
                            val pillX = lerp(leftBounds.first, rightBounds.first, t)
                            val pillW = lerp(leftBounds.second, rightBounds.second, t)
                            val pillWidthDp = with(density) { pillW.toDp() }
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(pillX.roundToInt(), 0) }
                                    .width(pillWidthDp)
                                    .fillMaxHeight()
                                    .padding(vertical = 3.dp)
                                    .clip(pillShape)
                                    .background(pillBackground)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(
                            config.buttonSpacingDp.coerceAtLeast(0).dp,
                            Alignment.CenterHorizontally
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isLowHeight = config.heightPercent < 85
                        val iconSize = if (isLowHeight) 20.dp else IconSize.IconMd
                        val labelGap = if (isLowHeight) 1.dp else 2.dp

                        visibleItems.forEachIndexed { index, screen ->
                            val isSelected = index == selectedIndexFromRoute
                            val (icon, label) = navItemMeta(screen)
                            val selectionWeight = (1f - abs(activePositionFloat - index)).coerceIn(0f, 1f)
                            val tintColor = lerp(colors.textSecondary, colors.primary, selectionWeight)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(vertical = 3.dp)
                                    .clip(pillShape)
                                    .onGloballyPositioned { coords ->
                                        val pos = coords.positionInParent()
                                        slotBounds[index] = pos.x to coords.size.width.toFloat()
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Tab
                                    ) { onSelectTab(index) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCompactLandscape) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = tintColor,
                                            modifier = Modifier.size(iconSize)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = label,
                                            color = tintColor,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = tintColor,
                                            modifier = Modifier.size(iconSize)
                                        )
                                        Spacer(modifier = Modifier.height(labelGap))
                                        Text(
                                            text = label,
                                            color = tintColor,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun isRouteSelected(screen: Screen, currentRoute: String?): Boolean {
    return when (screen) {
        is Screen.Journal -> currentRoute == "Journal" ||
            currentRoute?.startsWith("Journal?") == true ||
            currentRoute == Screen.Journal.route
        else -> currentRoute == screen.route
    }
}

private fun navItemMeta(screen: Screen): Pair<ImageVector, String> {
    return when (screen) {
        is Screen.Journal -> BookIcon to "Journal"
        is Screen.Calendar -> CalendarIcon to "Calendar"
        is Screen.Insight -> AnalyticsIcon to "Insights"
        else -> BookIcon to screen.route
    }
}
