package dev.voicejournal.ui.journal.components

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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget

data class BatchTagSummary(
    val commonTopics: Set<String> = emptySet(),
    val commonPeople: Set<String> = emptySet(),
    val commonFolder: String? = null,
    val partialTopicCounts: Map<String, Int> = emptyMap(),
    val partialPersonCounts: Map<String, Int> = emptyMap(),
    val partialFolderCounts: Map<String, Int> = emptyMap()
)

internal data class BatchCategorizeDiff(
    val targetFolder: String?,
    val tagsToAssign: List<Tag>,
    val tagsToRemove: List<Tag>,
    val folderToRemove: String?
) {
    val hasChanges: Boolean
        get() = targetFolder != null ||
            tagsToAssign.isNotEmpty() ||
            tagsToRemove.isNotEmpty() ||
            folderToRemove != null
}

internal object BatchCategorizeRules {
    const val MAX_TAG_LENGTH = 48

    fun normalize(raw: String): String = Tag.sanitizeName(raw)

    fun summarizeEntries(entriesTags: List<List<Tag>>): BatchTagSummary {
        val total = entriesTags.size
        if (total == 0) return BatchTagSummary()

        fun summarizeType(type: TagType): Pair<Set<String>, Map<String, Int>> {
            val counts = linkedMapOf<String, Int>()
            val displayByKey = linkedMapOf<String, String>()
            entriesTags.forEach { tags ->
                val seenInEntry = mutableSetOf<String>()
                tags.asSequence()
                    .filter { it.type == type }
                    .forEach { tag ->
                        val clean = normalize(tag.name)
                        if (clean.isNotEmpty()) {
                            val key = clean.lowercase()
                            if (seenInEntry.add(key)) {
                                counts[key] = (counts[key] ?: 0) + 1
                                displayByKey.putIfAbsent(key, clean)
                            }
                        }
                    }
            }

            val common = linkedSetOf<String>()
            val partial = linkedMapOf<String, Int>()
            counts.forEach { (key, count) ->
                if (count == total) {
                    displayByKey[key]?.let(common::add)
                } else if (count in 1 until total) {
                    partial[key] = count
                }
            }
            return common to partial
        }

        val (commonTopics, partialTopics) = summarizeType(TagType.TOPIC)
        val (commonPeople, partialPeople) = summarizeType(TagType.PERSON)
        val (commonFolders, partialFolders) = summarizeType(TagType.FOLDER)

        return BatchTagSummary(
            commonTopics = commonTopics,
            commonPeople = commonPeople,
            commonFolder = commonFolders.firstOrNull(),
            partialTopicCounts = partialTopics,
            partialPersonCounts = partialPeople,
            partialFolderCounts = partialFolders
        )
    }

