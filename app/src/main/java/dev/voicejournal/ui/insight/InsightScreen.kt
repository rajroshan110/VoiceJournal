package dev.voicejournal.ui.insight

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.voicejournal.domain.usecase.TimePeriod
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.insight.components.InsightEditorialHero
import dev.voicejournal.ui.insight.components.InsightsEmptyPeriodState
import dev.voicejournal.ui.insight.components.InsightsShimmerSkeleton
import dev.voicejournal.ui.insight.components.MoodTrendsCard
import dev.voicejournal.ui.insight.components.PeakReflectionCard
import dev.voicejournal.ui.insight.components.PeopleMentionedCard
import dev.voicejournal.ui.insight.components.PeriodSelector
import dev.voicejournal.ui.insight.components.RecordingActivityCard
import dev.voicejournal.ui.insight.components.TopTagsCard
import dev.voicejournal.ui.navigation.BottomNavScrollState
import dev.voicejournal.ui.navigation.Screen

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InsightScreen(
    navController: NavController,
    bottomContentClearance: Dp,
    bottomNavScrollState: BottomNavScrollState,
    onScrollableChanged: (Boolean) -> Unit = {},
    onFilterJournalByTag: (String) -> Unit = { tag ->
        navController.navigate(Screen.MainTabs.createRoute(tab = 0, tag = tag))
    },
    onFilterJournalByPerson: (String) -> Unit = { person ->
        navController.navigate(Screen.MainTabs.createRoute(tab = 0, person = person))
    },
    onNavigateToJournal: () -> Unit = {
        navController.navigate(Screen.MainTabs.createRoute(tab = 0))
    },
    viewModel: InsightViewModel = hiltViewModel()
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isWideLayout = windowInfo.isWideLayout
    val isCompactLandscape = windowInfo.isCompactLandscape
    val listState = rememberLazyListState()

    val isSuccess = uiState.contentState is InsightsContentState.Success
    val canInsightScroll by remember(isSuccess) {
        derivedStateOf {
            isSuccess && (listState.canScrollForward || listState.canScrollBackward)
        }
    }
    LaunchedEffect(canInsightScroll) {
        onScrollableChanged(canInsightScroll)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .nestedScroll(bottomNavScrollState.nestedScrollConnection)
    ) {
        when (val contentState = uiState.contentState) {
            is InsightsContentState.Loading -> {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = Spacing.SpaceLg,
                        end = Spacing.SpaceLg,
                        top = Spacing.SpaceMd,
                        bottom = bottomContentClearance
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    item {
                        InsightsShimmerSkeleton()
                    }
                }
            }

            is InsightsContentState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(Spacing.SpaceXl)
                        .padding(bottom = bottomContentClearance),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.RadiusLg))
                            .background(colors.surface)
                            .border(1.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(Radius.RadiusLg))
                            .padding(Spacing.SpaceLg),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Couldn't load insights",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                        Text(
                            text = contentState.message,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(Spacing.SpaceLg))
                        AppPrimaryButton(onClick = { viewModel.retry() }) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            is InsightsContentState.Success -> {
                val summary = contentState.summary

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomContentClearance + Spacing.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXl)
                ) {
                    // Sticky Period Selector + Date Range Subtitle
                    stickyHeader {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.background)
                                .statusBarsPadding()
                                .padding(
                                    start = Spacing.SpaceLg,
                                    top = if (isCompactLandscape) Spacing.SpaceX3s else Spacing.SpaceXs,
                                    end = Spacing.SpaceLg,
                                    bottom = if (isCompactLandscape) Spacing.SpaceX3s else Spacing.SpaceXs
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            PeriodSelector(
                                selectedPeriod = uiState.period,
                                onPeriodSelect = { viewModel.setPeriod(it) },
                                dateRangeLabel = summary.dateRangeLabel,
                                modifier = Modifier.widthIn(max = if (isCompactLandscape) 280.dp else 420.dp)
                            )
                        }
                    }

                    if (summary.totalEntries == 0) {
                        item {
                            InsightsEmptyPeriodState(
                                period = uiState.period,
                                onSwitchToMonth = { viewModel.setPeriod(TimePeriod.MONTH) },
                                onNavigateToJournal = onNavigateToJournal
                            )
                        }
                    } else if (isWideLayout) {
                        // Wide / Tablet Editorial Layout
                        item {
                            Box(modifier = Modifier.padding(horizontal = Spacing.SpaceLg)) {
                                InsightEditorialHero(summary = summary)
                            }
                        }

                        item {
                            if (uiState.isMoodEnabled) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.SpaceLg)
                                        .height(IntrinsicSize.Max),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)
                                ) {
                                    RecordingActivityCard(
                                        dailyCounts = summary.dailyCounts,
                                        totalEntries = summary.totalEntries,
                                        averagePerDay = summary.averagePerDay,
                                        activeStreak = summary.activeStreak,
                                        period = uiState.period,
                                        peakDay = summary.peakDay,
                                        peakCount = summary.peakCount,
                                        useCardSurface = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )

                                    MoodTrendsCard(
                                        dominantMood = summary.dominantMood,
                                        moodDistribution = summary.moodDistribution,
                                        dailyMoodPoints = summary.dailyMoodPoints,
                                        useCardSurface = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                            } else {
                                Box(modifier = Modifier.padding(horizontal = Spacing.SpaceLg)) {
                                    RecordingActivityCard(
                                        dailyCounts = summary.dailyCounts,
                                        totalEntries = summary.totalEntries,
                                        averagePerDay = summary.averagePerDay,
                                        activeStreak = summary.activeStreak,
                                        period = uiState.period,
                                        peakDay = summary.peakDay,
                                        peakCount = summary.peakCount,
                                        useCardSurface = true
                                    )
                                }
                            }
                        }

                        item {
                            Box(modifier = Modifier.padding(horizontal = Spacing.SpaceLg)) {
                                PeakReflectionCard(
                                    timeOfDayDistribution = summary.timeOfDayDistribution,
                                    useCardSurface = true
                                )
                            }
                        }

                        if (uiState.isTopicsEnabled && uiState.isPeopleEnabled) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.SpaceLg)
                                        .height(IntrinsicSize.Max),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)
                                ) {
                                    TopTagsCard(
                                        topTags = summary.topTags,
                                        onTagClick = onFilterJournalByTag,
                                        useCardSurface = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )

                                    PeopleMentionedCard(
                                        topPeople = summary.topPeople,
                                        onPersonClick = onFilterJournalByPerson,
                                        useCardSurface = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        } else if (uiState.isTopicsEnabled) {
                            item {
                                Box(modifier = Modifier.padding(horizontal = Spacing.SpaceLg)) {
                                    TopTagsCard(
                                        topTags = summary.topTags,
                                        onTagClick = onFilterJournalByTag,
                                        useCardSurface = true
                                    )
                                }
                            }
                        } else if (uiState.isPeopleEnabled) {
                            item {
                                Box(modifier = Modifier.padding(horizontal = Spacing.SpaceLg)) {
                                    PeopleMentionedCard(
                                        topPeople = summary.topPeople,
                                        onPersonClick = onFilterJournalByPerson,
                                        useCardSurface = true
                                    )
                                }
                            }
                        }
                    } else {
                        // Compact Mobile Open Editorial Layout (hairline dividers, zero card soup)
                        val sections = buildList<@Composable () -> Unit> {
                            add { InsightEditorialHero(summary = summary) }
                            add {
                                RecordingActivityCard(
                                    dailyCounts = summary.dailyCounts,
                                    totalEntries = summary.totalEntries,
                                    averagePerDay = summary.averagePerDay,
                                    activeStreak = summary.activeStreak,
                                    period = uiState.period,
                                    peakDay = summary.peakDay,
                                    peakCount = summary.peakCount
                                )
                            }
                            if (uiState.isMoodEnabled) {
                                add {
                                    MoodTrendsCard(
                                        dominantMood = summary.dominantMood,
                                        moodDistribution = summary.moodDistribution,
                                        dailyMoodPoints = summary.dailyMoodPoints
                                    )
                                }
                            }
                            add {
                                PeakReflectionCard(
                                    timeOfDayDistribution = summary.timeOfDayDistribution
                                )
                            }
                            if (uiState.isTopicsEnabled) {
                                add {
                                    TopTagsCard(
                                        topTags = summary.topTags,
                                        onTagClick = onFilterJournalByTag
                                    )
                                }
                            }
                            if (uiState.isPeopleEnabled) {
                                add {
                                    PeopleMentionedCard(
                                        topPeople = summary.topPeople,
                                        onPersonClick = onFilterJournalByPerson
                                    )
                                }
                            }
                        }

                        items(sections.size) { index ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.SpaceLg)
                            ) {
                                sections[index]()
                                if (index < sections.lastIndex) {
                                    Spacer(modifier = Modifier.height(Spacing.SpaceXl))
                                    HorizontalDivider(color = colors.sectionDivider)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
