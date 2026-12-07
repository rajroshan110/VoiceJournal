package dev.voicejournal.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import dev.voicejournal.ui.calendar.components.*
import dev.voicejournal.ui.journal.ActiveSheet
import dev.voicejournal.ui.journal.components.FilterBar
import dev.voicejournal.ui.journal.components.MoodFilterBottomSheet
import dev.voicejournal.ui.journal.components.PeopleFilterBottomSheet
import dev.voicejournal.ui.journal.components.TopicFilterBottomSheet
import dev.voicejournal.ui.journal.components.rememberJournalFilterScrollState
import kotlin.math.roundToInt
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.navigation.BottomNavScrollState
import dev.voicejournal.ui.navigation.Screen
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.Spacing
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(
    navController: NavController,
    bottomContentClearance: Dp,
    bottomNavScrollState: BottomNavScrollState,
    isExpandedLayout: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onScrollableChanged: (Boolean) -> Unit = {},
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isReducedMotion = remember(context) {
        dev.voicejournal.ui.designsystem.motion.NavigationMotion.isReducedMotion(context)
    }

    var activeSheet by rememberSaveable { mutableStateOf(ActiveSheet.NONE) }
    val coroutineScope = rememberCoroutineScope()

    val initialPage = remember {
        CalendarUtils.yearMonthToPage(uiState.currentYearMonth)
            .coerceIn(0, CalendarUtils.getMaxPage())
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { CalendarUtils.getPageCount() }
    )

    // Sync ViewModel when pager settles on a new month page
    LaunchedEffect(pagerState.settledPage) {
        val settledMonth = CalendarUtils.pageToYearMonth(pagerState.settledPage)
        if (settledMonth != uiState.currentYearMonth) {
            viewModel.setYearMonth(settledMonth)
        }
    }

    // Sync pager when ViewModel currentYearMonth changes externally
    LaunchedEffect(uiState.currentYearMonth) {
        val targetPage = CalendarUtils.yearMonthToPage(uiState.currentYearMonth)
            .coerceIn(0, CalendarUtils.getMaxPage())
        if (pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
            val diff = kotlin.math.abs(pagerState.currentPage - targetPage)
            if (isReducedMotion || diff > 1) {
                pagerState.scrollToPage(targetPage)
            } else {
                pagerState.animateScrollToPage(targetPage)
            }
        }
    }

    val displayYearMonth = remember(pagerState.currentPage) {
        CalendarUtils.pageToYearMonth(pagerState.currentPage)
    }


    val windowInfo = AppTheme.windowInfo
    val isCompactLandscape = windowInfo.isCompactLandscape

    var isDatePickerVisible by rememberSaveable { mutableStateOf(false) }

    if (isDatePickerVisible) {
        val selected = uiState.selectedDate ?: LocalDate.now()
        CalendarDatePickerDialog(
            initialDate = selected,
            onDateSelected = { year, month, day ->
                viewModel.jumpToDate(year, month, day)
                isDatePickerVisible = false
            },
            onDismiss = { isDatePickerVisible = false }
        )
    }

    val hasActiveFilters = uiState.filterState.selectedTags.isNotEmpty() ||
            uiState.filterState.selectedPeople.isNotEmpty() ||
            uiState.filterState.selectedMoods.isNotEmpty()

    val dayListState = rememberLazyListState()
    val canDayListScroll by remember {
        derivedStateOf { dayListState.canScrollForward || dayListState.canScrollBackward }
    }
    LaunchedEffect(canDayListScroll) {
        onScrollableChanged(canDayListScroll)
    }

    val hasFilterBar = uiState.isTopicsEnabled || uiState.isPeopleEnabled || uiState.isMoodEnabled
    val isFilterCollapsible = !isCompactLandscape && hasFilterBar && canDayListScroll
    val filterScrollState = rememberJournalFilterScrollState(
        isEnabled = isFilterCollapsible,
        isReducedMotion = isReducedMotion,
        isAtTop = { dayListState.firstVisibleItemIndex == 0 && dayListState.firstVisibleItemScrollOffset == 0 }
    )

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
                    MonthHeader(
                        yearMonth = displayYearMonth,
                        onPrevious = {
                            val targetPage = (pagerState.targetPage - 1).coerceAtLeast(0)
                            if (targetPage != pagerState.targetPage) {
                                coroutineScope.launch {
                                    if (isReducedMotion) {
                                        pagerState.scrollToPage(targetPage)
                                    } else {
                                        pagerState.animateScrollToPage(targetPage)
                                    }
                                }
                            }
                        },
                        onNext = {
                            val maxPage = CalendarUtils.getMaxPage()
                            val targetPage = (pagerState.targetPage + 1).coerceAtMost(maxPage)
                            if (targetPage != pagerState.targetPage) {
                                coroutineScope.launch {
                                    if (isReducedMotion) {
                                        pagerState.scrollToPage(targetPage)
                                    } else {
                                        pagerState.animateScrollToPage(targetPage)
                                    }
                                }
                            }
                        },
                        onDatePickerClick = { isDatePickerVisible = true },
                        onTitleClick = {
                            val now = LocalDate.now()
                            viewModel.jumpToDate(now.year, now.monthValue, now.dayOfMonth)
                        },
                        filterContent = if (isCompactLandscape && hasFilterBar) {
                            {
                                FilterBar(
                                    selectedTagsCount = uiState.filterState.selectedTags.size,
                                    selectedPeopleCount = uiState.filterState.selectedPeople.size,
                                    selectedMoodsCount = uiState.filterState.selectedMoods.size,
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
                if (!isCompactLandscape && hasFilterBar) {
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
                    ) {
                        FilterBar(
                            selectedTagsCount = uiState.filterState.selectedTags.size,
                            selectedPeopleCount = uiState.filterState.selectedPeople.size,
                            selectedMoodsCount = uiState.filterState.selectedMoods.size,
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(AppTheme.colors.background)
            ) {
            if (isExpandedLayout) {
                // Expanded / Medium Layout (Row - 50/50 Split)
                Row(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Left Pane: CalendarMonthPager
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        CalendarMonthPager(
                            pagerState = pagerState,
                            selectedDate = uiState.selectedDate,
                            currentYearMonth = uiState.currentYearMonth,
                            currentGridDays = uiState.gridDays,
                            entriesByDate = uiState.entriesByDate,
                            startOfWeek = uiState.startOfWeek,
                            onDateSelect = { dayItem -> viewModel.selectDate(dayItem.date) },
                            isCompact = isCompactLandscape
                        )
                    }

                    VerticalDivider(color = AppTheme.colors.divider)

                    // Right Pane: DayEntryList
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        DayEntryList(
                            selectedDate = uiState.selectedDate,
                            entries = uiState.selectedDateEntries,
                            hasActiveFilters = hasActiveFilters,
                            isLoading = uiState.isLoading,
                            onEntryClick = { entryId ->
                                navController.navigate(Screen.NoteDetail.createRoute(entryId))
                            },
                            onClearFiltersClick = { viewModel.clearAllFilters() },
                            timeFormat = uiState.timeFormat,
                            listState = dayListState,
                            bottomContentPadding = bottomContentClearance
                        )
                    }
                }
            } else {
                DayEntryList(
                    selectedDate = uiState.selectedDate,
                    entries = uiState.selectedDateEntries,
                    hasActiveFilters = hasActiveFilters,
                    isLoading = uiState.isLoading,
                    onEntryClick = { entryId ->
                        navController.navigate(Screen.NoteDetail.createRoute(entryId))
                    },
                    onClearFiltersClick = { viewModel.clearAllFilters() },
                    timeFormat = uiState.timeFormat,
                    listState = dayListState,
                    bottomContentPadding = bottomContentClearance,
                        headerContent = {
                        CalendarMonthPager(
                            pagerState = pagerState,
                            selectedDate = uiState.selectedDate,
                            currentYearMonth = uiState.currentYearMonth,
                            currentGridDays = uiState.gridDays,
                            entriesByDate = uiState.entriesByDate,
                            startOfWeek = uiState.startOfWeek,
                            onDateSelect = { dayItem -> viewModel.selectDate(dayItem.date) },
                            isCompact = isCompactLandscape
                        )
                    }
                )
            }
        }
    }

    // Modal Bottom Sheets for Filter Controls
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

@Composable
private fun CalendarDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    val isLandscape = windowInfo.isCompactLandscape || windowInfo.rawWidthDp > windowInfo.rawHeightDp

    var selectedEpochDay by rememberSaveable { mutableLongStateOf(initialDate.toEpochDay()) }
    var isYearPickerVisible by rememberSaveable { mutableStateOf(false) }

    val initialPage = remember {
        CalendarUtils.yearMonthToPage(YearMonth.of(initialDate.year, initialDate.monthValue))
            .coerceIn(0, CalendarUtils.getMaxPage())
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { CalendarUtils.getPageCount() }
    )
    val yearGridState = rememberLazyGridState()

    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }

    val onConfirm = {
        onDateSelected(
            selectedDate.year,
            selectedDate.monthValue,
            selectedDate.dayOfMonth
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(ComponentDimens.DialogCornerRadius),
            color = colors.surface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
            modifier = if (isLandscape) {
                Modifier
                    .widthIn(max = (windowInfo.normalizedWidthDp * 0.88f).dp.coerceAtMost(540.dp))
                    .heightIn(max = (windowInfo.normalizedHeightDp * 0.88f).dp.coerceAtMost(340.dp))
                    .padding(vertical = Spacing.SpaceX2s)
            } else {
                Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.SpaceLg)
            }
        ) {
            if (isLandscape) {
                val leftColumnWidth = (windowInfo.normalizedWidthDp * 0.24f).dp.coerceIn(116.dp, 150.dp)
                // Landscape: Date/Day on LEFT, Calendar on RIGHT simultaneously
                Row(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Left Column: Header (Year + Day/Date)
                    Box(
                        modifier = Modifier
                            .width(leftColumnWidth)
                            .fillMaxHeight()
                            .background(
                                colors.surfaceVariant,
                                RoundedCornerShape(
                                    topStart = ComponentDimens.DialogCornerRadius,
                                    bottomStart = ComponentDimens.DialogCornerRadius
                                )
                            )
                            .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Top
                        ) {
                            Text(
                                text = selectedDate.year.toString(),
                                color = if (isYearPickerVisible) colors.primary else colors.textSecondary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { isYearPickerVisible = true }
                            )
                            Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                            Text(
                                text = selectedDate.format(DateTimeFormatter.ofPattern("EEE,\nd MMM")),
                                color = if (!isYearPickerVisible) colors.textPrimary else colors.textSecondary,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { isYearPickerVisible = false }
                            )
                        }
                    }

                    // Right Column: Calendar Month Picker + Actions
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                colors.surface,
                                RoundedCornerShape(
                                    topEnd = ComponentDimens.DialogCornerRadius,
                                    bottomEnd = ComponentDimens.DialogCornerRadius
                                )
                            )
                            .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceXs),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        CalendarMonthPicker(
                            selectedDate = selectedDate,
                            onDateSelected = { date -> selectedEpochDay = date.toEpochDay() },
                            isLandscape = true,
                            pagerState = pagerState,
                            isYearPickerVisible = isYearPickerVisible,
                            onYearPickerVisibleChange = { isYearPickerVisible = it },
                            yearGridState = yearGridState
                        )

                        CalendarActionButtons(
                            onDismiss = onDismiss,
                            onConfirm = onConfirm
                        )
                    }
                }
            } else {
                // Portrait: Header on TOP, Calendar in middle, CANCEL / OK at bottom
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                colors.surfaceVariant,
                                RoundedCornerShape(
                                    topStart = ComponentDimens.DialogCornerRadius,
                                    topEnd = ComponentDimens.DialogCornerRadius
                                )
                            )
                            .padding(horizontal = Spacing.SpaceXl, vertical = Spacing.SpaceLg)
                    ) {
                        Column {
                            Text(
                                text = selectedDate.year.toString(),
                                color = if (isYearPickerVisible) colors.primary else colors.textSecondary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { isYearPickerVisible = true }
                            )
                            Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                            Text(
                                text = selectedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM")),
                                color = if (!isYearPickerVisible) colors.textPrimary else colors.textSecondary,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { isYearPickerVisible = false }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                colors.surface,
                                RoundedCornerShape(
                                    bottomStart = ComponentDimens.DialogCornerRadius,
                                    bottomEnd = ComponentDimens.DialogCornerRadius
                                )
                            )
                            .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd)
                    ) {
                        CalendarMonthPicker(
                            selectedDate = selectedDate,
                            onDateSelected = { date -> selectedEpochDay = date.toEpochDay() },
                            isLandscape = false,
                            pagerState = pagerState,
                            isYearPickerVisible = isYearPickerVisible,
                            onYearPickerVisibleChange = { isYearPickerVisible = it },
                            yearGridState = yearGridState
                        )

                        Spacer(modifier = Modifier.height(Spacing.SpaceMd))
                        CalendarActionButtons(
                            onDismiss = onDismiss,
                            onConfirm = onConfirm
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarActionButtons(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onDismiss,
            contentPadding = PaddingValues(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceX2s)
        ) {
            Text(
                text = "CANCEL",
                color = colors.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(Spacing.SpaceXs))
        TextButton(
            onClick = onConfirm,
            contentPadding = PaddingValues(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceX2s)
        ) {
            Text(
                text = "OK",
                color = colors.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