    fun filterAndSplit(
        availableNames: List<String>,
        selectedNames: List<String>,
        queryRaw: String
    ): Pair<List<String>, List<String>> {
        val query = normalize(queryRaw)
        val matchesQuery: (String) -> Boolean = { name ->
            query.isEmpty() || name.contains(query, ignoreCase = true)
        }
        val rankComparator = compareByDescending<String> {
            query.isNotEmpty() && it.startsWith(query, ignoreCase = true)
        }.thenBy { it.lowercase() }

        val cleanSelected = selectedNames
            .asSequence()
            .map(::normalize)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .filter(matchesQuery)
            .sortedWith(rankComparator)
            .toList()

        val selectedKeys = selectedNames
            .asSequence()
            .map { normalize(it).lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

        val cleanAvailable = availableNames
            .asSequence()
            .map(::normalize)
            .filter { it.isNotEmpty() && it.lowercase() !in selectedKeys }
            .distinctBy { it.lowercase() }
            .filter(matchesQuery)
            .sortedWith(rankComparator)
            .toList()

        return cleanSelected to cleanAvailable
    }

    /**
     * Computes a safe diff against the initial common state:
     * - Items initially common to ALL selected notes are removed only if unselected.
     * - Partial items (on some, not all notes) that are tapped ON then tapped OFF return
     *   to untouched — they are never added to tagsToRemove or folderToRemove.
     */
    fun computeDiff(
        isFolderEnabled: Boolean,
        isTopicsEnabled: Boolean,
        isPeopleEnabled: Boolean,
        initialCommonFolder: String?,
        selectedFolder: String?,
        initialCommonTopics: Set<String>,
        selectedTopics: List<String>,
        initialCommonPeople: Set<String>,
        selectedPeople: List<String>
    ): BatchCategorizeDiff {
        fun diffCategory(
            enabled: Boolean,
            type: TagType,
            initialCommon: Set<String>,
            currentSelected: List<String>
        ): Pair<List<Tag>, List<Tag>> {
            if (!enabled) return emptyList<Tag>() to emptyList()
            val initialKeys = initialCommon.map { normalize(it).lowercase() }.filter { it.isNotEmpty() }.toSet()
            val currentByKey = currentSelected
                .map(::normalize)
                .filter { it.isNotEmpty() }
                .associateBy { it.lowercase() }

            val toAssign = currentByKey
                .filterKeys { it !in initialKeys }
                .values
                .map { Tag(name = it, type = type) }

            val toRemove = initialCommon
                .map(::normalize)
                .filter { it.isNotEmpty() && it.lowercase() !in currentByKey.keys }
                .distinctBy { it.lowercase() }
                .map { Tag(name = it, type = type) }

            return toAssign to toRemove
        }

        val (topicsToAssign, topicsToRemove) = diffCategory(
            enabled = isTopicsEnabled,
            type = TagType.TOPIC,
            initialCommon = initialCommonTopics,
            currentSelected = selectedTopics
        )
        val (peopleToAssign, peopleToRemove) = diffCategory(
            enabled = isPeopleEnabled,
            type = TagType.PERSON,
            initialCommon = initialCommonPeople,
            currentSelected = selectedPeople
        )

        val cleanInitialFolder = initialCommonFolder?.let(::normalize)?.takeIf { it.isNotEmpty() }
        val cleanSelectedFolder = selectedFolder?.let(::normalize)?.takeIf { it.isNotEmpty() }

        val targetFolder: String?
        val folderToRemove: String?
        if (!isFolderEnabled) {
            targetFolder = null
            folderToRemove = null
        } else if (cleanInitialFolder.equals(cleanSelectedFolder, ignoreCase = true)) {
            targetFolder = null
            folderToRemove = null
        } else {
            targetFolder = cleanSelectedFolder
            folderToRemove = cleanInitialFolder
        }

        return BatchCategorizeDiff(
            targetFolder = targetFolder,
            tagsToAssign = topicsToAssign + peopleToAssign,
            tagsToRemove = topicsToRemove + peopleToRemove,
            folderToRemove = folderToRemove
        )
    }
}

private data class BatchCategoryTab(
    val type: TagType,
    val label: String,
    val pluralLower: String,
    val singularLower: String,
    val placeholder: String
)

private val BatchCategoryTabs = listOf(
    BatchCategoryTab(
        type = TagType.TOPIC,
        label = "Topics",
        pluralLower = "topics",
        singularLower = "topic",
        placeholder = "Search or add topic..."
    ),
    BatchCategoryTab(
        type = TagType.PERSON,
        label = "People",
        pluralLower = "people",
        singularLower = "person",
        placeholder = "Search or add person..."
    ),
    BatchCategoryTab(
        type = TagType.FOLDER,
        label = "Folders",
        pluralLower = "folders",
        singularLower = "folder",
        placeholder = "Search or add folder..."
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchCategorizeSheet(
    selectedCount: Int,
    isFolderEnabled: Boolean = true,
    isTopicsEnabled: Boolean = true,
    isPeopleEnabled: Boolean = true,
    availableFolders: List<String> = listOf("Personal", "Work", "Ideas", "Journal"),
    availableTags: List<Tag>,
    availablePeople: List<String>,
    batchSummary: BatchTagSummary = BatchTagSummary(),
    onApply: (targetFolder: String?, tagsToAssign: List<Tag>, tagsToRemove: List<Tag>, folderToRemove: String?) -> Unit,
    onDismissRequest: () -> Unit
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    val isCompactLandscape = windowInfo.isCompactLandscape
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val stableListHeight = if (isCompactLandscape) {
        (windowInfo.normalizedHeightDp * 0.30f).dp.coerceIn(96.dp, 150.dp)
    } else {
        (windowInfo.normalizedHeightDp * 0.34f).dp.coerceIn(180.dp, 300.dp)
    }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val enabledTabs = remember(isTopicsEnabled, isPeopleEnabled, isFolderEnabled) {
        BatchCategoryTabs.filter { tab ->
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

    // Track current selections seeded ONLY from items common to ALL selected notes
    val selectedTopics = remember(batchSummary.commonTopics) {
        mutableStateListOf<String>().apply { addAll(batchSummary.commonTopics) }
    }
    val selectedPeople = remember(batchSummary.commonPeople) {
        mutableStateListOf<String>().apply { addAll(batchSummary.commonPeople) }
    }
    var selectedFolder by remember(batchSummary.commonFolder) {
        mutableStateOf(batchSummary.commonFolder)
    }

    // Track items created inside this sheet so they remain visible if deselected
    val createdTopics = remember { mutableStateListOf<String>() }
    val createdPeople = remember { mutableStateListOf<String>() }
    val createdFolders = remember { mutableStateListOf<String>() }

    var inputQuery by rememberSaveable { mutableStateOf("") }
    val cleanInput = remember(inputQuery) { BatchCategorizeRules.normalize(inputQuery) }

    val allTopicNames = remember(availableTags, createdTopics.toList(), batchSummary.commonTopics) {
        buildList {
            addAll(availableTags.filter { it.type == TagType.TOPIC }.map { it.name })
            addAll(batchSummary.commonTopics)
            addAll(createdTopics)
        }.map(BatchCategorizeRules::normalize)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    val allPeopleNames = remember(availablePeople, createdPeople.toList(), batchSummary.commonPeople) {
        buildList {
            addAll(availablePeople)
            addAll(batchSummary.commonPeople)
            addAll(createdPeople)
        }.map(BatchCategorizeRules::normalize)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    val allFolderNames = remember(availableFolders, createdFolders.toList(), batchSummary.commonFolder) {
        buildList {
            addAll(availableFolders)
            batchSummary.commonFolder?.let(::add)
            addAll(createdFolders)
        }.map(BatchCategorizeRules::normalize)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    val activeType = activeTab?.type ?: TagType.TOPIC
    val (activeAvailable, activeSelectedList, partialCounts) = remember(
        activeType,
        allTopicNames,
        allPeopleNames,
        allFolderNames,
        selectedTopics.toList(),
        selectedPeople.toList(),
        selectedFolder,
        batchSummary
    ) {
        when (activeType) {
            TagType.TOPIC -> Triple(allTopicNames, selectedTopics.toList(), batchSummary.partialTopicCounts)
            TagType.PERSON -> Triple(allPeopleNames, selectedPeople.toList(), batchSummary.partialPersonCounts)
            TagType.FOLDER -> Triple(allFolderNames, listOfNotNull(selectedFolder), batchSummary.partialFolderCounts)
            TagType.MOOD -> Triple(emptyList(), emptyList(), emptyMap())
        }
    }

    val (displayedSelected, displayedAvailable) = remember(activeAvailable, activeSelectedList, inputQuery) {
        BatchCategorizeRules.filterAndSplit(
            availableNames = activeAvailable,
            selectedNames = activeSelectedList,
            queryRaw = inputQuery
        )
    }

    val isAlreadySelected = remember(activeSelectedList, cleanInput) {
        cleanInput.isNotEmpty() && activeSelectedList.any {
            BatchCategorizeRules.normalize(it).equals(cleanInput, ignoreCase = true)
        }
    }

    val canAdd = activeTab != null && cleanInput.isNotEmpty() && !isAlreadySelected

    val addOrSelectInput: () -> Unit = {
        val tab = activeTab
        if (tab != null && cleanInput.isNotEmpty() && !isAlreadySelected) {
            val matchedExisting = activeAvailable.firstOrNull {
                it.equals(cleanInput, ignoreCase = true)
            }
            val finalName = matchedExisting ?: cleanInput
            when (tab.type) {
                TagType.TOPIC -> {
                    if (matchedExisting == null && createdTopics.none { it.equals(finalName, ignoreCase = true) }) {
                        createdTopics.add(finalName)
                    }
                    if (selectedTopics.none { it.equals(finalName, ignoreCase = true) }) {
                        selectedTopics.add(finalName)
                    }
                }
                TagType.PERSON -> {
                    if (matchedExisting == null && createdPeople.none { it.equals(finalName, ignoreCase = true) }) {
                        createdPeople.add(finalName)
                    }
                    if (selectedPeople.none { it.equals(finalName, ignoreCase = true) }) {
                        selectedPeople.add(finalName)
                    }
                }
                TagType.FOLDER -> {
                    if (matchedExisting == null && createdFolders.none { it.equals(finalName, ignoreCase = true) }) {
                        createdFolders.add(finalName)
                    }
                    selectedFolder = finalName
                }
                TagType.MOOD -> Unit
            }
            inputQuery = ""
            focusRequester.requestFocus()
        }
    }

    val pendingDiff = remember(
        isFolderEnabled,
        isTopicsEnabled,
        isPeopleEnabled,
        batchSummary.commonFolder,
        selectedFolder,
        batchSummary.commonTopics,
        selectedTopics.toList(),
        batchSummary.commonPeople,
        selectedPeople.toList()
    ) {
        BatchCategorizeRules.computeDiff(
            isFolderEnabled = isFolderEnabled,
            isTopicsEnabled = isTopicsEnabled,
            isPeopleEnabled = isPeopleEnabled,
            initialCommonFolder = batchSummary.commonFolder,
            selectedFolder = selectedFolder,
            initialCommonTopics = batchSummary.commonTopics,
            selectedTopics = selectedTopics.toList(),
            initialCommonPeople = batchSummary.commonPeople,
            selectedPeople = selectedPeople.toList()
        )
    }

    val handleDismiss = {
        keyboardController?.hide()
        onDismissRequest()
    }

    val noteWord = if (selectedCount == 1) "note" else "notes"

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
                        text = "Organise Notes",
                        style = if (isCompactLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = handleDismiss,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary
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
                        text = "No tag categories are currently enabled.\nEnable Folders, Topics, or People in Settings → Tag Organiser.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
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
                            val tabCount = when (tab.type) {
                                TagType.TOPIC -> selectedTopics.size
                                TagType.PERSON -> selectedPeople.size
                                TagType.FOLDER -> if (selectedFolder != null) 1 else 0
                                TagType.MOOD -> 0
                            }
                            val bgColor by animateColorAsState(
                                targetValue = if (isSelected) colors.primary else colors.surfaceVariant,
                                label = "batch_tab_bg"
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (isSelected) colors.onPrimary else colors.textPrimary,
                                label = "batch_tab_fg"
                            )
                            val tabLabel = if (tabCount > 0) "${tab.label} ($tabCount)" else tab.label

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = if (isCompactLandscape) 36.dp else ComponentDimens.ButtonMinHeight)
                                    .clip(trackShape)
                                    .background(bgColor, trackShape)
                                    .semantics {
                                        role = Role.Tab
                                        selected = isSelected
                                        contentDescription = if (tabCount > 0) {
                                            "${tab.label}, $tabCount selected"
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
                // Single compact header row combining title, segmented tabs, and close button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.SpaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                    ) {
                        Text(
                            text = "Organise",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "· $selectedCount",
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            color = colors.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    tabsRowContent(Modifier.weight(1f))
                    IconButton(
                        onClick = handleDismiss,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary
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
                            text = "Organise Notes",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$selectedCount $noteWord selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = handleDismiss,
                        modifier = Modifier.physicalMinTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary
                        )
                    }
                }

                // Segmented Pill Category Tabs (Topics | People | Folders)
                tabsRowContent(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.SpaceMd)
                )
            }

            // Search / Create Input Bar (anchored at top so IME never hides it)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
            ) {
                OutlinedTextField(
                    value = inputQuery,
                    onValueChange = { incoming ->
                        inputQuery = incoming.take(BatchCategorizeRules.MAX_TAG_LENGTH)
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
                        if (inputQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { inputQuery = "" },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear input",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(IconSize.IconSm)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    isError = isAlreadySelected,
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
                        onDone = { addOrSelectInput() }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                )

                AppPrimaryButton(
                    onClick = addOrSelectInput,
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

            AnimatedVisibility(visible = isAlreadySelected) {
                Text(
                    text = "\"$cleanInput\" is already selected in ${activeTab.label}.",
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Spacing.SpaceX2s, start = Spacing.SpaceX2s)
                )
            }

            Spacer(modifier = Modifier.height(if (isCompactLandscape) Spacing.SpaceXs else Spacing.SpaceMd))

            // Fixed-height scrollable chip area (adapts only when keyboard is open)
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
                // Selected section
                if (displayedSelected.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
                        Text(
                            text = if (activeTab.type == TagType.FOLDER) {
                                "Selected folder"
                            } else if (cleanInput.isEmpty()) {
                                "Selected"
                            } else {
                                "Matching selected"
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
                            displayedSelected.forEach { name ->
                                BatchTagSelectionChip(
                                    label = name,
                                    isSelected = true,
                                    partialCount = null,
                                    totalSelectedNotes = selectedCount,
                                    categoryLabel = activeTab.label,
                                    onClick = {
                                        when (activeTab.type) {
                                            TagType.TOPIC -> selectedTopics.removeAll { it.equals(name, ignoreCase = true) }
                                            TagType.PERSON -> selectedPeople.removeAll { it.equals(name, ignoreCase = true) }
                                            TagType.FOLDER -> selectedFolder = null
                                            TagType.MOOD -> Unit
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (displayedSelected.isNotEmpty() && displayedAvailable.isNotEmpty()) {
                    HorizontalDivider(color = colors.divider)
                }

                // Available section
                if (displayedAvailable.isNotEmpty()) {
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
                            displayedAvailable.forEach { name ->
                                val partialCount = if (selectedCount > 1) {
                                    partialCounts[name.lowercase()]
                                } else {
                                    null
                                }
                                BatchTagSelectionChip(
                                    label = name,
                                    isSelected = false,
                                    partialCount = partialCount,
                                    totalSelectedNotes = selectedCount,
                                    categoryLabel = activeTab.label,
                                    onClick = {
                                        when (activeTab.type) {
                                            TagType.TOPIC -> {
                                                if (selectedTopics.none { it.equals(name, ignoreCase = true) }) {
                                                    selectedTopics.add(name)
                                                }
                                            }
                                            TagType.PERSON -> {
                                                if (selectedPeople.none { it.equals(name, ignoreCase = true) }) {
                                                    selectedPeople.add(name)
                                                }
                                            }
                                            TagType.FOLDER -> selectedFolder = name
                                            TagType.MOOD -> Unit
                                        }
                                        if (cleanInput.isNotEmpty()) {
                                            inputQuery = ""
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Empty state
                if (displayedSelected.isEmpty() && displayedAvailable.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.SpaceXl),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (cleanInput.isEmpty()) {
                                "No ${activeTab.pluralLower} yet. Type above to create your first ${activeTab.singularLower}."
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

            Spacer(modifier = Modifier.height(if (isCompactLandscape) Spacing.SpaceXs else Spacing.SpaceMd))

            // Apply button anchored at bottom
            val buttonText = when {
                !pendingDiff.hasChanges -> "No Changes to Apply"
                else -> "Apply to $selectedCount ${if (selectedCount == 1) "Note" else "Notes"}"
            }
            AppPrimaryButton(
                onClick = {
                    keyboardController?.hide()
                    onApply(
                        pendingDiff.targetFolder,
                        pendingDiff.tagsToAssign,
                        pendingDiff.tagsToRemove,
                        pendingDiff.folderToRemove
                    )
                },
                enabled = pendingDiff.hasChanges,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = buttonText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BatchTagSelectionChip(
    label: String,
    isSelected: Boolean,
    partialCount: Int?,
    totalSelectedNotes: Int,
    categoryLabel: String,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.RadiusPill)
    val bgColor = if (isSelected) colors.primary else colors.surface
    val fgColor = if (isSelected) colors.onPrimary else colors.textPrimary
    val borderColor = if (isSelected) colors.primary else colors.divider

    val a11yDescription = when {
        isSelected -> "Remove $label from $categoryLabel"
        partialCount != null -> "Apply $label to all notes, currently on $partialCount of $totalSelectedNotes"
        else -> "Apply $label to selected notes"
    }

    Box(
        modifier = Modifier
            .physicalMinTouchTarget()
            .semantics {
                role = Role.Checkbox
                selected = isSelected
                contentDescription = a11yDescription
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
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (partialCount != null && !isSelected) {
                Text(
                    text = "$partialCount/$totalSelectedNotes",
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
