package dev.voicejournal.ui.notedetail.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.components.getFolderIcon
import dev.voicejournal.ui.components.getTagIcon
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppModalBottomSheet
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class CategorizedTagMatches(
    val attached: List<Tag>,
    val available: List<Tag>,
    val exactMatchAvailable: Tag?
)

internal object JournalTagRules {
    const val MAX_TAG_LENGTH = 48

    fun normalize(raw: String): String = Tag.sanitizeName(raw)

    fun isSameTag(a: Tag, name: String, type: TagType): Boolean =
        a.type == type && normalize(a.name).equals(normalize(name), ignoreCase = true)

    fun isDuplicate(existing: List<Tag>, rawName: String, activeCategory: TagType): Boolean {
        val clean = normalize(rawName)
        if (clean.isEmpty()) return false
        return existing.any { isSameTag(it, clean, activeCategory) }
    }

    fun removeTag(existing: List<Tag>, target: Tag): List<Tag> =
        existing.filterNot { isSameTag(it, target.name, target.type) }

    fun countForCategory(tags: List<Tag>, type: TagType): Int =
        tags.filter { it.type == type && normalize(it.name).isNotEmpty() }
            .distinctBy { normalize(it.name).lowercase() }
            .size

    fun visibleAssignedCount(
        tags: List<Tag>,
        isTopicsEnabled: Boolean,
        isPeopleEnabled: Boolean,
        isFolderEnabled: Boolean
    ): Int {
        var total = 0
        if (isTopicsEnabled) total += countForCategory(tags, TagType.TOPIC)
        if (isPeopleEnabled) total += countForCategory(tags, TagType.PERSON)
        if (isFolderEnabled) total += countForCategory(tags, TagType.FOLDER)
        return total
    }

    fun filterCategoryTags(
        allAvailableTags: List<Tag>,
        assignedTags: List<Tag>,
        queryRaw: String,
        activeCategory: TagType,
        isTopicsEnabled: Boolean,
        isPeopleEnabled: Boolean,
        isFolderEnabled: Boolean
    ): CategorizedTagMatches {
        val isCategoryEnabled = when (activeCategory) {
            TagType.TOPIC -> isTopicsEnabled
            TagType.PERSON -> isPeopleEnabled
            TagType.FOLDER -> isFolderEnabled
            TagType.MOOD -> false
        }
        if (!isCategoryEnabled) {
            return CategorizedTagMatches(
                attached = emptyList(),
                available = emptyList(),
                exactMatchAvailable = null
            )
        }

        val query = normalize(queryRaw)
        val matchesQuery: (Tag) -> Boolean = { tag ->
            val clean = normalize(tag.name)
            clean.isNotEmpty() && (query.isEmpty() || clean.contains(query, ignoreCase = true))
        }
        val rankComparator = compareByDescending<Tag> {
            query.isNotEmpty() && normalize(it.name).startsWith(query, ignoreCase = true)
        }.thenBy { normalize(it.name).lowercase() }

        val attached = assignedTags
            .asSequence()
            .filter { it.type == activeCategory }
            .filter(matchesQuery)
            .distinctBy { normalize(it.name).lowercase() }
            .sortedWith(rankComparator)
            .toList()

        val available = allAvailableTags
            .asSequence()
            .filter { it.type == activeCategory }
            .filter { tag ->
                val clean = normalize(tag.name)
                clean.isNotEmpty() &&
                    matchesQuery(tag) &&
                    assignedTags.none { isSameTag(it, clean, activeCategory) }
            }
            .distinctBy { normalize(it.name).lowercase() }
            .sortedWith(rankComparator)
            .toList()

        val exactMatchAvailable = if (query.isEmpty()) {
            null
        } else {
            available.firstOrNull { normalize(it.name).equals(query, ignoreCase = true) }
        }

        return CategorizedTagMatches(
            attached = attached,
            available = available,
            exactMatchAvailable = exactMatchAvailable
        )
    }
}

private data class TagCategoryTab(
    val type: TagType,
    val label: String,
    val pluralLower: String,
    val singularLower: String,
    val placeholder: String
)

