package dev.voicejournal.ui.journal

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Share
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.designsystem.motion.NavigationMotion
import dev.voicejournal.ui.journal.components.*
import dev.voicejournal.ui.media.MediaViewerDialog
import dev.voicejournal.ui.media.MediaViewerState
import dev.voicejournal.ui.media.toMediaAttachments
import dev.voicejournal.ui.navigation.BottomNavScrollState
import dev.voicejournal.ui.navigation.Screen
import dev.voicejournal.ui.designsystem.components.buttons.AppCompactPillButton
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.util.findActivity
import kotlinx.coroutines.launch

private val FilterOffIcon: ImageVector = ImageVector.Builder(
        name = "FilterOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(10f, 18f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(2f)
            close()
            moveTo(3f, 6f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(18f)
            verticalLineTo(6f)
            horizontalLineTo(3f)
            close()
            moveTo(6f, 13f)
            horizontalLineToRelative(12f)
            verticalLineToRelative(-2f)
            horizontalLineTo(6f)
            verticalLineToRelative(2f)
            close()
        }
    }.build()

enum class ActiveSheet {
    NONE, TAGS, PEOPLE, MOOD
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(
    navController: NavController,
    bottomContentClearance: Dp,
    bottomNavScrollState: BottomNavScrollState,
    isActiveTab: Boolean = true,
    reselectTrigger: Int = 0,
    onOpenDrawer: () -> Unit = {},
    onScrollableChanged: (Boolean) -> Unit = {},
    viewModel: JournalViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cardPlaybackState by viewModel.cardPlaybackState.collectAsStateWithLifecycle()
    val selectionState by viewModel.selectionState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSheet by rememberSaveable { mutableStateOf(ActiveSheet.NONE) }
    var isFilterBarVisible by rememberSaveable { mutableStateOf(false) }
    var selectedMediaViewerEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedMediaViewerIndex by rememberSaveable { mutableIntStateOf(0) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showCategorizeSheet by rememberSaveable { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.prepareImportFromUri(it)
        }
    }

    uiState.pendingPlainImportUri?.let { uri ->
        dev.voicejournal.ui.components.BackupRestoreConfirmationDialog(
            onConfirm = {
                viewModel.dismissPendingImport()
                viewModel.importBackupFromUri(uri)
            },
            onDismiss = { viewModel.dismissPendingImport() }
        )
    }

    uiState.pendingEncryptedImportUri?.let { uri ->
        dev.voicejournal.ui.components.BackupImportPasswordDialog(
            isSubmitting = uiState.isImporting,
            errorMessage = uiState.importPasswordError,
            onConfirm = { passphrase ->
                viewModel.importBackupFromUri(uri, passphrase)
            },
            onDismiss = { viewModel.dismissPendingImport() }
        )
    }

    uiState.backupResultDialog?.let { dialogInfo ->
        dev.voicejournal.ui.components.BackupResultAlertDialog(
            dialogInfo = dialogInfo,
            onDismiss = { viewModel.dismissBackupResultDialog() }
        )
    }

    if (uiState.isImporting && uiState.pendingEncryptedImportUri == null) {
        dev.voicejournal.ui.components.BackupRestoreProgressDialog(
            progressText = uiState.backupProgressText
        )
    }

    val listState = rememberLazyListState()

    // Smooth sort repositioning with fluid animation ONLY when user changes sort option
    var prevSortOption by remember { mutableStateOf<SortOption?>(null) }
    val isFeedLoaded = uiState.feedState !is FeedState.Loading
    LaunchedEffect(uiState.sortOption, isFeedLoaded) {
        if (!isFeedLoaded) return@LaunchedEffect
        if (prevSortOption != null && prevSortOption != uiState.sortOption) {
            listState.animateScrollToItem(0)
        }
        prevSortOption = uiState.sortOption
    }

    // Auto-close search if list is scrolled and search query is empty
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            if (uiState.isSearchActive && uiState.searchQuery.isEmpty()) {
                viewModel.toggleSearch()
            }
            keyboardController?.hide()
        }
    }

    var pendingNavEntryId by rememberSaveable { mutableStateOf<Long?>(null) }

    val hasFilters = uiState.filterState.selectedTags.isNotEmpty() ||
                     uiState.filterState.selectedPeople.isNotEmpty() ||
                     uiState.filterState.selectedMoods.isNotEmpty()

    // Handle back button presses for selection mode, search bar, filters, and filter bar visibility when Journal tab is active
    BackHandler(enabled = isActiveTab && (selectionState.isSelectionMode || uiState.isSearchActive || hasFilters || isFilterBarVisible)) {
        if (selectionState.isSelectionMode) {
            viewModel.clearSelection()
        } else if (uiState.isSearchActive) {
            viewModel.toggleSearch()
        } else if (hasFilters) {
            viewModel.clearAllFilters()
        } else if (isFilterBarVisible) {
            isFilterBarVisible = false
        }
    }

    // Stop audio, clear selection & close search when leaving screen (only on true navigation away, not configuration change)
    DisposableEffect(pendingNavEntryId) {
        onDispose {
            val activity = context.findActivity()
            if (activity?.isChangingConfigurations != true) {
                viewModel.stopAudioOnLeave(pendingNavEntryId)
                if (uiState.isSearchActive) {
                    viewModel.toggleSearch()
                }
                if (selectionState.isSelectionMode) {
                    viewModel.clearSelection()
                }
                activeSheet = ActiveSheet.NONE
                showCategorizeSheet = false
                selectedMediaViewerEntryId = null
            }
        }
    }

    // Playback Error Dialog state
    var audioErrorDialogMessage by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(cardPlaybackState.status, cardPlaybackState.errorMessage) {
        if (cardPlaybackState.status == PlaybackStatus.Error && cardPlaybackState.errorMessage != null) {
            audioErrorDialogMessage = cardPlaybackState.errorMessage
            viewModel.clearPlaybackError()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audioErrorDialogMessage = null
            viewModel.clearPlaybackError()
        }
    }

    if (!audioErrorDialogMessage.isNullOrBlank()) {
        AppAlertDialog(
            onDismissRequest = { audioErrorDialogMessage = null },
            title = {
                Text(
                    text = "Playback Error",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = audioErrorDialogMessage ?: "",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { audioErrorDialogMessage = null }) {
                    Text(
                        text = "OK",
                        style = MaterialTheme.typography.labelLarge,
                        color = AppTheme.colors.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }

    val windowInfo = AppTheme.windowInfo
    val isCompactLandscape = windowInfo.isCompactLandscape
    val isNarrowPhone = windowInfo.isNarrowPhone
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }

    val canListScroll by remember {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    LaunchedEffect(canListScroll) {
        onScrollableChanged(canListScroll)
    }

    val hasFilterBar = uiState.isTopicsEnabled || uiState.isPeopleEnabled || uiState.isMoodEnabled
    val activeFilterCount =
        (if (uiState.isTopicsEnabled) uiState.filterState.selectedTags.size else 0) +
        (if (uiState.isPeopleEnabled) uiState.filterState.selectedPeople.size else 0) +
        (if (uiState.isMoodEnabled) uiState.filterState.selectedMoods.size else 0)

    LaunchedEffect(activeFilterCount) {
        if (activeFilterCount > 0) {
            isFilterBarVisible = true
        }
    }

    val hasActiveFiltersOrSearch =
        uiState.searchQuery.isNotBlank() ||
            (uiState.isTopicsEnabled && uiState.filterState.selectedTags.isNotEmpty()) ||
            (uiState.isPeopleEnabled && uiState.filterState.selectedPeople.isNotEmpty()) ||
            (uiState.isMoodEnabled && uiState.filterState.selectedMoods.isNotEmpty())
    val canManualReorder = uiState.sortOption == SortOption.MANUAL &&
        !hasActiveFiltersOrSearch &&
        !selectionState.isSelectionMode &&
        uiState.feedState is FeedState.Success
    val reorderState = rememberJournalReorderState(
        listState = listState,
        bottomClearanceDp = bottomContentClearance,
        onCommitOrder = { isPinnedSection, orderedIds ->
            viewModel.reorderEntriesInSection(isPinnedSection, orderedIds)
        }
    )
    LaunchedEffect(canManualReorder) {
        if (!canManualReorder) {
            reorderState.cancelDrag()
        }
    }

    val isFilterCollapsible = !isCompactLandscape &&
        hasFilterBar &&
        isFilterBarVisible &&
        !uiState.isSearchActive &&
        !selectionState.isSelectionMode &&
        uiState.feedState is FeedState.Success &&
        canListScroll

    val pullToRefreshState = rememberPullToRefreshState()
    val filterScrollState = rememberJournalFilterScrollState(
        isEnabled = isFilterCollapsible,
        isReducedMotion = isReducedMotion,
        isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        isPullToRefreshActive = { pullToRefreshState.distanceFraction > 0f || uiState.isRefreshing },
        isPaused = { reorderState.isDragging }
    )

    LaunchedEffect(isFilterBarVisible) {
        if (isFilterBarVisible) {
            filterScrollState.resetExpanded()
        }
    }

    LaunchedEffect(reselectTrigger) {
        if (reselectTrigger > 0) {
            filterScrollState.resetExpanded()
            listState.animateScrollToItem(0)
        }
    }
    val currentSourceEntries = (uiState.feedState as? FeedState.Success)?.entries ?: emptyList()
    val displayedEntries = reorderState.displayEntries(currentSourceEntries)
    val latestDisplayedEntries by rememberUpdatedState(displayedEntries)
    var containerRootTop by remember { mutableFloatStateOf(0f) }
    var containerRootLeft by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                if (coordinates.isAttached) {
                    val pos = coordinates.positionInRoot()
                    containerRootLeft = pos.x
                    containerRootTop = pos.y
                }
            }
            .pointerInput(canManualReorder, reorderState) {
                if (!canManualReorder) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val downRootX = containerRootLeft + down.position.x
                    val downRootY = containerRootTop + down.position.y
                    val hitTarget = reorderState.findHitHandle(downRootX, downRootY) ?: return@awaitEachGesture

                    // Require a deliberate hold (~550 ms) without scrolling before activating drag
                    val holdTimeoutMs = 550L
                    val touchSlop = viewConfiguration.touchSlop
                    reorderState.isPendingHandleHold = true
                    var holdActivated = false
                    var holdRootY = downRootY
                    try {
                        val releasedOrMoved = withTimeoutOrNull(holdTimeoutMs) {
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                                if (!change.pressed) return@withTimeoutOrNull true
                                val dist = hypot(
                                    (change.position.x - down.position.x).toDouble(),
                                    (change.position.y - down.position.y).toDouble()
                                ).toFloat()
                                if (dist > touchSlop) return@withTimeoutOrNull true
                                holdRootY = containerRootTop + change.position.y
                            }
                            @Suppress("UNREACHABLE_CODE")
                            true
                        }
                        holdActivated = releasedOrMoved == null
                    } finally {
                        if (!holdActivated) {
                            reorderState.isPendingHandleHold = false
                        }
                    }

                    if (!holdActivated) return@awaitEachGesture

                    down.consume()
                    reorderState.startDrag(
                        entryId = hitTarget.entryId,
                        isPinned = hitTarget.isPinned,
                        currentEntries = latestDisplayedEntries,
                        pointerRootY = holdRootY
                    )

                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                reorderState.endDrag()
                                break
                            }
                            if (!change.pressed) {
                                change.consume()
                                reorderState.endDrag()
                                break
                            }
                            val currentRootY = containerRootTop + change.position.y
                            change.consume()
                            reorderState.updatePointerPosition(currentRootY)
                        }
                    } finally {
                        reorderState.isPendingHandleHold = false
                        if (reorderState.isDragging) {
                            reorderState.endDrag()
                        }
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppTheme.colors.background)
                .nestedScroll(bottomNavScrollState.nestedScrollConnection)
                .nestedScroll(filterScrollState.nestedScrollConnection)
        ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppTheme.colors.background)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(1f)
                            .background(AppTheme.colors.background)
                    ) {
                        JournalHeader(
                            isSearchActive = uiState.isSearchActive,
                            searchQuery = uiState.searchQuery,
                            onSearchToggle = { viewModel.toggleSearch() },
                            onSearchQueryChange = { query -> viewModel.setSearchQuery(query) },
                            onSettingsClick = { navController.navigate(Screen.Settings.route) },
                            onMenuClick = onOpenDrawer,
                            hasFilterBar = hasFilterBar,
                            isFilterBarVisible = isFilterBarVisible,
                            activeFilterCount = activeFilterCount,
                            onFilterToggle = {
                                if (isFilterBarVisible && !isCompactLandscape && filterScrollState.visibleFraction < 0.5f) {
                                    filterScrollState.resetExpanded()
                                } else {
                                    isFilterBarVisible = !isFilterBarVisible
                                }
                            },
                            isSelectionMode = selectionState.isSelectionMode,
                            selectedCount = selectionState.selectedEntryIds.size,
                            areAllSelectedPinned = remember(selectionState.selectedEntryIds, uiState.entries) {
                                val selected = uiState.entries.filter { it.id in selectionState.selectedEntryIds }
                                selected.isNotEmpty() && selected.all { it.isPinned }
                            },
                            isNotesOrganisationEnabled = uiState.isNotesOrganisationEnabled,
                            isFolderEnabled = uiState.isFolderEnabled,
                            isTopicsEnabled = uiState.isTopicsEnabled,
                            isPeopleEnabled = uiState.isPeopleEnabled,
                            onPinSelected = {
                                val targetIds = selectionState.selectedEntryIds.toList()
                                val count = targetIds.size
                                val selectedEntries = uiState.entries.filter { it.id in targetIds }
                                val willPin = selectedEntries.any { !it.isPinned }
                                viewModel.togglePinSelectedEntries()
                                if (count > 0) {
                                    val msg = if (willPin) "Note Pinned" else "Note Unpinned"
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        val result = snackbarHostState.showSnackbar(
                                            message = msg,
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            viewModel.setPinnedEntries(targetIds, !willPin)
                                        }
                                    }
                                }
                            },
                            onCategorizeSelected = { showCategorizeSheet = true },
                            onDeleteSelected = { showDeleteDialog = true },
                            onClearSelection = { viewModel.clearSelection() },
                            filterContent = if (isCompactLandscape && !uiState.isSearchActive && hasFilterBar && isFilterBarVisible) {
                                {
                                    FilterBar(
                                        selectedTagsCount = uiState.filterState.selectedTags.size,
                                        selectedPeopleCount = uiState.filterState.selectedPeople.size,
                                        selectedMoodsCount = uiState.filterState.selectedMoods.size,
                                        selectedTags = uiState.filterState.selectedTags,
                                        selectedPeople = uiState.filterState.selectedPeople,
                                        selectedMoods = uiState.filterState.selectedMoods,
                                        isTopicsEnabled = uiState.isTopicsEnabled,
                                        isPeopleEnabled = uiState.isPeopleEnabled,
                                        isMoodEnabled = uiState.isMoodEnabled,
                                        onAllClick = { viewModel.clearAllFilters() },
                                        onTagsClick = { activeSheet = ActiveSheet.TAGS },
                                        onPeopleClick = { activeSheet = ActiveSheet.PEOPLE },
                                        onMoodClick = { activeSheet = ActiveSheet.MOOD }
                                    )
                                }
                            } else null
                        )
                    }
                    AnimatedVisibility(
                        visible = !isCompactLandscape && hasFilterBar && isFilterBarVisible && !uiState.isSearchActive && !selectionState.isSelectionMode,
                        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(0f)
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    filterScrollState.maxHeightPx = placeable.height.toFloat()
                                    val currentHeight = (placeable.height + filterScrollState.offsetPx.roundToInt())
                                        .coerceAtLeast(0)
                                    layout(placeable.width, currentHeight) {
                                        placeable.placeRelative(0, filterScrollState.offsetPx.roundToInt())
                                    }
                                }
                                .graphicsLayer {
                                    alpha = filterScrollState.visibleFraction
                                }
                                .padding(bottom = Spacing.SpaceX2s)
                        ) {
                            FilterBar(
                                selectedTagsCount = uiState.filterState.selectedTags.size,
                                selectedPeopleCount = uiState.filterState.selectedPeople.size,
                                selectedMoodsCount = uiState.filterState.selectedMoods.size,
                                selectedTags = uiState.filterState.selectedTags,
                                selectedPeople = uiState.filterState.selectedPeople,
                                selectedMoods = uiState.filterState.selectedMoods,
                                isTopicsEnabled = uiState.isTopicsEnabled,
                                isPeopleEnabled = uiState.isPeopleEnabled,
                                isMoodEnabled = uiState.isMoodEnabled,
                                onAllClick = { viewModel.clearAllFilters() },
                                onTagsClick = { activeSheet = ActiveSheet.TAGS },
                                onPeopleClick = { activeSheet = ActiveSheet.PEOPLE },
                                onMoodClick = { activeSheet = ActiveSheet.MOOD }
                            )
                        }
                    }
                }
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refreshFeed() },
            state = pullToRefreshState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AppTheme.colors.background)
        ) {
            // Render State Matrix
            when (val state = uiState.feedState) {
                is FeedState.Loading -> {
                    if (uiState.journalFeedStyle == JournalFeedStyle.CLASSIC) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(AppTheme.colors.background)
                        )
                    } else {
                        JournalFeedSkeleton(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(AppTheme.colors.background)
                                .padding(bottom = bottomContentClearance)
                        )
                    }
                }
                is FeedState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(Spacing.SpaceLg)
                            .padding(bottom = bottomContentClearance),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(Radius.RadiusMd),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isNarrowPhone) {
                                Column(
                                    modifier = Modifier.padding(Spacing.SpaceLg),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Error",
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Spacer(modifier = Modifier.width(Spacing.SpaceMd))
                                        Text(
                                            text = state.message,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    AppCompactPillButton(
                                        onClick = { viewModel.retryFeedLoad() },
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("Retry", maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.padding(Spacing.SpaceLg),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Error",
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Spacer(modifier = Modifier.width(Spacing.SpaceMd))
                                        Text(
                                            text = state.message,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    AppCompactPillButton(
                                        onClick = { viewModel.retryFeedLoad() },
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text("Retry", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
                is FeedState.EmptyGlobal -> {
                    val colors = AppTheme.colors
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(Spacing.Space2Xl)
                            .padding(bottom = bottomContentClearance),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val barColor = colors.primary.copy(alpha = 0.35f)
                        val centerBarColor = colors.primary.copy(alpha = 0.8f)
                        Canvas(
                            modifier = Modifier
                                .width(104.dp)
                                .height(40.dp)
                        ) {
                            val heights = listOf(0.30f, 0.56f, 0.84f, 1.0f, 0.72f, 0.46f, 0.26f)
                            val count = heights.size
                            val barWidth = 4.dp.toPx()
                            val gap = (size.width - (count * barWidth)) / (count - 1).coerceAtLeast(1)
                            heights.forEachIndexed { idx, fraction ->
                                val h = size.height * fraction
                                val x = idx * (barWidth + gap)
                                val y = (size.height - h) / 2f
                                drawRoundRect(
                                    color = if (idx == 3) centerBarColor else barColor,
                                    topLeft = Offset(x, y),
                                    size = Size(barWidth, h),
                                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(Spacing.SpaceLg))
                        Text(
                            text = "No journal entries yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                        Text(
                            text = "Capture your thoughts and voice notes to start your timeline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceXl))
                        AppPrimaryButton(
                            onClick = { navController.navigate(Screen.NoteDetail.createRoute(-1L)) },
                            shape = RoundedCornerShape(Radius.RadiusPill)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Create new entry",
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                            Text(
                                text = "Record Your First Note",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Spacer(modifier = Modifier.height(Spacing.SpaceMd))

                        AppSecondaryOutlinedButton(
                            onClick = {
                                dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                                importLauncher.launch(arrayOf("application/zip", "*/*"))
                            },
                            shape = RoundedCornerShape(Radius.RadiusPill)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Import Backup",
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                            Text(
                                text = "Import Backup",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                is FeedState.EmptyFiltered -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(Spacing.Space2Xl)
                            .padding(bottom = bottomContentClearance),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = FilterOffIcon,
                            contentDescription = "No matching entries",
                            tint = AppTheme.colors.textSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(IconSize.IconHero)
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceLg))
                        Text(
                            text = "No matching entries found",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                        Text(
                            text = "Try adjusting your filters or search terms.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceXl))
                        AppSecondaryOutlinedButton(
                            onClick = { viewModel.clearAllFilters() },
                            shape = RoundedCornerShape(Radius.RadiusPill)
                        ) {
                            Text(
                                text = "Clear Filters",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                is FeedState.Success -> {
                    val colors = AppTheme.colors
                    val isClassicStyle = uiState.journalFeedStyle == JournalFeedStyle.CLASSIC
                    val feedItems = remember(displayedEntries) {
                        JournalTimelineGrouper.groupEntries(displayedEntries)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = !reorderState.isDragging,
                            overscrollEffect = null,
                            contentPadding = PaddingValues(top = 0.dp, bottom = bottomContentClearance),
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coordinates ->
                                    if (coordinates.isAttached) {
                                        val bounds = coordinates.boundsInRoot()
                                        reorderState.updateListViewportBounds(bounds.top, bounds.bottom)
                                    }
                                }
                        ) {
                        if (!uiState.permissionGranted) {
                            item(key = "permission_banner") {
                                Surface(
                                    shape = RoundedCornerShape(Radius.RadiusMd),
                                    color = colors.primaryContainer,
                                    border = BorderStroke(Border.WidthThin, colors.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceXs)
                                ) {
                                    if (isNarrowPhone) {
                                        Column(
                                            modifier = Modifier.padding(Spacing.SpaceLg),
                                            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                        ) {
                                            Text(
                                                text = "Storage permission required to play voice notes and view media previews",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textPrimary
                                            )
                                            AppCompactPillButton(
                                                onClick = { viewModel.setPermissionGranted(true) },
                                                containerColor = colors.primary,
                                                contentColor = colors.onPrimary,
                                                modifier = Modifier.align(Alignment.End)
                                            ) {
                                                Text(
                                                    text = "Grant Permission",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.padding(Spacing.SpaceLg),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                                        ) {
                                            Text(
                                                text = "Storage permission required to play voice notes and view media previews",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            AppCompactPillButton(
                                                onClick = { viewModel.setPermissionGranted(true) },
                                                containerColor = colors.primary,
                                                contentColor = colors.onPrimary
                                            ) {
                                                Text(
                                                    text = "Grant Permission",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = feedItems,
                            key = { _, item -> item.key },
                            contentType = { _, item ->
                                when (item) {
                                    is JournalFeedItem.SectionHeader -> "section_header"
                                    is JournalFeedItem.EntryItem -> "journal_entry"
                                }
                            }
                        ) { index, feedItem ->
                            when (feedItem) {
                                is JournalFeedItem.SectionHeader -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = Spacing.SpaceLg,
                                                end = Spacing.SpaceLg,
                                                top = if (index == 0) 0.dp else Spacing.SpaceMd,
                                                bottom = if (index == 0) 2.dp else Spacing.SpaceX2s
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (index == 0) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                                                ) {
                                                    Text(
                                                        text = feedItem.title,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (feedItem.title == "Pinned") colors.primary else colors.textSecondary
                                                    )
                                                    Text(
                                                        text = "· ${feedItem.count}",
                                                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                                        color = colors.textSecondary.copy(alpha = 0.8f)
                                                    )
                                                }
                                                FeedSortButton(
                                                    currentSortOption = uiState.sortOption,
                                                    onSortOptionSelect = { option -> viewModel.setSortOption(option) }
                                                )
                                            } else {
                                                Text(
                                                    text = feedItem.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (feedItem.title == "Pinned") colors.primary else colors.textSecondary
                                                )
                                                Text(
                                                    text = "${feedItem.count}",
                                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                                    color = colors.textSecondary.copy(alpha = 0.8f)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(if (index == 0) 0.dp else Spacing.SpaceX2s))
                                        HorizontalDivider(color = colors.sectionDivider)
                                    }
                                }

                                is JournalFeedItem.EntryItem -> {
                                    val entry = feedItem.entry
                                    val isPlaying by remember(entry.id) {
                                        derivedStateOf {
                                            cardPlaybackState.activeEntryId == entry.id && cardPlaybackState.status == PlaybackStatus.Playing
                                        }
                                    }
                                    val isBuffering by remember(entry.id) {
                                        derivedStateOf {
                                            cardPlaybackState.activeEntryId == entry.id && cardPlaybackState.status == PlaybackStatus.Buffering
                                        }
                                    }
                                    val isAudioError by remember(entry.id) {
                                        derivedStateOf {
                                            cardPlaybackState.activeEntryId == entry.id && cardPlaybackState.status == PlaybackStatus.Error
                                        }
                                    }
                                    val isActiveEntry by remember(entry.id) {
                                        derivedStateOf {
                                            cardPlaybackState.activeEntryId == entry.id &&
                                                (cardPlaybackState.status == PlaybackStatus.Playing ||
                                                    cardPlaybackState.status == PlaybackStatus.Buffering)
                                        }
                                    }
                                    val currentPos by remember(entry.id) {
                                        derivedStateOf {
                                            if (cardPlaybackState.activeEntryId == entry.id) cardPlaybackState.currentPositionMs else 0L
                                        }
                                    }

                                    val feedStyle = uiState.journalFeedStyle
                                    val isSelected = entry.id in selectionState.selectedEntryIds
                                    val showBottomDivider = feedStyle != JournalFeedStyle.CLASSIC &&
                                        feedItems.getOrNull(index + 1) is JournalFeedItem.EntryItem

                                    val activeTrackIdForEntry = if (cardPlaybackState.activeEntryId == entry.id &&
                                        cardPlaybackState.status != PlaybackStatus.Idle &&
                                        cardPlaybackState.status != PlaybackStatus.Error
                                    ) {
                                        cardPlaybackState.activeTrackId
                                    } else {
                                        null
                                    }

                                    val isDraggingThis = canManualReorder && reorderState.draggedEntryId == entry.id
                                    val ghostModifier = if (isDraggingThis) {
                                        Modifier.graphicsLayer { alpha = 0.28f }
                                    } else {
                                        Modifier
                                    }
                                    val placementModifier = if (reorderState.isDragging) {
                                        Modifier
                                    } else {
                                        Modifier.animateItem(placementSpec = null)
                                    }
                                    val reorderAccessibilityModifier = if (canManualReorder) {
                                        val sectionEntries = displayedEntries.filter { it.isPinned == entry.isPinned }
                                        val idxInSection = sectionEntries.indexOfFirst { it.id == entry.id }
                                        val actions = buildList {
                                            if (idxInSection > 0) {
                                                add(
                                                    CustomAccessibilityAction("Move up") {
                                                        viewModel.moveEntryByStep(entry.id, entry.isPinned, -1)
                                                        true
                                                    }
                                                )
                                            }
                                            if (idxInSection in 0 until sectionEntries.lastIndex) {
                                                add(
                                                    CustomAccessibilityAction("Move down") {
                                                        viewModel.moveEntryByStep(entry.id, entry.isPinned, 1)
                                                        true
                                                    }
                                                )
                                            }
                                        }
                                        if (actions.isNotEmpty()) {
                                            Modifier.semantics { customActions = actions }
                                        } else {
                                            Modifier
                                        }
                                    } else {
                                        Modifier
                                    }
                                    val dragHandleSlot: (@Composable (Modifier) -> Unit)? = if (canManualReorder) {
                                        { handleModifier ->
                                            NoteDragHandle(
                                                entryId = entry.id,
                                                isPinned = entry.isPinned,
                                                isDragging = isDraggingThis,
                                                reorderState = reorderState,
                                                registerBounds = !isDraggingThis,
                                                modifier = handleModifier
                                            )
                                        }
                                    } else {
                                        null
                                    }

                                    if (isClassicStyle) {
                                        EntryCard(
                                            entry = entry,
                                            activeTrackId = activeTrackIdForEntry,
                                            isPlaying = isPlaying,
                                            isBuffering = isBuffering,
                                            isAudioError = isAudioError,
                                            currentPositionMs = currentPos,
                                            timeFormat = uiState.timeFormat,
                                            isMoodEnabled = uiState.isMoodEnabled,
                                            isActiveEntry = false,
                                            isClassicCardStyle = true,
                                            feedStyle = feedStyle,
                                            onPlayPauseTrackClick = { track ->
                                                if (selectionState.isSelectionMode) {
                                                    viewModel.toggleEntrySelection(entry.id)
                                                } else {
                                                    viewModel.playTrack(entry, track)
                                                }
                                            },
                                            onSeekTrackFraction = { track, fraction -> viewModel.seekTrackToFraction(entry, track, fraction) },
                                            onCardClick = {
                                                if (selectionState.isSelectionMode) {
                                                    viewModel.toggleEntrySelection(entry.id)
                                                } else {
                                                    pendingNavEntryId = entry.id
                                                    navController.navigate(Screen.NoteDetail.createRoute(entry.id))
                                                }
                                            },
                                            onImageClick = { imgIdx ->
                                                if (selectionState.isSelectionMode) {
                                                    viewModel.toggleEntrySelection(entry.id)
                                                } else {
                                                    selectedMediaViewerEntryId = entry.id
                                                    selectedMediaViewerIndex = imgIdx
                                                }
                                            },
                                            isSelected = isSelected,
                                            onLongClick = {
                                                if (!reorderState.isPendingHandleHold && !reorderState.isDragging) {
                                                    viewModel.toggleEntrySelection(entry.id)
                                                }
                                            },
                                            showDragHandle = canManualReorder,
                                            isDragging = isDraggingThis,
                                            dragHandle = dragHandleSlot,
                                            modifier = placementModifier
                                                .then(ghostModifier)
                                                .then(reorderAccessibilityModifier)
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(placementModifier)
                                                .then(ghostModifier)
                                                .then(reorderAccessibilityModifier)
                                        ) {
                                            EntryCard(
                                                entry = entry,
                                                activeTrackId = activeTrackIdForEntry,
                                                isPlaying = isPlaying,
                                                isBuffering = isBuffering,
                                                isAudioError = isAudioError,
                                                currentPositionMs = currentPos,
                                                timeFormat = uiState.timeFormat,
                                                isMoodEnabled = uiState.isMoodEnabled,
                                                isActiveEntry = isActiveEntry,
                                                isClassicCardStyle = false,
                                                feedStyle = feedStyle,
                                                onPlayPauseTrackClick = { track ->
                                                    if (selectionState.isSelectionMode) {
                                                        viewModel.toggleEntrySelection(entry.id)
                                                    } else {
                                                        viewModel.playTrack(entry, track)
                                                    }
                                                },
                                                onSeekTrackFraction = { track, fraction -> viewModel.seekTrackToFraction(entry, track, fraction) },
                                                onCardClick = {
                                                    if (selectionState.isSelectionMode) {
                                                        viewModel.toggleEntrySelection(entry.id)
                                                    } else {
                                                        pendingNavEntryId = entry.id
                                                        navController.navigate(Screen.NoteDetail.createRoute(entry.id))
                                                    }
                                                },
                                                onImageClick = { imgIdx ->
                                                    if (selectionState.isSelectionMode) {
                                                        viewModel.toggleEntrySelection(entry.id)
                                                    } else {
                                                        selectedMediaViewerEntryId = entry.id
                                                        selectedMediaViewerIndex = imgIdx
                                                    }
                                                },
                                                isSelected = isSelected,
                                                onLongClick = {
                                                if (!reorderState.isPendingHandleHold && !reorderState.isDragging) {
                                                    viewModel.toggleEntrySelection(entry.id)
                                                }
                                            },
                                                showDragHandle = canManualReorder,
                                                isDragging = isDraggingThis,
                                                dragHandle = dragHandleSlot
                                            )
                                            if (showBottomDivider && !isDraggingThis) {
                                                HorizontalDivider(
                                                    color = colors.divider,
                                                    modifier = Modifier.padding(horizontal = Spacing.SpaceLg)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        }

                        // Crisp insertion drop indicator line showing exact landing position
                        val dropY = if (canManualReorder) reorderState.dropIndicatorY else null
                        if (dropY != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.SpaceLg)
                                    .graphicsLayer { translationY = dropY - 4.dp.toPx() }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(colors.primary, androidx.compose.foundation.shape.CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.dp)
                                        .background(colors.primary, RoundedCornerShape(Radius.RadiusPill))
                                )
                            }
                        }

                        // True floating overlay for the dragged note: guaranteed above all LazyColumn
                        // items and drop indicator so nothing underneath can ever overlap or bleed through.
                        val draggedEntry = if (canManualReorder) {
                            reorderState.draggedEntryId?.let { activeId ->
                                displayedEntries.firstOrNull { it.id == activeId }
                            }
                        } else {
                            null
                        }
                        if (draggedEntry != null) {
                            val feedStyle = uiState.journalFeedStyle
                            val isSelected = draggedEntry.id in selectionState.selectedEntryIds
                            val isPlayingOverlay = cardPlaybackState.activeEntryId == draggedEntry.id &&
                                cardPlaybackState.status == PlaybackStatus.Playing
                            val isBufferingOverlay = cardPlaybackState.activeEntryId == draggedEntry.id &&
                                cardPlaybackState.status == PlaybackStatus.Buffering
                            val isAudioErrorOverlay = cardPlaybackState.activeEntryId == draggedEntry.id &&
                                cardPlaybackState.status == PlaybackStatus.Error
                            val isActiveOverlay = cardPlaybackState.activeEntryId == draggedEntry.id &&
                                (cardPlaybackState.status == PlaybackStatus.Playing ||
                                    cardPlaybackState.status == PlaybackStatus.Buffering)
                            val activeTrackOverlay = if (cardPlaybackState.activeEntryId == draggedEntry.id &&
                                cardPlaybackState.status != PlaybackStatus.Idle &&
                                cardPlaybackState.status != PlaybackStatus.Error
                            ) {
                                cardPlaybackState.activeTrackId
                            } else {
                                null
                            }
                            val currentPosOverlay = if (cardPlaybackState.activeEntryId == draggedEntry.id) {
                                cardPlaybackState.currentPositionMs
                            } else {
                                0L
                            }
                            var overlayHeightPx by remember(draggedEntry.id) { mutableIntStateOf(0) }
                            val overlayHandle: (@Composable (Modifier) -> Unit) = { handleMod ->
                                NoteDragHandle(
                                    entryId = draggedEntry.id,
                                    isPinned = draggedEntry.isPinned,
                                    isDragging = true,
                                    reorderState = reorderState,
                                    registerBounds = false,
                                    modifier = handleMod
                                )
                            }
                            val overlayContainerModifier = if (isClassicStyle) {
                                Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { overlayHeightPx = it.height }
                                    .graphicsLayer {
                                        translationY = reorderState.overlayTranslationY(draggedEntry.id, overlayHeightPx)
                                        scaleX = 1.015f
                                        scaleY = 1.015f
                                    }
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { overlayHeightPx = it.height }
                                    .graphicsLayer {
                                        translationY = reorderState.overlayTranslationY(draggedEntry.id, overlayHeightPx)
                                        scaleX = 1.015f
                                        scaleY = 1.015f
                                    }
                                    .padding(horizontal = Spacing.SpaceXs)
                                    .clip(RoundedCornerShape(Radius.RadiusLg))
                                    .background(
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(Radius.RadiusLg)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = colors.primary.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(Radius.RadiusLg)
                                    )
                            }
                            Box(modifier = overlayContainerModifier) {
                                EntryCard(
                                    entry = draggedEntry,
                                    activeTrackId = activeTrackOverlay,
                                    isPlaying = isPlayingOverlay,
                                    isBuffering = isBufferingOverlay,
                                    isAudioError = isAudioErrorOverlay,
                                    currentPositionMs = currentPosOverlay,
                                    timeFormat = uiState.timeFormat,
                                    isMoodEnabled = uiState.isMoodEnabled,
                                    isActiveEntry = isActiveOverlay,
                                    isClassicCardStyle = isClassicStyle,
                                    feedStyle = feedStyle,
                                    onCardClick = {},
                                    onImageClick = {},
                                    isSelected = isSelected,
                                    onLongClick = {},
                                    showDragHandle = true,
                                    isDragging = true,
                                    dragHandle = overlayHandle
                                )
                            }
                        }
                    }
                }
            }

            // Full-screen Media Viewer Dialog (read-only from feed, note-scoped paging)
            selectedMediaViewerEntryId?.let { viewerEntryId ->
                val viewerEntry = remember(viewerEntryId, uiState.entries) {
                    uiState.entries.find { it.id == viewerEntryId }
                }
                val viewerMedia = viewerEntry?.images.orEmpty()
                if (viewerEntry != null && viewerMedia.isNotEmpty()) {
                    val viewerItems = remember(viewerMedia) { viewerMedia.toMediaAttachments() }
                    MediaViewerDialog(
                        state = MediaViewerState(
                            items = viewerItems,
                            initialIndex = selectedMediaViewerIndex.coerceIn(0, viewerItems.lastIndex),
                            noteTitle = viewerEntry.title,
                            noteTimestampMs = viewerEntry.timestamp,
                            canEdit = false
                        ),
                        timeFormat = uiState.timeFormat,
                        onDismiss = { selectedMediaViewerEntryId = null }
                    )
                } else {
                    selectedMediaViewerEntryId = null
                }
            }

            // Confirmation Move to Trash Dialog
            if (showDeleteDialog) {
                val count = selectionState.selectedEntryIds.size
                dev.voicejournal.ui.components.MoveToTrashDialog(
                    message = "Are you sure you want to move $count selected note(s) to Trash?",
                    onConfirm = {
                        viewModel.deleteSelectedEntries()
                        showDeleteDialog = false
                    },
                    onDismiss = { showDeleteDialog = false }
                )
            }

            // Batch Categorize Modal Sheet
            if (showCategorizeSheet) {
                val selectedEntries = remember(selectionState.selectedEntryIds, uiState.entries) {
                    uiState.entries.filter { it.id in selectionState.selectedEntryIds }
                }
                val appliedFolder = remember(selectedEntries) {
                    if (selectedEntries.isNotEmpty()) {
                        val firstFolders = selectedEntries.first().tags
                            .filter { it.type == TagType.FOLDER }
                            .map { it.name.trim().trimStart('#', '@').trim() }
                            .filter { it.isNotBlank() }
                            .distinctBy { it.lowercase() }
                        val commonFolders = selectedEntries.drop(1).fold(firstFolders) { acc, entry ->
                            val entryFolders = entry.tags
                                .filter { it.type == TagType.FOLDER }
                                .map { it.name.trim().trimStart('#', '@').trim() }
                            acc.filter { folder -> entryFolders.any { it.equals(folder, ignoreCase = true) } }
                        }
                        commonFolders.firstOrNull()
                            ?: selectedEntries.flatMap { it.tags }
                                .firstOrNull { it.type == TagType.FOLDER }
                                ?.name?.trim()?.trimStart('#', '@')?.trim()
                    } else null
                }
                val appliedTagNames = remember(selectedEntries) {
                    if (selectedEntries.isNotEmpty()) {
                        val firstTags = selectedEntries.first().tags
                            .map { it.name.trim().trimStart('#', '@').trim() }
                            .filter { it.isNotBlank() }
                            .distinctBy { it.lowercase() }
                        selectedEntries.drop(1).fold(firstTags) { acc, entry ->
                            val entryCleanTags = entry.tags
                                .map { it.name.trim().trimStart('#', '@').trim() }
                                .filter { it.isNotBlank() }
                            acc.filter { tag -> entryCleanTags.any { it.equals(tag, ignoreCase = true) } }
                        }.toSet()
                    } else emptySet()
                }

                BatchCategorizeSheet(
                    selectedCount = selectionState.selectedEntryIds.size,
                    isFolderEnabled = uiState.isFolderEnabled,
                    isTopicsEnabled = uiState.isTopicsEnabled,
                    isPeopleEnabled = uiState.isPeopleEnabled,
                    availableFolders = uiState.availableTags.filter { it.type == TagType.FOLDER }.map { it.name.trim().trimStart('#', '@').trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() },
                    availableTags = uiState.availableTags.filter { it.type == TagType.TOPIC },
                    availablePeople = uiState.availablePeople,
                    appliedFolder = appliedFolder,
                    appliedTagNames = appliedTagNames,
                    onApply = { targetFolder, tagsToAssign, tagsToRemove, folderToRemove ->
                        val count = selectionState.selectedEntryIds.size
                        viewModel.batchCategorizeSelectedEntries(targetFolder, tagsToAssign, tagsToRemove, folderToRemove)
                        showCategorizeSheet = false
                        Toast.makeText(context, "Updated $count notes", Toast.LENGTH_SHORT).show()
                    },
                    onDismissRequest = { showCategorizeSheet = false }
                )
            }

            // Bottom Sheets for Filter Options
            when (activeSheet) {
                ActiveSheet.TAGS -> {
                    TopicFilterBottomSheet(
                        availableTags = uiState.availableTags.filter { it.type == TagType.TOPIC },
                        selectedTagNames = uiState.filterState.selectedTags,
                        onTagToggle = { tagName -> viewModel.toggleTagFilter(tagName) },
                        onClearAll = { viewModel.clearAllFilters() },
                        onDismissRequest = { activeSheet = ActiveSheet.NONE }
                    )
                }
                ActiveSheet.PEOPLE -> {
                    PeopleFilterBottomSheet(
                        availablePeople = uiState.availablePeople,
                        selectedPeople = uiState.filterState.selectedPeople,
                        onPersonToggle = { person -> viewModel.togglePersonFilter(person) },
                        onClearAll = { viewModel.clearAllFilters() },
                        onDismissRequest = { activeSheet = ActiveSheet.NONE }
                    )
                }
                ActiveSheet.MOOD -> {
                    MoodFilterBottomSheet(
                        selectedMoods = uiState.filterState.selectedMoods,
                        onMoodToggle = { mood -> viewModel.toggleMoodFilter(mood) },
                        onClearAll = { viewModel.clearAllFilters() },
                        onDismissRequest = { activeSheet = ActiveSheet.NONE }
                    )
                }
                ActiveSheet.NONE -> {}
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomContentClearance + Spacing.SpaceXs)
        ) { data ->
            val colors = AppTheme.colors
            Surface(
                shape = RoundedCornerShape(Radius.RadiusPill),
                color = colors.surface,
                contentColor = colors.textPrimary,
                shadowElevation = 6.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                modifier = Modifier.wrapContentWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                    modifier = Modifier.padding(
                        start = Spacing.SpaceLg,
                        end = Spacing.SpaceXs,
                        top = Spacing.SpaceX2s,
                        bottom = Spacing.SpaceX2s
                    )
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                    data.visuals.actionLabel?.let { actionLabel ->
                        TextButton(
                            onClick = { data.performAction() },
                            contentPadding = PaddingValues(horizontal = Spacing.SpaceXs, vertical = 0.dp),
                            modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 32.dp)
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
