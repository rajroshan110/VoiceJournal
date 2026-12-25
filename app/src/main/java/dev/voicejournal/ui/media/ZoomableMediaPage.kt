package dev.voicejournal.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Spacing
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

private const val MAX_ZOOM_SCALE = 5f
private const val DOUBLE_TAP_ZOOM_SCALE = 2.5f
private const val ZOOM_ACTIVE_THRESHOLD = 1.01f

@Composable
fun ZoomableMediaPage(
    attachment: MediaAttachment,
    pageIndex: Int,
    totalCount: Int,
    isCurrentPage: Boolean,
    canEdit: Boolean,
    onSingleTap: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit,
    onVerticalDismissDragStart: () -> Unit,
    onVerticalDismissDrag: (Float) -> Unit,
    onVerticalDismissDragEnd: (Float) -> Unit,
    onRemoveBrokenClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val scaleAnim = remember(attachment.id) { Animatable(1f) }
    val offsetAnim = remember(attachment.id) { Animatable(Offset.Zero, Offset.VectorConverter) }

    var containerSize by remember { mutableStateOf(Size.Zero) }
    var intrinsicWidth by remember { mutableFloatStateOf(0f) }
    var intrinsicHeight by remember { mutableFloatStateOf(0f) }
    var loadState by remember(attachment.uri) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }

    val isZoomed = scaleAnim.value > ZOOM_ACTIVE_THRESHOLD
    LaunchedEffect(isZoomed, isCurrentPage) {
        if (isCurrentPage) {
            onZoomStateChanged(isZoomed)
        }
    }

    // Reset zoom cleanly when user swipes away to another page
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (scaleAnim.value != 1f || offsetAnim.value != Offset.Zero)) {
            scaleAnim.snapTo(1f)
            offsetAnim.snapTo(Offset.Zero)
        }
    }

    val targetDecodePx = remember(configuration, density) {
        with(density) {
            val maxDp = maxOf(configuration.screenWidthDp, configuration.screenHeightDp)
            (maxDp.dp.toPx().toInt() * 2).coerceIn(1080, 2560)
        }
    }

    val imageRequest = remember(attachment.uri, attachment.placeholderCacheKey, targetDecodePx, context) {
        val modelObj: Any = if (attachment.uri.startsWith("/")) File(attachment.uri) else attachment.uri
        ImageRequest.Builder(context)
            .data(modelObj)
            .size(targetDecodePx)
            .apply {
                if (!attachment.placeholderCacheKey.isNullOrBlank()) {
                    placeholderMemoryCacheKey(attachment.placeholderCacheKey)
                }
            }
            .crossfade(160)
            .build()
    }

    val currentContainerSize by rememberUpdatedState(containerSize)
    val currentIntrinsicW by rememberUpdatedState(intrinsicWidth)
    val currentIntrinsicH by rememberUpdatedState(intrinsicHeight)
    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnZoomChanged by rememberUpdatedState(onZoomStateChanged)
    val currentOnDismissStart by rememberUpdatedState(onVerticalDismissDragStart)
    val currentOnDismissDrag by rememberUpdatedState(onVerticalDismissDrag)
    val currentOnDismissEnd by rememberUpdatedState(onVerticalDismissDragEnd)

    fun fittedSize(): Size = MediaGeometry.computeFittedImageSize(
        containerSize = currentContainerSize,
        intrinsicWidth = currentIntrinsicW,
        intrinsicHeight = currentIntrinsicH
    )

    val touchSlop = remember(density) { with(density) { 8.dp.toPx() } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it.toSize() }
            .pointerInput(attachment.id) {
                detectTapGestures(
                    onTap = { currentOnSingleTap() },
                    onDoubleTap = { tapOffset ->
                        if (loadState is AsyncImagePainter.State.Error) return@detectTapGestures
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val isCurrentlyZoomed = scaleAnim.value > 1.2f
                        val targetScale = if (isCurrentlyZoomed) 1f else DOUBLE_TAP_ZOOM_SCALE
                        val targetOffset = if (isCurrentlyZoomed) {
                            Offset.Zero
                        } else {
                            MediaGeometry.computeDoubleTapOffset(
                                tapPosition = tapOffset,
                                containerSize = currentContainerSize,
                                fittedImageSize = fittedSize(),
                                targetScale = targetScale
                            )
                        }
                        currentOnZoomChanged(targetScale > ZOOM_ACTIVE_THRESHOLD)
                        scope.launch {
                            launch { scaleAnim.animateTo(targetScale, MotionSpecs.viewerZoomSpring()) }
                            launch { offsetAnim.animateTo(targetOffset, MotionSpecs.viewerZoomSpring()) }
                        }
                    }
                )
            }
            .pointerInput(attachment.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var gestureMode = GestureMode.UNDECIDED
                    var totalDragX = 0f
                    var totalDragY = 0f
                    var dragStartNotified = false
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    do {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) break

                        if (pressedChanges.size >= 2) {
                            // Multi-touch pinch zoom always takes ownership
                            if (gestureMode == GestureMode.DISMISS) {
                                currentOnDismissEnd(0f)
                            }
                            gestureMode = GestureMode.ZOOM_PAN
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val oldScale = scaleAnim.value
                            val newScale = (oldScale * zoomChange).coerceIn(1f, MAX_ZOOM_SCALE)
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val center = Offset(
                                currentContainerSize.width / 2f,
                                currentContainerSize.height / 2f
                            )
                            val rawOffset = if (newScale <= ZOOM_ACTIVE_THRESHOLD) {
                                Offset.Zero
                            } else {
                                val scaleRatio = if (oldScale > 0f) newScale / oldScale else 1f
                                val adjustedOffset = (offsetAnim.value + (center - centroid) * (1f - scaleRatio) / scaleRatio) * scaleRatio + panChange
                                MediaGeometry.clampPanOffset(
                                    offset = adjustedOffset,
                                    containerSize = currentContainerSize,
                                    fittedImageSize = fittedSize(),
                                    scale = newScale
                                )
                            }
                            scope.launch {
                                scaleAnim.snapTo(newScale)
                                offsetAnim.snapTo(rawOffset)
                            }
                            currentOnZoomChanged(newScale > ZOOM_ACTIVE_THRESHOLD)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else {
                            val change = pressedChanges.first()
                            val delta = change.position - change.previousPosition
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            if (scaleAnim.value > ZOOM_ACTIVE_THRESHOLD) {
                                // Already zoomed: single-finger pan clamped to fitted image bounds
                                gestureMode = GestureMode.ZOOM_PAN
                                val clamped = MediaGeometry.clampPanOffset(
                                    offset = offsetAnim.value + delta,
                                    containerSize = currentContainerSize,
                                    fittedImageSize = fittedSize(),
                                    scale = scaleAnim.value
                                )
                                scope.launch { offsetAnim.snapTo(clamped) }
                                change.consume()
                            } else {
                                totalDragX += delta.x
                                totalDragY += delta.y
                                if (gestureMode == GestureMode.UNDECIDED) {
                                    if (abs(totalDragX) > touchSlop || abs(totalDragY) > touchSlop) {
                                        gestureMode = if (abs(totalDragY) > abs(totalDragX) * 1.15f) {
                                            GestureMode.DISMISS
                                        } else {
                                            // Yield horizontally straight to HorizontalPager
                                            GestureMode.PAGER
                                        }
                                    }
                                }
                                if (gestureMode == GestureMode.DISMISS) {
                                    if (!dragStartNotified) {
                                        dragStartNotified = true
                                        currentOnDismissStart()
                                    }
                                    currentOnDismissDrag(delta.y)
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (gestureMode == GestureMode.DISMISS) {
                        val velocityY = velocityTracker.calculateVelocity().y
                        currentOnDismissEnd(velocityY)
                    } else if (gestureMode == GestureMode.ZOOM_PAN && scaleAnim.value <= 1.03f) {
                        currentOnZoomChanged(false)
                        scope.launch {
                            launch { scaleAnim.animateTo(1f, MotionSpecs.viewerZoomSpring()) }
                            launch { offsetAnim.animateTo(Offset.Zero, MotionSpecs.viewerZoomSpring()) }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = "Photo ${pageIndex + 1} of $totalCount",
            contentScale = ContentScale.Fit,
            onState = { state ->
                loadState = state
                if (state is AsyncImagePainter.State.Success) {
                    val size = state.painter.intrinsicSize
                    if (size.width > 0f && size.height > 0f && size.width.isFinite() && size.height.isFinite()) {
                        intrinsicWidth = size.width
                        intrinsicHeight = size.height
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    translationX = offsetAnim.value.x
                    translationY = offsetAnim.value.y
                }
        )

        when (loadState) {
            is AsyncImagePainter.State.Loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = Color.White.copy(alpha = 0.85f),
                    strokeWidth = 2.5.dp
                )
            }
            is AsyncImagePainter.State.Error -> {
                BrokenMediaFallback(
                    canEdit = canEdit,
                    onRemoveClick = onRemoveBrokenClick
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun BrokenMediaFallback(
    canEdit: Boolean,
    onRemoveClick: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .padding(horizontal = Spacing.SpaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = MediaViewerIcons.BrokenImage,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(Spacing.SpaceMd))
        Text(
            text = "Photo unavailable",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
        Text(
            text = "This file is missing or couldn't be loaded.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        if (canEdit && onRemoveClick != null) {
            Spacer(modifier = Modifier.height(Spacing.SpaceMd))
            TextButton(
                onClick = onRemoveClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AppTheme.colors.error
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.IconSm)
                )
                Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                Text(
                    text = "Remove from note",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private enum class GestureMode {
    UNDECIDED,
    PAGER,
    DISMISS,
    ZOOM_PAN
}
