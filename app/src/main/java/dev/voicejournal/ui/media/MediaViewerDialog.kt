package dev.voicejournal.ui.media

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.designsystem.components.buttons.AppCircleIconButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import dev.voicejournal.util.TimeFormatter
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

/**
 * Full-screen, edge-to-edge gallery viewer for media attached to a single note.
 * Supports smooth horizontal paging, thumbnail filmstrip jumping, focal-point
 * animated double-tap & pinch zoom, vertical swipe-to-dismiss with dynamic scrim,
 * tap-to-toggle immersive chrome, Share, Save to Gallery, Open Externally,
 * Photo Details sheet, Set as Cover, and Delete-with-advance.
 */
@Composable
fun MediaViewerDialog(
    state: MediaViewerState,
    timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    supportsUndo: Boolean = false,
    undoLabel: String? = null,
    undoId: Long = 0L,
    onUndoDelete: (() -> Unit)? = null,
    onDismissUndo: (() -> Unit)? = null,
    onPauseActiveAudio: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onDelete: ((MediaAttachment) -> Unit)? = null,
    onSetAsCover: ((MediaAttachment) -> Unit)? = null
) {
    if (state.items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val lifecycleOwner = LocalLifecycleOwner.current

    // Track viewer items in sync with upstream state (supports delete-with-advance AND undo restore to original index)
    val localItems = remember {
        mutableStateListOf<MediaAttachment>().apply { addAll(state.items) }
    }
    var pendingRestoreId by remember { mutableStateOf<String?>(null) }
    val hasAnyVideo = localItems.any { it.isVideo }
    var isVideoMuted by rememberSaveable { mutableStateOf(true) }

    // Single shared ExoPlayer instance (lazy — created only when a video exists, avoids decoder exhaustion)
    val sharedExoPlayer = remember(hasAnyVideo) {
        if (hasAnyVideo) {
            ExoPlayer.Builder(context).build().apply {
                volume = 0f
            }
        } else {
            null
        }
    }
    DisposableEffect(sharedExoPlayer) {
        onDispose {
            sharedExoPlayer?.release()
        }
    }
    DisposableEffect(lifecycleOwner, sharedExoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                sharedExoPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val safeInitialIndex = state.initialIndex.coerceIn(0, (localItems.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitialIndex,
        pageCount = { localItems.size }
    )
    val filmstripState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitialIndex)

    // Sync localItems when upstream state changes (e.g., Undo restores a photo to its original index)
    LaunchedEffect(state.items) {
        val oldIds = localItems.map { it.id }
        val newIds = state.items.map { it.id }
        if (oldIds != newIds) {
            val addedId = newIds.firstOrNull { it !in oldIds }
            localItems.clear()
            localItems.addAll(state.items)
            if (localItems.isEmpty()) return@LaunchedEffect
            if (addedId != null) {
                pendingRestoreId = addedId
            } else {
                val clamped = pagerState.currentPage.coerceIn(0, localItems.lastIndex)
                withFrameNanos { }
                pagerState.scrollToPage(clamped)
            }
        }
    }

    // Wait until HorizontalPager commits the updated pageCount before scrolling back to a restored photo
    LaunchedEffect(pendingRestoreId, localItems.size) {
        val restoreId = pendingRestoreId ?: return@LaunchedEffect
        val targetPage = localItems.indexOfFirst { it.id == restoreId }
        if (targetPage >= 0) {
            withFrameNanos { }
            pagerState.animateScrollToPage(targetPage)
            if (localItems.size > 1) {
                filmstripState.animateScrollToItem((targetPage - 1).coerceAtLeast(0))
            }
        }
        pendingRestoreId = null
    }

    // Auto-dismiss in-viewer Undo banner after 5 seconds (resets cleanly on every new delete via undoId)
    LaunchedEffect(undoLabel, undoId) {
        if (!undoLabel.isNullOrBlank()) {
            kotlinx.coroutines.delay(5000L)
            onDismissUndo?.invoke()
        }
    }

    var showChrome by rememberSaveable { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<MediaAttachment?>(null) }
    var isSavingToGallery by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    var isDraggingToDismiss by remember { mutableStateOf(false) }

    val enterProgress = remember { Animatable(0f) }
    // Synchronous float state avoids spawning a coroutine per touch move frame
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val dismissAnimY = remember { Animatable(0f) }
    var useAnimY by remember { mutableStateOf(false) }

    val dismissThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }
    val screenHeightPx = remember(configuration, density) { with(density) { configuration.screenHeightDp.dp.toPx() } }
    var hasCrossedDismissThreshold by remember { mutableStateOf(false) }

    fun currentDismissY(): Float = if (useAnimY) dismissAnimY.value else dragOffsetY

    LaunchedEffect(Unit) {
        enterProgress.animateTo(1f, MotionSpecs.viewerEnter())
    }

    // Keep thumbnail strip centered on active page
    LaunchedEffect(pagerState.currentPage, localItems.size) {
        if (localItems.size > 1 && pagerState.currentPage in localItems.indices) {
            filmstripState.animateScrollToItem(
                index = (pagerState.currentPage - 1).coerceAtLeast(0)
            )
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, (localItems.size - 1).coerceAtLeast(0))
    val currentAttachment = localItems.getOrNull(currentIndex)

    LaunchedEffect(currentAttachment?.id, currentAttachment?.isVideo, sharedExoPlayer) {
        if (currentAttachment?.isVideo != true) {
            // Pause and rewind instead of tearing down the decoder so swiping back feels instant and jitter-free
            sharedExoPlayer?.pause()
            sharedExoPlayer?.seekTo(0L)
        }
    }

    fun requestAnimatedDismiss() {
        if (isExiting) return
        isExiting = true
        sharedExoPlayer?.pause()
        showOverflowMenu = false
        showInfoSheet = false
        scope.launch {
            enterProgress.animateTo(0f, MotionSpecs.viewerExit())
            onDismiss()
        }
    }

    fun performSaveToGallery(attachment: MediaAttachment) {
        if (isSavingToGallery) return
        isSavingToGallery = true
        scope.launch {
            val result = MediaFileActions.saveMediaToGallery(context, attachment)
            isSavingToGallery = false
            result.onSuccess { folder ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                Toast.makeText(context, "Saved to $folder", Toast.LENGTH_SHORT).show()
            }.onFailure {
                val noun = if (attachment.isVideo) "video" else "photo"
                Toast.makeText(context, "Could not save $noun to gallery", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun performDelete(attachment: MediaAttachment) {
        val removeIdx = localItems.indexOfFirst { it.id == attachment.id }
        if (removeIdx == -1) return
        if (attachment.isVideo) {
            sharedExoPlayer?.stop()
            sharedExoPlayer?.clearMediaItems()
        }
        onDelete?.invoke(attachment)
        localItems.removeAt(removeIdx)
        if (localItems.isEmpty()) {
            requestAnimatedDismiss()
            return
        }
        val nextIndex = removeIdx.coerceAtMost(localItems.lastIndex)
        scope.launch {
            pagerState.scrollToPage(nextIndex)
        }
    }

    fun performSetAsCover(attachment: MediaAttachment) {
        val idx = localItems.indexOfFirst { it.id == attachment.id }
        if (idx <= 0) return
        localItems.removeAt(idx)
        localItems.add(0, attachment)
        onSetAsCover?.invoke(attachment)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        Toast.makeText(context, "Set as cover", Toast.LENGTH_SHORT).show()
        scope.launch {
            pagerState.animateScrollToPage(0)
        }
    }

    Dialog(
        onDismissRequest = { requestAnimatedDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = true) {
            when {
                showInfoSheet -> showInfoSheet = false
                showOverflowMenu -> showOverflowMenu = false
                else -> requestAnimatedDismiss()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // GPU-driven backdrop scrim (zero per-frame recomposition during drag/enter/exit)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val dragAlpha = MediaGeometry.computeDismissScrimAlpha(
                            dragOffsetY = currentDismissY(),
                            dismissThresholdPx = dismissThresholdPx
                        )
                        alpha = dragAlpha * enterProgress.value
                    }
                    .background(Color.Black)
            )

            val chromeVisible = showChrome && !isExiting && !isDraggingToDismiss
            val showUndoBanner = !undoLabel.isNullOrBlank() && onUndoDelete != null && !isExiting

            // Main Pager Layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val y = currentDismissY()
                        val enterScale = 0.92f + 0.08f * enterProgress.value
                        val dragScale = MediaGeometry.computeDismissScale(
                            dragOffsetY = y,
                            dismissThresholdPx = dismissThresholdPx
                        )
                        val combinedScale = enterScale * dragScale
                        scaleX = combinedScale
                        scaleY = combinedScale
                        translationY = y
                        alpha = enterProgress.value
                    }
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    pageSpacing = Spacing.SpaceMd,
                    userScrollEnabled = !isCurrentPageZoomed && localItems.size > 1,
                    key = { index -> localItems[index].id },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val item = localItems[page]
                    val dismissStart = {
                        hasCrossedDismissThreshold = false
                        useAnimY = false
                        isDraggingToDismiss = true
                    }
                    val dismissDrag: (Float) -> Unit = { deltaY ->
                        val nextY = dragOffsetY + deltaY
                        dragOffsetY = nextY
                        val crossed = abs(nextY) >= dismissThresholdPx
                        if (crossed && !hasCrossedDismissThreshold) {
                            hasCrossedDismissThreshold = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else if (!crossed && hasCrossedDismissThreshold) {
                            hasCrossedDismissThreshold = false
                        }
                    }
                    val dismissEnd: (Float) -> Unit = { velocityY ->
                        val startY = dragOffsetY
                        val shouldDismiss = abs(startY) >= dismissThresholdPx || abs(velocityY) > 900f
                        if (shouldDismiss) {
                            val direction = if (startY > 0f || (startY == 0f && velocityY >= 0f)) 1f else -1f
                            isExiting = true
                            sharedExoPlayer?.pause()
                            scope.launch {
                                dismissAnimY.snapTo(startY)
                                useAnimY = true
                                launch {
                                    dismissAnimY.animateTo(
                                        targetValue = direction * screenHeightPx * 0.72f,
                                        animationSpec = MotionSpecs.viewerExit()
                                    )
                                }
                                launch {
                                    enterProgress.animateTo(0f, MotionSpecs.viewerExit())
                                }
                            }.invokeOnCompletion { onDismiss() }
                        } else {
                            scope.launch {
                                dismissAnimY.snapTo(startY)
                                useAnimY = true
                                isDraggingToDismiss = false
                                dismissAnimY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessHigh
                                    )
                                )
                                dragOffsetY = 0f
                                useAnimY = false
                            }
                        }
                    }

                    if (item.isVideo && sharedExoPlayer != null) {
                        val scrubBottomPadding = when {
                            showUndoBanner && localItems.size > 1 -> 208.dp
                            localItems.size > 1 -> 156.dp
                            showUndoBanner -> 144.dp
                            else -> 92.dp
                        }
                        VideoPlayerPage(
                            attachment = item,
                            exoPlayer = sharedExoPlayer,
                            isCurrentPage = page == currentIndex,
                            isPagerSettled = !pagerState.isScrollInProgress && pagerState.currentPage == page,
                            showControls = chromeVisible,
                            isMuted = isVideoMuted,
                            canEdit = state.canEdit && onDelete != null,
                            controlsBottomPadding = scrubBottomPadding,
                            onSingleTap = { showChrome = !showChrome },
                            onToggleMute = {
                                val nextMuted = !isVideoMuted
                                isVideoMuted = nextMuted
                                if (!nextMuted) {
                                    onPauseActiveAudio?.invoke()
                                }
                            },
                            onVerticalDismissDragStart = dismissStart,
                            onVerticalDismissDrag = dismissDrag,
                            onVerticalDismissDragEnd = dismissEnd,
                            onRemoveBrokenClick = if (state.canEdit && onDelete != null) {
                                { pendingDeleteItem = item }
                            } else null
                        )
                    } else {
                        ZoomableMediaPage(
                            attachment = item,
                            pageIndex = page,
                            totalCount = localItems.size,
                            isCurrentPage = page == currentIndex,
                            canEdit = state.canEdit && onDelete != null,
                            onSingleTap = { showChrome = !showChrome },
                            onZoomStateChanged = { zoomed ->
                                if (page == currentIndex) {
                                    val wasZoomed = isCurrentPageZoomed
                                    isCurrentPageZoomed = zoomed
                                    if (zoomed && !wasZoomed) {
                                        showChrome = false
                                    }
                                }
                            },
                            onVerticalDismissDragStart = dismissStart,
                            onVerticalDismissDrag = dismissDrag,
                            onVerticalDismissDragEnd = dismissEnd,
                            onRemoveBrokenClick = if (state.canEdit && onDelete != null) {
                                { pendingDeleteItem = item }
                            } else null
                        )
                    }
                }
            }

            // Top Chrome Bar
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(MotionSpecs.viewerChromeToggle()) +
                    slideInVertically(MotionSpecs.viewerChromeToggle()) { -it / 2 },
                exit = fadeOut(MotionSpecs.viewerChromeToggle()) +
                    slideOutVertically(MotionSpecs.viewerChromeToggle()) { -it / 2 },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                ViewerTopBar(
                    currentIndex = currentIndex,
                    totalCount = localItems.size,
                    noteTitle = state.noteTitle,
                    noteTimestampMs = state.noteTimestampMs,
                    timeFormat = timeFormat,
                    canEdit = state.canEdit,
                    canSetAsCover = state.canEdit && onSetAsCover != null && currentIndex > 0,
                    canDelete = state.canEdit && onDelete != null,
                    overflowExpanded = showOverflowMenu,
                    onBackClick = { requestAnimatedDismiss() },
                    onToggleOverflow = { showOverflowMenu = !showOverflowMenu },
                    onDismissOverflow = { showOverflowMenu = false },
                    onOpenExternally = {
                        currentAttachment?.let { MediaFileActions.openExternally(context, it) }
                    },
                    onShowInfo = { showInfoSheet = true },
                    onSetAsCover = {
                        currentAttachment?.let { performSetAsCover(it) }
                    },
                    onDeleteClick = {
                        currentAttachment?.let { pendingDeleteItem = it }
                    }
                )
            }

            // Bottom Chrome (In-viewer Undo Pill + Thumbnail Filmstrip + Action Bar)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = showUndoBanner,
                    enter = fadeIn(MotionSpecs.viewerChromeToggle()) +
                        slideInVertically(MotionSpecs.viewerChromeToggle()) { it / 2 },
                    exit = fadeOut(MotionSpecs.viewerChromeToggle()) +
                        slideOutVertically(MotionSpecs.viewerChromeToggle()) { it / 2 }
                ) {
                    ViewerUndoBanner(
                        message = undoLabel.orEmpty(),
                        accentColor = colors.primary,
                        onUndoClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUndoDelete?.invoke()
                        },
                        modifier = Modifier
                            .padding(horizontal = Spacing.SpaceLg)
                            .padding(bottom = Spacing.SpaceXs)
                    )
                }

                AnimatedVisibility(
                    visible = chromeVisible,
                    enter = fadeIn(MotionSpecs.viewerChromeToggle()) +
                        slideInVertically(MotionSpecs.viewerChromeToggle()) { it / 2 },
                    exit = fadeOut(MotionSpecs.viewerChromeToggle()) +
                        slideOutVertically(MotionSpecs.viewerChromeToggle()) { it / 2 }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.52f),
                                        Color.Black.copy(alpha = 0.88f)
                                    )
                                )
                            )
                            .padding(top = Spacing.SpaceLg, bottom = Spacing.SpaceMd),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (localItems.size > 1) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                shape = RoundedCornerShape(Radius.RadiusLg),
                                modifier = Modifier
                                    .padding(horizontal = Spacing.SpaceLg)
                                    .padding(bottom = Spacing.SpaceMd)
                            ) {
                                LazyRow(
                                    state = filmstripState,
                                    contentPadding = PaddingValues(
                                        horizontal = Spacing.SpaceXs,
                                        vertical = Spacing.SpaceX2s
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    itemsIndexed(
                                        items = localItems,
                                        key = { _, item -> item.id }
                                    ) { index, item ->
                                        FilmstripThumbnail(
                                            attachment = item,
                                            index = index,
                                            totalCount = localItems.size,
                                            isSelected = index == currentIndex,
                                            accentColor = colors.primary,
                                            onClick = {
                                                if (index != currentIndex) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    scope.launch {
                                                        pagerState.animateScrollToPage(index)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        ViewerBottomActionBar(
                            isSaving = isSavingToGallery,
                            canDelete = state.canEdit && onDelete != null,
                            onShareClick = {
                                currentAttachment?.let { MediaFileActions.shareMedia(context, it) }
                            },
                            onSaveClick = {
                                currentAttachment?.let { performSaveToGallery(it) }
                            },
                            onInfoClick = { showInfoSheet = true },
                            onDeleteClick = {
                                currentAttachment?.let { pendingDeleteItem = it }
                            }
                        )
                    }
                }
            }
        }
    }

    // Photo Metadata Bottom Sheet
    if (showInfoSheet && currentAttachment != null) {
        MediaInfoSheet(
            attachment = currentAttachment,
            noteTimestampMs = state.noteTimestampMs,
            timeFormat = timeFormat,
            onOpenExternally = { MediaFileActions.openExternally(context, currentAttachment) },
            onDismiss = { showInfoSheet = false }
        )
    }

    // Accurate Delete / Remove Confirmation Dialog
    pendingDeleteItem?.let { itemToDelete ->
        val itemNoun = if (itemToDelete.isVideo) "video" else "photo"
        AppAlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = {
                Text(
                    text = "Remove $itemNoun from note?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (supportsUndo) {
                        "This $itemNoun will be removed from the note. You can undo this for a few seconds after removing."
                    } else {
                        "Are you sure you want to remove this $itemNoun from the note?"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteItem = null
                        performDelete(itemToDelete)
                    }
                ) {
                    Text(
                        text = "Remove",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
}

@Composable
private fun ViewerTopBar(
    currentIndex: Int,
    totalCount: Int,
    noteTitle: String?,
    noteTimestampMs: Long?,
    timeFormat: TimeFormat,
    canEdit: Boolean,
    canSetAsCover: Boolean,
    canDelete: Boolean,
    overflowExpanded: Boolean,
    onBackClick: () -> Unit,
    onToggleOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onOpenExternally: () -> Unit,
    onShowInfo: () -> Unit,
    onSetAsCover: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val subtitle = remember(noteTitle, noteTimestampMs, timeFormat, context) {
        val cleanTitle = noteTitle?.trim()?.takeIf { it.isNotBlank() }
        when {
            cleanTitle != null -> cleanTitle
            noteTimestampMs != null && noteTimestampMs > 0L ->
                TimeFormatter.formatHeaderDate(noteTimestampMs)
            else -> null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.86f),
                        Color.Black.copy(alpha = 0.48f),
                        Color.Transparent
                    )
                )
            )
            .statusBarsPadding()
            .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppCircleIconButton(
            onClick = onBackClick,
            containerColor = Color.Black.copy(alpha = 0.72f),
            contentColor = Color.White,
            contentDescription = "Close photo viewer"
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(IconSize.IconMd)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.SpaceXs),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(Radius.RadiusPill)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceX2s),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val counterText = if (totalCount > 1) "${currentIndex + 1} / $totalCount" else "Photo"
                    Text(
                        text = counterText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Box {
            AppCircleIconButton(
                onClick = onToggleOverflow,
                containerColor = Color.Black.copy(alpha = 0.72f),
                contentColor = Color.White,
                contentDescription = "More photo options"
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.IconMd)
                )
            }

            AppDropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = onDismissOverflow
            ) {
                if (canSetAsCover) {
                    AppDropdownMenuItem(
                        text = "Set as cover",
                        leadingIcon = {
                            Icon(
                                imageVector = MediaViewerIcons.StarCover,
                                contentDescription = null,
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                        },
                        onClick = {
                            onDismissOverflow()
                            onSetAsCover()
                        }
                    )
                }
                AppDropdownMenuItem(
                    text = "Open with…",
                    leadingIcon = {
                        Icon(
                            imageVector = MediaViewerIcons.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(IconSize.IconSm)
                        )
                    },
                    onClick = {
                        onDismissOverflow()
                        onOpenExternally()
                    }
                )
                AppDropdownMenuItem(
                    text = "Photo details",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(IconSize.IconSm)
                        )
                    },
                    onClick = {
                        onDismissOverflow()
                        onShowInfo()
                    }
                )
                if (canEdit && canDelete) {
                    HorizontalDivider(color = AppTheme.colors.divider)
                    AppDropdownMenuItem(
                        text = "Remove from note",
                        isDestructive = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                        },
                        onClick = {
                            onDismissOverflow()
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilmstripThumbnail(
    attachment: MediaAttachment,
    index: Int,
    totalCount: Int,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val thumbSize by animateDpAsState(
        targetValue = if (isSelected) 54.dp else 44.dp,
        animationSpec = MotionSpecs.tweenFast(),
        label = "filmstrip_size"
    )
    val shape = RoundedCornerShape(Radius.RadiusSm)
    val request = remember(attachment.previewUri, attachment.placeholderCacheKey, context) {
        val modelObj: Any = if (attachment.previewUri.startsWith("/")) File(attachment.previewUri) else attachment.previewUri
        ImageRequest.Builder(context)
            .data(modelObj)
            .size(160)
            .apply {
                if (!attachment.placeholderCacheKey.isNullOrBlank()) {
                    placeholderMemoryCacheKey(attachment.placeholderCacheKey)
                }
            }
            .crossfade(false)
            .build()
    }

    Box(
        modifier = Modifier
            .size(thumbSize)
            .clip(shape)
            .background(Color.Black)
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) accentColor else Color.White.copy(alpha = 0.30f),
                shape = shape
            )
            .semantics {
                val noun = if (attachment.isVideo) "video" else "photo"
                contentDescription = if (isSelected) {
                    "Current $noun ${index + 1} of $totalCount"
                } else {
                    "View $noun ${index + 1} of $totalCount"
                }
            }
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (attachment.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(20.dp)
                    .background(Color.Black.copy(alpha = 0.68f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun ViewerUndoBanner(
    message: String,
    accentColor: Color,
    onUndoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF1C1C1E),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        shape = RoundedCornerShape(Radius.RadiusMd),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(start = Spacing.SpaceLg, end = Spacing.SpaceXs, top = Spacing.SpaceX2s, bottom = Spacing.SpaceX2s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onUndoClick) {
                Text(
                    text = "UNDO",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
        }
    }
}

@Composable
private fun ViewerBottomActionBar(
    isSaving: Boolean,
    canDelete: Boolean,
    onShareClick: () -> Unit,
    onSaveClick: () -> Unit,
    onInfoClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Surface(
        color = Color.Black.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shape = RoundedCornerShape(Radius.RadiusPill),
        modifier = Modifier.padding(horizontal = Spacing.SpaceLg)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ViewerActionButton(
                icon = Icons.Default.Share,
                label = "Share",
                onClick = onShareClick
            )
            ViewerActionButton(
                icon = MediaViewerIcons.Download,
                label = "Save",
                isBusy = isSaving,
                enabled = !isSaving,
                onClick = onSaveClick
            )
            ViewerActionButton(
                icon = Icons.Default.Info,
                label = "Details",
                onClick = onInfoClick
            )
            if (canDelete) {
                ViewerActionButton(
                    icon = Icons.Default.Delete,
                    label = "Remove",
                    contentColor = Color(0xFFFF8A80),
                    onClick = onDeleteClick
                )
            }
        }
    }
}

@Composable
private fun ViewerActionButton(
    icon: ImageVector,
    label: String,
    contentColor: Color = Color.White,
    enabled: Boolean = true,
    isBusy: Boolean = false,
    onClick: () -> Unit
) {
    val effectiveColor = if (enabled) contentColor else contentColor.copy(alpha = 0.45f)
    Column(
        modifier = Modifier
            .physicalMinTouchTarget()
            .clip(RoundedCornerShape(Radius.RadiusMd))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceX2s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(IconSize.IconSm),
                color = effectiveColor,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = effectiveColor,
                modifier = Modifier.size(IconSize.IconSm)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = effectiveColor,
            maxLines = 1
        )
    }
}
