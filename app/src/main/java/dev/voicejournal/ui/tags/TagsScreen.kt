package dev.voicejournal.ui.tags

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.components.CollectionEmptyState
import dev.voicejournal.ui.components.CollectionGridShimmer
import dev.voicejournal.ui.components.CollectionSortMenuButton
import dev.voicejournal.ui.components.DeleteTagOrFolderDialog
import dev.voicejournal.ui.components.MergeItemDialog
import dev.voicejournal.ui.components.RenameItemDialog
import dev.voicejournal.ui.components.getGridViewIcon
import dev.voicejournal.ui.components.getListViewIcon
import dev.voicejournal.ui.components.getTagIcon
import dev.voicejournal.ui.designsystem.components.SearchBar
import dev.voicejournal.ui.designsystem.components.buttons.AppFab
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import dev.voicejournal.ui.folders.components.FolderNoteCard
import dev.voicejournal.ui.insight.components.rememberIsReducedMotion
import dev.voicejournal.ui.navigation.Screen
import dev.voicejournal.ui.tags.components.TagCardGrid
import dev.voicejournal.ui.tags.components.TagCardList
import dev.voicejournal.ui.tags.components.TagCategoryIcon
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsScreen(
    navController: NavController,
    viewModel: TagsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val isWideLayout = AppTheme.windowInfo.isWideLayout
    val isReducedMotion = rememberIsReducedMotion()
    val coroutineScope = rememberCoroutineScope()

    var isSearchVisible by rememberSaveable { mutableStateOf(false) }

    val enabledCategories = remember(uiState.isTopicsEnabled, uiState.isPeopleEnabled) {
        buildList {
            if (uiState.isTopicsEnabled) add(TagType.TOPIC)
            if (uiState.isPeopleEnabled) add(TagType.PERSON)
        }
    }

    val selectedTag = uiState.selectedTag
    val activeCategory = when {
        uiState.selectedCategory == TagType.TOPIC && uiState.isTopicsEnabled -> TagType.TOPIC
        uiState.selectedCategory == TagType.PERSON && uiState.isPeopleEnabled -> TagType.PERSON
        uiState.isTopicsEnabled -> TagType.TOPIC
        uiState.isPeopleEnabled -> TagType.PERSON
        else -> null
    }

    val pagerState = rememberPagerState(
        initialPage = enabledCategories.indexOf(activeCategory).coerceAtLeast(0),
        pageCount = { enabledCategories.size.coerceAtLeast(1) }
    )

    // Sync swipe gesture -> ViewModel selected category without wiping active search
    LaunchedEffect(pagerState.settledPage, enabledCategories) {
        if (enabledCategories.size > 1 && selectedTag == null) {
            val pagedCategory = enabledCategories.getOrNull(pagerState.settledPage)
            if (pagedCategory != null && pagedCategory != uiState.selectedCategory) {
                viewModel.selectCategory(pagedCategory, clearSearch = false)
            }
        }
    }

    // Sync external category changes (e.g. from settings or state restoration) -> Pager
    LaunchedEffect(activeCategory, enabledCategories, selectedTag) {
        if (enabledCategories.size > 1 && selectedTag == null && activeCategory != null) {
            val targetIndex = enabledCategories.indexOf(activeCategory)
            if (targetIndex >= 0 && !pagerState.isScrollInProgress && pagerState.currentPage != targetIndex) {
                pagerState.scrollToPage(targetIndex)
            }
        }
    }

    BackHandler(enabled = selectedTag != null || isSearchVisible) {
        if (isSearchVisible) {
            isSearchVisible = false
            viewModel.setSearchQuery("")
        } else if (selectedTag != null) {
            viewModel.selectTag(null)
        }
    }

    val bottomContentClearance = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        if (activeCategory != null) 88.dp else 16.dp

    val activeTagsList = when (activeCategory) {
        TagType.TOPIC -> uiState.topicTags
        TagType.PERSON -> uiState.personTags
        else -> emptyList()
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (activeCategory != null) {
                Box(modifier = Modifier.navigationBarsPadding()) {
                    AppFab(
                        onClick = {
                            if (selectedTag != null) {
                                navController.navigate(
                                    Screen.NoteDetail.createRoute(
                                        entryId = -1L,
                                        initialTag = selectedTag.name,
                                        initialTagType = selectedTag.type.name
                                    )
                                )
                            } else {
                                viewModel.setCreateTagDialogOpen(true)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = if (selectedTag == null) "New Tag" else "New Note"
                        )
                    }
                }
            }
        }
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Surface(
                color = colors.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ComponentDimens.TopBarHeight)
                        .padding(horizontal = Spacing.SpaceMd)
                ) {
                    if (isSearchVisible && activeCategory != null && selectedTag == null) {
                        val searchPlaceholder = if (enabledCategories.size > 1) {
                            if (activeCategory == TagType.PERSON) "Search people..." else "Search topics..."
                        } else {
                            "Search tags..."
                        }
                        SearchBar(
                            query = uiState.searchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            placeholder = searchPlaceholder,
                            requestFocusOnLaunch = true,
                            onClose = {
                                isSearchVisible = false
                                viewModel.setSearchQuery("")
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = {
                                    if (selectedTag != null) {
                                        viewModel.selectTag(null)
                                    } else {
                                        navController.popBackStack()
                                    }
                                },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.textPrimary
                                )
                            }

                            Spacer(modifier = Modifier.width(Spacing.SpaceX2s))

                            val headerTitle = when {
                                selectedTag != null -> selectedTag.name.trim().trimStart('#', '@').trim()
                                uiState.isTopicsEnabled && uiState.isPeopleEnabled -> "Tags"
                                activeCategory == TagType.TOPIC -> "Topics"
                                activeCategory == TagType.PERSON -> "People"
                                else -> "Tags"
                            }

                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (activeCategory != null && selectedTag == null) {
                                if (uiState.topicTags.isNotEmpty() || uiState.personTags.isNotEmpty()) {
                                    CollectionSortMenuButton(
                                        currentSortOption = uiState.sortOption,
                                        onSelectSortOption = viewModel::setSortOption
                                    )
                                }

                                IconButton(
                                    onClick = { isSearchVisible = true },
                                    modifier = Modifier.physicalMinTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search Tags",
                                        tint = colors.textSecondary
                                    )
                                }

                                IconButton(
                                    onClick = { viewModel.toggleViewMode() },
                                    modifier = Modifier.physicalMinTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isGridView) getListViewIcon(colors.textSecondary) else getGridViewIcon(colors.textSecondary),
                                        contentDescription = "Toggle view mode",
                                        tint = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedTag == null && enabledCategories.size > 1) {
                val pagerOffset = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (enabledCategories.size - 1).toFloat())

                TagCategorySwitcher(
                    categories = enabledCategories,
                    selectedIndex = pagerState.currentPage,
                    pagerOffset = pagerOffset,
                    topicsCount = uiState.topicTags.size,
                    peopleCount = uiState.personTags.size,
                    onSelectCategory = { index, category ->
                        viewModel.selectCategory(category, clearSearch = false)
                        coroutineScope.launch {
                            if (isReducedMotion) {
                                pagerState.scrollToPage(index)
                            } else {
                                pagerState.animateScrollToPage(index)
                            }
                        }
                    },
                    modifier = Modifier.padding(
                        start = Spacing.SpaceLg,
                        end = Spacing.SpaceLg,
                        top = Spacing.SpaceXs,
                        bottom = Spacing.SpaceX2s
                    )
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    // Notes in Selected Tag
                    selectedTag != null -> {
                        val notes = uiState.notesInSelectedTag
                        val cleanSelectedName = selectedTag.name.trim().trimStart('#', '@').trim()

                        if (notes.isEmpty()) {
                            CollectionEmptyState(
                                title = "No notes tagged with '$cleanSelectedName'",
                                subtitle = "Tap '+' to create a new note pre-tagged with '$cleanSelectedName'.",
                                icon = { TagCategoryIcon(tagType = selectedTag.type, size = 32.dp) },
                                modifier = Modifier.padding(bottom = bottomContentClearance)
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = Spacing.SpaceLg,
                                    end = Spacing.SpaceLg,
                                    top = Spacing.SpaceLg,
                                    bottom = bottomContentClearance
                                ),
                                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                item {
                                    Surface(
                                        color = colors.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(Radius.RadiusMd),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd)
                                        ) {
                                            TagCategoryIcon(tagType = selectedTag.type, size = 20.dp)
                                            Spacer(modifier = Modifier.width(Spacing.SpaceMd))
                                            Text(
                                                text = "${notes.size} ${if (notes.size == 1) "note" else "notes"} in $cleanSelectedName",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                items(notes, key = { it.id }) { entry ->
                                    FolderNoteCard(
                                        entry = entry,
                                        onClick = {
                                            navController.navigate(Screen.NoteDetail.createRoute(entry.id))
                                        },
                                        timeFormat = uiState.timeFormat
                                    )
                                }
                            }
                        }
                    }

                    // Disabled state when both categories are off in settings
                    activeCategory == null -> {
                        CollectionEmptyState(
                            title = "Tag categories are turned off",
                            subtitle = "Enable Topics or People in Settings → Tag Organiser → Choose Tags.",
                            icon = {
                                Icon(
                                    imageVector = getTagIcon(colors.primary),
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            },
                            modifier = Modifier.padding(bottom = bottomContentClearance)
                        )
                    }

                    // Loading skeleton
                    uiState.isLoading && activeTagsList.isEmpty() -> {
                        CollectionGridShimmer(
                            columns = if (isWideLayout) 3 else 2,
                            bottomClearance = bottomContentClearance
                        )
                    }

                    // Swipeable pager when both Topics and People are enabled
                    enabledCategories.size > 1 -> {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            val pageCategory = enabledCategories[pageIndex]
                            val pageTags = if (pageCategory == TagType.TOPIC) uiState.topicTags else uiState.personTags
                            TagCategoryPageContent(
                                category = pageCategory,
                                tagsList = pageTags,
                                searchQuery = uiState.searchQuery,
                                isGridView = uiState.isGridView,
                                isWideLayout = isWideLayout,
                                bottomContentClearance = bottomContentClearance,
                                onSelectTag = viewModel::selectTag,
                                onCreateTag = {
                                    viewModel.selectCategory(pageCategory, clearSearch = false)
                                    viewModel.setCreateTagDialogOpen(true)
                                },
                                onRenameTag = viewModel::setTagToRename,
                                onMergeTag = viewModel::setTagToMerge,
                                onDeleteTag = viewModel::setTagToDelete
                            )
                        }
                    }

                    // Single enabled category view
                    else -> {
                        TagCategoryPageContent(
                            category = activeCategory,
                            tagsList = activeTagsList,
                            searchQuery = uiState.searchQuery,
                            isGridView = uiState.isGridView,
                            isWideLayout = isWideLayout,
                            bottomContentClearance = bottomContentClearance,
                            onSelectTag = viewModel::selectTag,
                            onCreateTag = { viewModel.setCreateTagDialogOpen(true) },
                            onRenameTag = viewModel::setTagToRename,
                            onMergeTag = viewModel::setTagToMerge,
                            onDeleteTag = viewModel::setTagToDelete
                        )
                    }
                }
            }
        }
    }

    // Create Tag Dialog
    if (uiState.isCreateTagDialogOpen && activeCategory != null) {
        var tagNameInput by rememberSaveable { mutableStateOf("") }
        val categoryLabel = if (activeCategory == TagType.TOPIC) "Topic" else "Person"

        AppAlertDialog(
            onDismissRequest = { viewModel.setCreateTagDialogOpen(false) },
            title = {
                Text(
                    text = "New $categoryLabel Tag",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = tagNameInput,
                    onValueChange = { tagNameInput = it },
                    placeholder = { Text("Enter $categoryLabel name...", color = colors.textSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(Radius.RadiusMd),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = { viewModel.createTag(tagNameInput, activeCategory) },
                    enabled = tagNameInput.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setCreateTagDialogOpen(false) }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Rename Tag Dialog
    val tagToRename = uiState.tagToRename
    if (tagToRename != null) {
        RenameItemDialog(
            itemTitle = "Rename Tag",
            currentName = tagToRename.name,
            onDismiss = { viewModel.setTagToRename(null) },
            onConfirm = { newName -> viewModel.renameTag(tagToRename, newName) }
        )
    }

    // Merge Tag Dialog
    val tagToMerge = uiState.tagToMerge
    if (tagToMerge != null) {
        val allCategoryTags = if (tagToMerge.type == TagType.TOPIC) uiState.topicTags else uiState.personTags
        val targetCandidates = allCategoryTags.map { it.tag }.filter { it.id != tagToMerge.id }
        MergeItemDialog(
            title = "Merge Tag",
            sourceTag = tagToMerge,
            targetCandidates = targetCandidates,
            onDismiss = { viewModel.setTagToMerge(null) },
            onConfirm = { targetTag -> viewModel.mergeTags(tagToMerge, targetTag) }
        )
    }

    // Delete Tag Dialog
    val tagToDelete = uiState.tagToDelete
    if (tagToDelete != null) {
        val itemLabel = if (tagToDelete.tag.type == TagType.PERSON) "Person" else "Topic"
        DeleteTagOrFolderDialog(
            itemLabel = itemLabel,
            itemName = tagToDelete.tag.name,
            noteCount = tagToDelete.noteCount,
            onDeleteTagOnly = { viewModel.deleteTagOnly(tagToDelete.tag) },
            onDeleteTagAndNotes = { viewModel.deleteTagAndNotes(tagToDelete.tag) },
            onDismiss = { viewModel.setTagToDelete(null) }
        )
    }
}

@Composable
private fun TagCategoryPageContent(
    category: TagType,
    tagsList: List<TagItem>,
    searchQuery: String,
    isGridView: Boolean,
    isWideLayout: Boolean,
    bottomContentClearance: Dp,
    onSelectTag: (dev.voicejournal.domain.model.Tag) -> Unit,
    onCreateTag: () -> Unit,
    onRenameTag: (dev.voicejournal.domain.model.Tag) -> Unit,
    onMergeTag: (dev.voicejournal.domain.model.Tag) -> Unit,
    onDeleteTag: (TagItem) -> Unit
) {
    val filteredTags = remember(tagsList, searchQuery) {
        if (searchQuery.isBlank()) {
            tagsList
        } else {
            tagsList.filter {
                it.tag.name.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    if (filteredTags.isEmpty()) {
        val categoryPlural = if (category == TagType.TOPIC) "topics" else "people"
        val categorySingular = if (category == TagType.TOPIC) "Topic" else "Person"
        CollectionEmptyState(
            title = if (searchQuery.isBlank()) "No $categoryPlural created yet" else "No matching $categoryPlural",
            subtitle = if (searchQuery.isBlank()) {
                "Tap '+' to create a new $categorySingular tag."
            } else {
                "Try a different search keyword."
            },
            icon = { TagCategoryIcon(tagType = category, size = 32.dp) },
            ctaLabel = if (searchQuery.isBlank()) "Create New $categorySingular" else null,
            onCtaClick = if (searchQuery.isBlank()) onCreateTag else null,
            modifier = Modifier.padding(bottom = bottomContentClearance)
        )
    } else if (isGridView) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isWideLayout) 3 else 2),
            contentPadding = PaddingValues(
                start = Spacing.SpaceLg,
                end = Spacing.SpaceLg,
                top = Spacing.SpaceMd,
                bottom = bottomContentClearance
            ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filteredTags, key = { it.tag.id }) { item ->
                TagCardGrid(
                    tagItem = item,
                    onClick = { onSelectTag(item.tag) },
                    onRename = { onRenameTag(item.tag) },
                    onMerge = { onMergeTag(item.tag) },
                    onDelete = { onDeleteTag(item) }
                )
            }
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(
                start = Spacing.SpaceLg,
                end = Spacing.SpaceLg,
                top = Spacing.SpaceMd,
                bottom = bottomContentClearance
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filteredTags, key = { it.tag.id }) { item ->
                TagCardList(
                    tagItem = item,
                    onClick = { onSelectTag(item.tag) },
                    onRename = { onRenameTag(item.tag) },
                    onMerge = { onMergeTag(item.tag) },
                    onDelete = { onDeleteTag(item) }
                )
            }
        }
    }
}

@Composable
private fun TagCategorySwitcher(
    categories: List<TagType>,
    selectedIndex: Int,
    pagerOffset: Float,
    topicsCount: Int,
    peopleCount: Int,
    onSelectCategory: (Int, TagType) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val isReducedMotion = rememberIsReducedMotion()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(Radius.RadiusPill))
            .background(colors.surfaceVariant)
            .border(Border.WidthThin, colors.divider, RoundedCornerShape(Radius.RadiusPill))
            .padding(Spacing.SpaceX2s)
    ) {
        val segmentWidth = maxWidth / categories.size

        Box(
            modifier = Modifier
                .offset(x = segmentWidth * pagerOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(Radius.RadiusPill))
                .background(colors.primary)
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            categories.forEachIndexed { index, category ->
                val isSelected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) colors.onPrimary else colors.textSecondary,
                    animationSpec = tween(durationMillis = if (isReducedMotion) 0 else MotionSpecs.DurationFast),
                    label = "TagCategoryTextColor"
                )
                val label = when (category) {
                    TagType.TOPIC -> "Topics ($topicsCount)"
                    TagType.PERSON -> "People ($peopleCount)"
                    else -> ""
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(Radius.RadiusPill))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectCategory(index, category) }
                        .padding(horizontal = Spacing.SpaceXs),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
