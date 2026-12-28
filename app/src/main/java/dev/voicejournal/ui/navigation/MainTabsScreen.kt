package dev.voicejournal.ui.navigation

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlin.math.abs
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.voicejournal.domain.model.LocalNavigationBarConfig
import dev.voicejournal.ui.calendar.CalendarScreen
import dev.voicejournal.ui.designsystem.motion.NavigationMotion
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.insight.InsightScreen
import dev.voicejournal.ui.journal.FeedState
import dev.voicejournal.ui.journal.JournalScreen
import dev.voicejournal.ui.journal.JournalViewModel
import dev.voicejournal.ui.journal.components.JournalDrawerContent
import dev.voicejournal.ui.journal.components.MicFab
import dev.voicejournal.ui.util.findActivity
import kotlinx.coroutines.launch

@Composable
fun MainTabsScreen(
    navController: NavController,
    initialTab: Int = 0,
    initialPerson: String? = null,
    initialTag: String? = null,
    navNonce: Long = 0L,
    journalViewModel: JournalViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val navConfig = LocalNavigationBarConfig.current
    val isWideLayout = AppTheme.windowInfo.isWideLayout
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }

    val journalUiState by journalViewModel.uiState.collectAsStateWithLifecycle()
    val journalSelectionState by journalViewModel.selectionState.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val pagerState = rememberPagerState(
        initialPage = initialTab.coerceIn(0, 2),
        pageCount = { 3 }
    )

    var journalReselectTrigger by remember { mutableIntStateOf(0) }
    var isJournalScrollable by rememberSaveable { mutableStateOf(false) }
    var isCalendarScrollable by rememberSaveable { mutableStateOf(false) }
    var isInsightScrollable by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(navNonce) {
        if (navNonce != 0L) {
            val targetPage = initialTab.coerceIn(0, 2)
            if (pagerState.currentPage != targetPage) {
                if (isReducedMotion) {
                    pagerState.scrollToPage(targetPage)
                } else {
                    pagerState.animateScrollToPage(targetPage)
                }
            }
        }
    }

    LaunchedEffect(initialPerson, initialTag) {
        if (!initialPerson.isNullOrEmpty()) {
            journalViewModel.setPersonFilter(initialPerson)
            if (pagerState.currentPage != 0) pagerState.scrollToPage(0)
        } else if (!initialTag.isNullOrEmpty()) {
            journalViewModel.setTagFilter(initialTag)
            if (pagerState.currentPage != 0) pagerState.scrollToPage(0)
        }
    }

    val activeTabScrollable = when (pagerState.currentPage) {
        0 -> isJournalScrollable
        1 -> isCalendarScrollable
        2 -> isInsightScrollable
        else -> false
    }

    val keepBottomNavVisible = navConfig.disableAutoHide ||
        !activeTabScrollable ||
        (pagerState.currentPage == 0 && (journalUiState.isSearchActive || journalSelectionState.isSelectionMode))

    val bottomNavScrollState = rememberBottomNavScrollState(
        disableAutoHide = keepBottomNavVisible,
        isReducedMotion = isReducedMotion
    )

    LaunchedEffect(pagerState.currentPage) {
        bottomNavScrollState.resetVisible()
    }

    val exitToastRef = remember { mutableStateOf<Toast?>(null) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(pagerState.currentPage, drawerState.isOpen) {
        lastBackPressMs = 0L
    }

    DisposableEffect(Unit) {
        onDispose { exitToastRef.value?.cancel() }
    }

    BackHandler(enabled = true) {
        when {
            drawerState.isOpen -> {
                scope.launch { drawerState.close() }
            }
            pagerState.currentPage != 0 -> {
                scope.launch {
                    if (isReducedMotion) {
                        pagerState.scrollToPage(0)
                    } else {
                        pagerState.animateScrollToPage(0)
                    }
                }
            }
            else -> {
                val now = SystemClock.elapsedRealtime()
                if (now - lastBackPressMs <= 2000L) {
                    exitToastRef.value?.cancel()
                    context.findActivity()?.finish()
                } else {
                    lastBackPressMs = now
                    exitToastRef.value?.cancel()
                    exitToastRef.value = Toast.makeText(
                        context,
                        "Press back again to exit",
                        Toast.LENGTH_SHORT
                    ).also { it.show() }
                }
            }
        }
    }

    var isRightwardDragOnFirstPage by remember { mutableStateOf(false) }

    val drawerGesturesEnabled = pagerState.currentPage == 0 &&
        !journalSelectionState.isSelectionMode &&
        !journalUiState.isSearchActive

    val pagerSwipeEnabled = navConfig.enableTabSwipe &&
        !isRightwardDragOnFirstPage &&
        !(pagerState.currentPage == 0 && (journalSelectionState.isSelectionMode || journalUiState.isSearchActive))

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerGesturesEnabled,
        drawerContent = {
            JournalDrawerContent(
                isFolderEnabled = journalUiState.isFolderEnabled,
                onNavigateToArchive = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Screen.Archive.route)
                },
                onNavigateToDraft = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Screen.Draft.route)
                },
                onNavigateToFolders = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Screen.Folders.route)
                },
                onNavigateToTags = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Screen.Tags.route)
                },
                onNavigateToTrash = {
                    scope.launch { drawerState.close() }
                    navController.navigate(Screen.Trash.route)
                },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        BottomNavHostOverlay(
            navController = navController,
            scrollState = bottomNavScrollState,
            selectedPositionFloat = pagerState.currentPage + pagerState.currentPageOffsetFraction,
            onTabIndexSelected = { targetIndex ->
                scope.launch {
                    if (isReducedMotion) {
                        pagerState.scrollToPage(targetIndex)
                    } else {
                        pagerState.animateScrollToPage(targetIndex)
                    }
                }
            },
            onJournalReselected = {
                bottomNavScrollState.resetVisible()
                journalReselectTrigger++
            },
            snackbarHost = {
                if (pagerState.currentPage == 1) {
                    SnackbarHost(snackbarHostState)
                }
            },
            floatingActionButton = {
                val showFab = pagerState.currentPage == 0 && journalUiState.feedState !is FeedState.EmptyGlobal
                AnimatedVisibility(
                    visible = showFab,
                    enter = if (isReducedMotion) fadeIn() else fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = if (isReducedMotion) fadeOut() else fadeOut() + scaleOut(targetScale = 0.85f)
                ) {
                    MicFab(
                        onClick = { navController.navigate(Screen.NoteDetail.createRoute(-1L)) }
                    )
                }
            }
        ) { bottomContentClearance ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(touchSlop) {
                        var downX = 0f
                        var downY = 0f
                        var hasActiveDown = false
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val activePointers = event.changes.filter { it.pressed }
                                if (activePointers.isEmpty()) {
                                    isRightwardDragOnFirstPage = false
                                    hasActiveDown = false
                                } else {
                                    val newlyPressed = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                                    if (newlyPressed != null && !hasActiveDown) {
                                        downX = newlyPressed.position.x
                                        downY = newlyPressed.position.y
                                        hasActiveDown = true
                                        isRightwardDragOnFirstPage = false
                                    } else if (hasActiveDown && !isRightwardDragOnFirstPage &&
                                        pagerState.currentPage == 0 &&
                                        pagerState.currentPageOffsetFraction <= 0.001f
                                    ) {
                                        val primary = activePointers.first()
                                        val dx = primary.position.x - downX
                                        val dy = primary.position.y - downY
                                        if (dx > touchSlop * 0.5f && abs(dx) >= abs(dy)) {
                                            isRightwardDragOnFirstPage = true
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 2,
                    userScrollEnabled = pagerSwipeEnabled,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> JournalScreen(
                            navController = navController,
                            bottomContentClearance = bottomContentClearance,
                            bottomNavScrollState = bottomNavScrollState,
                            isActiveTab = pagerState.currentPage == 0 && !drawerState.isOpen,
                            reselectTrigger = journalReselectTrigger,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onScrollableChanged = { isJournalScrollable = it },
                            viewModel = journalViewModel
                        )
                        1 -> CalendarScreen(
                            navController = navController,
                            bottomContentClearance = bottomContentClearance,
                            bottomNavScrollState = bottomNavScrollState,
                            isExpandedLayout = isWideLayout,
                            snackbarHostState = snackbarHostState,
                            onScrollableChanged = { isCalendarScrollable = it }
                        )
                        2 -> InsightScreen(
                            navController = navController,
                            bottomContentClearance = bottomContentClearance,
                            bottomNavScrollState = bottomNavScrollState,
                            onScrollableChanged = { isInsightScrollable = it },
                            onFilterJournalByTag = { tag ->
                                journalViewModel.setTagFilter(tag)
                                scope.launch {
                                    if (isReducedMotion) {
                                        pagerState.scrollToPage(0)
                                    } else {
                                        pagerState.animateScrollToPage(0)
                                    }
                                }
                            },
                            onFilterJournalByPerson = { person ->
                                journalViewModel.setPersonFilter(person)
                                scope.launch {
                                    if (isReducedMotion) {
                                        pagerState.scrollToPage(0)
                                    } else {
                                        pagerState.animateScrollToPage(0)
                                    }
                                }
                            },
                            onNavigateToJournal = {
                                scope.launch {
                                    if (isReducedMotion) {
                                        pagerState.scrollToPage(0)
                                    } else {
                                        pagerState.animateScrollToPage(0)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
