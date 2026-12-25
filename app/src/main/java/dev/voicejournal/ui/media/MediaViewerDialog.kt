package dev.voicejournal.ui.media

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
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
    onDismiss: () -> Unit,
    onDelete: ((MediaAttachment) -> Unit)? = null,
    onSetAsCover: ((MediaAttachment) -> Unit)? = null
) {
    if (state.items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors

    // Mutable snapshot so deleting or setting cover updates the pager smoothly without tearing down the Dialog
    val localItems = remember(state.items) {
        mutableStateListOf<MediaAttachment>().apply { addAll(state.items) }
    }

    val safeInitialIndex = state.initialIndex.coerceIn(0, (localItems.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitialIndex,
        pageCount = { localItems.size }
    )
    val filmstripState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitialIndex)

    var showChrome by rememberSaveable { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<MediaAttachment?>(null) }
    var isSavingToGallery by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }

    val enterProgress = remember { Animatable(0f) }
    val dismissDragY = remember { Animatable(0f) }
    val dismissThresholdPx = remember(density) { with(density) { 120.dp.toPx() } }
    var hasCrossedDismissThreshold by remember { mutableStateOf(false) }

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

    fun requestAnimatedDismiss() {
        if (isExiting) return
        isExiting = true
        showOverflowMenu = false
        showInfoSheet = false
        scope.launch {
            enterProgress.animateTo(0f, MotionSpecs.viewerExit())
            onDismiss()
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, (localItems.size - 1).coerceAtLeast(0))
    val currentAttachment = localItems.getOrNull(currentIndex)

    fun performSaveToGallery(attachment: MediaAttachment) {
        if (isSavingToGallery) return
        isSavingToGallery = true
        scope.launch {
            val result = MediaFileActions.saveImageToGallery(context, attachment)
            isSavingToGallery = false
            result.onSuccess { folder ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                Toast.makeText(context, "Saved to $folder", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not save photo to gallery", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun performDelete(attachment: MediaAttachment) {
        val removeIdx = localItems.indexOfFirst { it.id == attachment.id }
        if (removeIdx == -1) return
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
        Toast.makeText(context, "Set as cover photo", Toast.LENGTH_SHORT).show()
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
                            dragOffsetY = dismissDragY.value,
                            dismissThresholdPx = dismissThresholdPx
                        )
                        alpha = dragAlpha * enterProgress.value
                    }
                    .background(Color.Black)
            )

            // Main Pager Layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val enterScale = 0.94f + 0.06f * enterProgress.value
                        val dragScale = MediaGeometry.computeDismissScale(
                            dragOffsetY = dismissDragY.value,
                            dismissThresholdPx = dismissThresholdPx
                        )
                        val combinedScale = enterScale * dragScale
                        scaleX = combinedScale
                        scaleY = combinedScale
                        translationY = dismissDragY.value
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
                        onVerticalDismissDragStart = {
                            hasCrossedDismissThreshold = false
                        },
                        onVerticalDismissDrag = { deltaY ->
                            scope.launch {
                                val nextY = dismissDragY.value + deltaY
                                dismissDragY.snapTo(nextY)
                                val crossed = abs(nextY) >= dismissThresholdPx
                                if (crossed && !hasCrossedDismissThreshold) {
                                    hasCrossedDismissThreshold = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } else if (!crossed && hasCrossedDismissThreshold) {
                                    hasCrossedDismissThreshold = false
                                }
                            }
                        },
                        onVerticalDismissDragEnd = { velocityY ->
                            val shouldDismiss = abs(dismissDragY.value) >= dismissThresholdPx || abs(velocityY) > 1400f
                            if (shouldDismiss) {
                                val direction = if (dismissDragY.value >= 0f) 1f else -1f
                                isExiting = true
                                scope.launch {
                                    launch {
                                        dismissDragY.animateTo(
                                            targetValue = dismissDragY.value + direction * dismissThresholdPx * 2.2f,
                                            animationSpec = MotionSpecs.viewerExit()
                                        )
                                    }
                                    launch {
                                        enterProgress.animateTo(0f, MotionSpecs.viewerExit())
                                    }
                                }.invokeOnCompletion { onDismiss() }
                            } else {
                                scope.launch {
                                    dismissDragY.animateTo(0f, MotionSpecs.ViewerZoomSpring)
                                }
                            }
                        },
                        onRemoveBrokenClick = if (state.canEdit && onDelete != null) {
                            { pendingDeleteItem = item }
                        } else null
                    )
                }
            }

            val chromeVisible = showChrome && !isExiting && abs(dismissDragY.value) < 18f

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

            // Bottom Chrome (Thumbnail Filmstrip + Action Bar)
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(MotionSpecs.viewerChromeToggle()) +
                    slideInVertically(MotionSpecs.viewerChromeToggle()) { it / 2 },
                exit = fadeOut(MotionSpecs.viewerChromeToggle()) +
                    slideOutVertically(MotionSpecs.viewerChromeToggle()) { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(top = Spacing.SpaceLg, bottom = Spacing.SpaceMd),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (localItems.size > 1) {
                        LazyRow(
                            state = filmstripState,
                            contentPadding = PaddingValues(horizontal = Spacing.SpaceLg),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = Spacing.SpaceMd)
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
        AppAlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = {
                Text(
                    text = "Remove photo from note?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (supportsUndo) {
                        "This photo will be removed from the note. You can undo this for a few seconds after removing."
                    } else {
                        "Are you sure you want to remove this photo from the note?"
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
                        Color.Black.copy(alpha = 0.72f),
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
            containerColor = Color.Black.copy(alpha = 0.45f),
            contentColor = Color.White,
            contentDescription = "Close photo viewer"
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(IconSize.IconMd)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.SpaceXs),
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
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box {
            AppCircleIconButton(
                onClick = onToggleOverflow,
                containerColor = Color.Black.copy(alpha = 0.45f),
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
                        text = "Set as cover photo",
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
    val thumbAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.58f,
        animationSpec = MotionSpecs.tweenFast(),
        label = "filmstrip_alpha"
    )
    val shape = RoundedCornerShape(Radius.RadiusSm)
    val request = remember(attachment.uri, attachment.placeholderCacheKey, context) {
        val modelObj: Any = if (attachment.uri.startsWith("/")) File(attachment.uri) else attachment.uri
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
            .graphicsLayer { alpha = thumbAlpha }
            .clip(shape)
            .background(Color.White.copy(alpha = 0.12f))
            .then(
                if (isSelected) {
                    Modifier.border(width = 2.dp, color = accentColor, shape = shape)
                } else {
                    Modifier
                }
            )
            .semantics {
                contentDescription = if (isSelected) {
                    "Current photo ${index + 1} of $totalCount"
                } else {
                    "View photo ${index + 1} of $totalCount"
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
        color = Color.Black.copy(alpha = 0.58f),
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