private val AllCategoryTabs = listOf(
    TagCategoryTab(
        type = TagType.TOPIC,
        label = "Topics",
        pluralLower = "topics",
        singularLower = "topic",
        placeholder = "Search or add topic..."
    ),
    TagCategoryTab(
        type = TagType.PERSON,
        label = "People",
        pluralLower = "people",
        singularLower = "person",
        placeholder = "Search or add person..."
    ),
    TagCategoryTab(
        type = TagType.FOLDER,
        label = "Folders",
        pluralLower = "folders",
        singularLower = "folder",
        placeholder = "Search or add folder..."
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun JournalTagsDialog(
    tags: List<Tag>,
    allAvailableTags: List<Tag> = emptyList(),
    isFolderEnabled: Boolean = true,
    isTopicsEnabled: Boolean = true,
    isPeopleEnabled: Boolean = true,
    showEmptyNoteHint: Boolean = false,
    onTagsChanged: (List<Tag>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    val isCompactLandscape = windowInfo.isCompactLandscape
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val stableListHeight = if (isCompactLandscape) {
        (windowInfo.normalizedHeightDp * 0.30f).dp.coerceIn(96.dp, 150.dp)
    } else {
        (windowInfo.normalizedHeightDp * 0.34f).dp.coerceIn(160.dp, 280.dp)
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var snackbarJob by remember { mutableStateOf<Job?>(null) }

    val latestTags by rememberUpdatedState(tags)
    val latestOnTagsChanged by rememberUpdatedState(onTagsChanged)

    val enabledTabs = remember(isTopicsEnabled, isPeopleEnabled, isFolderEnabled) {
        AllCategoryTabs.filter { tab ->
            when (tab.type) {
                TagType.TOPIC -> isTopicsEnabled
                TagType.PERSON -> isPeopleEnabled
                TagType.FOLDER -> isFolderEnabled
                TagType.MOOD -> false
            }
        }
    }

    var activeCategoryName by rememberSaveable {
        mutableStateOf(enabledTabs.firstOrNull()?.type?.name ?: TagType.TOPIC.name)
    }
    val activeTab = remember(activeCategoryName, enabledTabs) {
        enabledTabs.firstOrNull { it.type.name == activeCategoryName } ?: enabledTabs.firstOrNull()
    }
    LaunchedEffect(activeTab?.type?.name) {
        activeTab?.type?.name?.let { activeCategoryName = it }
    }

    var tagInput by rememberSaveable { mutableStateOf("") }

    val cleanInput = remember(tagInput) { JournalTagRules.normalize(tagInput) }
    val isInputAllowed = activeTab != null
    val activeCategory = activeTab?.type ?: TagType.TOPIC

    val isDuplicateInput = remember(tags, cleanInput, activeCategory, isInputAllowed) {
        isInputAllowed && JournalTagRules.isDuplicate(tags, cleanInput, activeCategory)
    }

    val categoryMatches = remember(
        allAvailableTags,
        tags,
        tagInput,
        activeCategory,
        isTopicsEnabled,
        isPeopleEnabled,
        isFolderEnabled
    ) {
        JournalTagRules.filterCategoryTags(
            allAvailableTags = allAvailableTags,
            assignedTags = tags,
            queryRaw = tagInput,
            activeCategory = activeCategory,
            isTopicsEnabled = isTopicsEnabled,
            isPeopleEnabled = isPeopleEnabled,
            isFolderEnabled = isFolderEnabled
        )
    }

    val totalAttached = remember(tags, isTopicsEnabled, isPeopleEnabled, isFolderEnabled) {
        JournalTagRules.visibleAssignedCount(
            tags = tags,
            isTopicsEnabled = isTopicsEnabled,
            isPeopleEnabled = isPeopleEnabled,
            isFolderEnabled = isFolderEnabled
        )
    }

    val canAdd = isInputAllowed && cleanInput.isNotEmpty() && !isDuplicateInput

    val addOrCreateCurrentInput: () -> Unit = {
        if (isInputAllowed && cleanInput.isNotEmpty() && !isDuplicateInput) {
            val tagToAdd = categoryMatches.exactMatchAvailable
                ?: Tag(name = cleanInput, type = activeCategory)
            latestOnTagsChanged(latestTags + tagToAdd)
            tagInput = ""
            focusRequester.requestFocus()
        }
    }

    val removeTagWithUndo: (Tag) -> Unit = { tag ->
        val cleanName = JournalTagRules.normalize(tag.name)
        latestOnTagsChanged(JournalTagRules.removeTag(latestTags, tag))
        snackbarJob?.cancel()
        snackbarJob = scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Removed \"$cleanName\"",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                val current = latestTags
                if (!JournalTagRules.isDuplicate(current, tag.name, tag.type)) {
                    latestOnTagsChanged(current + tag)
                }
            }
        }
    }

    val handleDismiss = {
        keyboardController?.hide()
        onDismiss()
    }

    AppModalBottomSheet(
        onDismissRequest = handleDismiss,
        containerColor = colors.secondaryBackground,
        contentWindowInsets = { WindowInsets.statusBars.only(WindowInsetsSides.Top) },
        dragHandle = {
            if (isCompactLandscape) {
                Box(
                    modifier = Modifier
                        .padding(top = Spacing.SpaceXs, bottom = Spacing.SpaceX2s)
                        .size(width = 32.dp, height = 4.dp)
                        .background(colors.divider, RoundedCornerShape(Radius.RadiusPill))
                )
            } else {
                BottomSheetDefaults.DragHandle(color = colors.divider)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.ime)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = Spacing.SpaceLg)
                .padding(bottom = if (isCompactLandscape) Spacing.SpaceXs else Spacing.SpaceMd)
        ) {
            if (enabledTabs.isEmpty() || activeTab == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (isCompactLandscape) Spacing.SpaceXs else Spacing.SpaceMd),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Manage Tags",
                        style = if (isCompactLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = handleDismiss,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.Space2Xl),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No tag categories are currently enabled.\nEnable them in Settings → Tag Organiser → Choose Tags.",
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                return@Column
            }

            val tabsRowContent: @Composable (Modifier) -> Unit = { tabsModifier ->
                val trackShape = RoundedCornerShape(Radius.RadiusPill)
                Surface(
                    color = colors.surfaceVariant,
                    shape = trackShape,
                    border = BorderStroke(Border.WidthThin, colors.divider),
                    modifier = tabsModifier
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(if (isCompactLandscape) 2.dp else Spacing.SpaceX2s)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                    ) {
                        enabledTabs.forEach { tab ->
                            val isSelected = tab.type == activeTab.type
                            val count = remember(tags, tab.type) {
                                JournalTagRules.countForCategory(tags, tab.type)
                            }
                            val bgColor by animateColorAsState(
                                targetValue = if (isSelected) colors.primary else colors.surfaceVariant,
                                label = "tag_tab_bg"
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (isSelected) colors.onPrimary else colors.textPrimary,
                                label = "tag_tab_fg"
                            )
                            val tabLabel = if (count > 0) "${tab.label} ($count)" else tab.label

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = if (isCompactLandscape) 36.dp else ComponentDimens.ButtonMinHeight)
                                    .clip(trackShape)
                                    .background(bgColor, trackShape)
                                    .semantics {
                                        role = Role.Tab
                                        selected = isSelected
                                        contentDescription = if (count > 0) {
                                            "${tab.label}, $count attached"
                                        } else {
                                            tab.label
                                        }
                                    }
                                    .clickable { activeCategoryName = tab.type.name }
                                    .padding(horizontal = Spacing.SpaceXs),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                                ) {
                                    val icon = when (tab.type) {
                                        TagType.TOPIC -> getTagIcon(fgColor)
                                        TagType.PERSON -> Icons.Default.Person
                                        TagType.FOLDER -> getFolderIcon(fgColor)
                                        TagType.MOOD -> getTagIcon(fgColor)
                                    }
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = fgColor,
                                        modifier = Modifier.size(IconSize.IconXs)
                                    )
                                    Text(
                                        text = tabLabel,
                                        color = fgColor,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isCompactLandscape) {
                // Single compact header row combining title, tabs, and Done button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.SpaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                ) {
                    Text(
                        text = if (totalAttached > 0) "Tags ($totalAttached)" else "Tags",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    tabsRowContent(Modifier.weight(1f))
                    TextButton(
                        onClick = handleDismiss,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                }
            } else {
                // Portrait Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.SpaceMd),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manage Tags",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (totalAttached == 0) {
                                "Tap a chip to attach, or type to create"
                            } else {
                                "$totalAttached attached to this note"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = handleDismiss,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                }

                // Segmented Category Tabs
                tabsRowContent(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.SpaceMd)
                )
            }

            // Search / Create Input Bar (anchored near top so IME never hides it)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
            ) {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { incoming ->
                        tagInput = incoming.take(JournalTagRules.MAX_TAG_LENGTH)
                    },
                    placeholder = {
                        Text(
                            text = activeTab.placeholder,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(IconSize.IconSm)
                        )
                    },
                    trailingIcon = {
                        if (tagInput.isNotEmpty()) {
                            IconButton(
                                onClick = { tagInput = "" },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear tag input",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(IconSize.IconSm)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    isError = isDuplicateInput,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                    shape = RoundedCornerShape(Radius.RadiusMd),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.divider,
                        errorBorderColor = colors.error,
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        errorContainerColor = colors.surface,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.primary
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { addOrCreateCurrentInput() }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                )

                AppPrimaryButton(
                    onClick = addOrCreateCurrentInput,
                    enabled = canAdd,
                    contentPadding = PaddingValues(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceXs),
                    modifier = Modifier.defaultMinSize(minHeight = 52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconSm)
                    )
                    Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Inline Duplicate Notice
            AnimatedVisibility(visible = isDuplicateInput) {
                Text(
                    text = "\"$cleanInput\" is already added in ${activeTab.label}.",
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Spacing.SpaceX2s, start = Spacing.SpaceX2s)
                )
            }

            // Unsaved empty note hint (preserved from commit 5d556f3)
            AnimatedVisibility(visible = showEmptyNoteHint && tags.isNotEmpty()) {
                Text(
                    text = "Add a title, text, voice recording, or photo so this note saves and appears in Insights.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Spacing.SpaceXs, start = Spacing.SpaceX2s)
                )
            }

            Spacer(modifier = Modifier.height(if (isCompactLandscape) Spacing.SpaceXs else Spacing.SpaceMd))

            // Scrollable Toggleable Chip Area (fixed height when keyboard is closed)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isImeVisible) {
                            Modifier
                                .weight(1f, fill = false)
                                .heightIn(min = if (isCompactLandscape) 64.dp else 96.dp, max = stableListHeight)
                        } else {
                            Modifier.height(stableListHeight)
                        }
                    )
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) Spacing.SpaceXs else Spacing.SpaceMd)
            ) {
                // Attached tags section
                if (categoryMatches.attached.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
                        Text(
                            text = if (cleanInput.isEmpty()) "Attached" else "Matching attached",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            categoryMatches.attached.forEach { tag ->
                                val cleanName = JournalTagRules.normalize(tag.name)
                                SelectableTagPill(
                                    label = cleanName,
                                    isSelected = true,
                                    categoryLabel = activeTab.label,
                                    onClick = { removeTagWithUndo(tag) }
                                )
                            }
                        }
                    }
                }

                if (categoryMatches.attached.isNotEmpty() && categoryMatches.available.isNotEmpty()) {
                    HorizontalDivider(color = colors.divider)
                }

                // Available tags section
                if (categoryMatches.available.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
                        Text(
                            text = if (cleanInput.isEmpty()) {
                                "All ${activeTab.pluralLower}"
                            } else {
                                "Matching ${activeTab.pluralLower}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            categoryMatches.available.forEach { tag ->
                                val cleanName = JournalTagRules.normalize(tag.name)
                                SelectableTagPill(
                                    label = cleanName,
                                    isSelected = false,
                                    categoryLabel = activeTab.label,
                                    onClick = {
                                        if (!JournalTagRules.isDuplicate(latestTags, tag.name, tag.type)) {
                                            latestOnTagsChanged(latestTags + tag)
                                        }
                                        if (cleanInput.isNotEmpty()) {
                                            tagInput = ""
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Empty state when no attached & no available chips match
                if (categoryMatches.attached.isEmpty() && categoryMatches.available.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.SpaceXl),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (cleanInput.isEmpty()) {
                                "No ${activeTab.pluralLower} yet. Type above to create your first ${activeTab.singularLower}."
                            } else if (isDuplicateInput) {
                                "This ${activeTab.singularLower} is already attached."
                            } else {
                                "No matching ${activeTab.pluralLower}."
                            },
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Undo SnackbarHost pinned inside the sheet above keyboard/nav bar
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(top = Spacing.SpaceXs)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.surface,
                    contentColor = colors.textPrimary,
                    actionColor = colors.primary,
                    shape = RoundedCornerShape(Radius.RadiusMd),
                    modifier = Modifier.border(
                        width = Border.WidthThin,
                        color = colors.divider,
                        shape = RoundedCornerShape(Radius.RadiusMd)
                    )
                )
            }
        }
    }
}

@Composable
private fun SelectableTagPill(
    label: String,
    isSelected: Boolean,
    categoryLabel: String,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.RadiusPill)
    val bgColor = if (isSelected) colors.primary else colors.surface
    val fgColor = if (isSelected) colors.onPrimary else colors.textPrimary
    val borderColor = if (isSelected) colors.primary else colors.divider

    Box(
        modifier = Modifier
            .physicalMinTouchTarget()
            .semantics {
                role = Role.Checkbox
                selected = isSelected
                contentDescription = if (isSelected) {
                    "Remove $label from $categoryLabel"
                } else {
                    "Add $label to $categoryLabel"
                }
            }
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = ComponentDimens.ChipMinHeight)
                .background(bgColor, shape)
                .border(Border.WidthThin, borderColor, shape)
                .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceX2s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(IconSize.IconXs)
                )
            }
            Text(
                text = label,
                color = fgColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
