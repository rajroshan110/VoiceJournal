package dev.voicejournal.ui.tags

import dev.voicejournal.domain.usecase.ExtractUnifiedTagsUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.repository.JournalRepository
import dev.voicejournal.ui.components.CollectionSortOption
import dev.voicejournal.ui.components.sortCollectionItems
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TagsUiState(
    val isLoading: Boolean = false,
    val selectedCategory: TagType? = TagType.TOPIC,
    val selectedTag: Tag? = null,
    val topicTags: List<TagItem> = emptyList(),
    val personTags: List<TagItem> = emptyList(),
    val notesInSelectedTag: List<JournalEntry> = emptyList(),
    val searchQuery: String = "",
    val isGridView: Boolean = true,
    val sortOption: CollectionSortOption = CollectionSortOption.NAME_ASC,
    val isCreateTagDialogOpen: Boolean = false,
    val tagToRename: Tag? = null,
    val tagToMerge: Tag? = null,
    val tagToDelete: TagItem? = null,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    val isTopicsEnabled: Boolean = true,
    val isPeopleEnabled: Boolean = true
)


@HiltViewModel
class TagsViewModel @Inject constructor(
    private val repository: JournalRepository,
    private val userPreferencesManager: UserPreferencesManager,
    private val extractUnifiedTagsUseCase: ExtractUnifiedTagsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(TagsUiState(isLoading = true))
    val uiState: StateFlow<TagsUiState> = _uiState.asStateFlow()

    private var allEntries: List<JournalEntry> = emptyList()
    private var allTags: List<Tag> = emptyList()

    init {
        observePreferences()
        observeData()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            userPreferencesManager.tagIsGridView.collect { isGrid ->
                _uiState.update { it.copy(isGridView = isGrid) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.timeFormat.collect { format ->
                _uiState.update { it.copy(timeFormat = format) }
            }
        }
        viewModelScope.launch {
            combine(
                userPreferencesManager.isTopicsEnabled,
                userPreferencesManager.isPeopleEnabled
            ) { topicsEnabled, peopleEnabled ->
                topicsEnabled to peopleEnabled
            }.collect { (topicsEnabled, peopleEnabled) ->
                _uiState.update { state ->
                    val resolvedCategory = when {
                        state.selectedCategory == TagType.TOPIC && topicsEnabled -> TagType.TOPIC
                        state.selectedCategory == TagType.PERSON && peopleEnabled -> TagType.PERSON
                        topicsEnabled -> TagType.TOPIC
                        peopleEnabled -> TagType.PERSON
                        else -> null
                    }
                    val keepSelectedTag = state.selectedTag != null && resolvedCategory == state.selectedCategory
                    state.copy(
                        isTopicsEnabled = topicsEnabled,
                        isPeopleEnabled = peopleEnabled,
                        selectedCategory = resolvedCategory,
                        selectedTag = if (keepSelectedTag) state.selectedTag else null
                    )
                }
            }
        }
    }

    private fun observeData() {
        viewModelScope.launch {
            combine(
                repository.getAllEntries(),
                repository.getAllTags()
            ) { entries, tags ->
                Pair(entries, tags)
            }.catch {
                _uiState.update { state -> state.copy(isLoading = false) }
            }.collect { (entries, tags) ->
                allEntries = entries
                allTags = tags
                recalculateTags()
            }
        }
    }

    private fun recalculateTags() {
        val extractedData = extractUnifiedTagsUseCase(allEntries, allTags)
        
        // Topics
        val allTopics = extractedData.allTopics

        val topicItems = allTopics.map { tag ->
            val cleanTagName = tag.name.trim().trimStart('#', '@').trim()
            val matchingEntries = allEntries.filter { entry ->
                entry.tags.any { it.type == TagType.TOPIC && it.name.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) }
            }
            TagItem(
                tag = tag,
                noteCount = matchingEntries.size,
                latestNoteDateMillis = matchingEntries.maxOfOrNull { it.createdAt } ?: 0L
            )
        }

        // People
        val allPeople = extractedData.allPersonTags

        val personItems = allPeople.map { tag ->
            val cleanTagName = tag.name.trim().trimStart('#', '@').trim()
            val matchingEntries = allEntries.filter { entry ->
                entry.tags.any { it.type == TagType.PERSON && it.name.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) } ||
                entry.people.any { it.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) }
            }
            TagItem(
                tag = tag,
                noteCount = matchingEntries.size,
                latestNoteDateMillis = matchingEntries.maxOfOrNull { it.createdAt } ?: 0L
            )
        }

        val currentSort = _uiState.value.sortOption
        val sortedTopics = sortCollectionItems(
            items = topicItems,
            sortOption = currentSort,
            nameSelector = { it.tag.name.trim().trimStart('#', '@').trim() },
            countSelector = { it.noteCount },
            latestDateSelector = { it.latestNoteDateMillis }
        )
        val sortedPeople = sortCollectionItems(
            items = personItems,
            sortOption = currentSort,
            nameSelector = { it.tag.name.trim().trimStart('#', '@').trim() },
            countSelector = { it.noteCount },
            latestDateSelector = { it.latestNoteDateMillis }
        )

        val currentSelected = _uiState.value.selectedTag
        val updatedNotesInSelected = if (currentSelected != null) {
            val cleanTagName = currentSelected.name.trim().trimStart('#', '@').trim()
            allEntries.filter { entry ->
                if (currentSelected.type == TagType.PERSON) {
                    entry.tags.any { it.type == TagType.PERSON && it.name.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) } ||
                    entry.people.any { it.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) }
                } else {
                    entry.tags.any { it.type == TagType.TOPIC && it.name.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) }
                }
            }
        } else {
            emptyList()
        }

        _uiState.update { current ->
            current.copy(
                isLoading = false,
                topicTags = sortedTopics,
                personTags = sortedPeople,
                notesInSelectedTag = updatedNotesInSelected
            )
        }
    }

    fun selectCategory(category: TagType?, clearSearch: Boolean = true) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                selectedTag = null,
                searchQuery = if (clearSearch) "" else it.searchQuery
            )
        }
    }

    fun selectTag(tag: Tag?) {
        val notes = if (tag != null) {
            val cleanTagName = tag.name.trim().trimStart('#', '@').trim()
            allEntries.filter { entry ->
                if (tag.type == TagType.PERSON) {
                    entry.tags.any { it.type == TagType.PERSON && it.name.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) } ||
                    entry.people.any { it.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) }
                } else {
                    entry.tags.any { it.type == TagType.TOPIC && it.name.trim().trimStart('#', '@').trim().equals(cleanTagName, ignoreCase = true) }
                }
            }
        } else {
            emptyList()
        }
        _uiState.update { it.copy(selectedTag = tag, notesInSelectedTag = notes) }
    }

    fun createTag(tagName: String, tagType: TagType) {
        val cleanName = tagName.trim()
        if (cleanName.isEmpty()) return

        viewModelScope.launch {
            repository.getOrCreateTag(cleanName, tagType)
            recalculateTags()
            setCreateTagDialogOpen(false)
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSortOption(option: CollectionSortOption) {
        _uiState.update { current ->
            current.copy(
                sortOption = option,
                topicTags = sortCollectionItems(
                    items = current.topicTags,
                    sortOption = option,
                    nameSelector = { it.tag.name.trim().trimStart('#', '@').trim() },
                    countSelector = { it.noteCount },
                    latestDateSelector = { it.latestNoteDateMillis }
                ),
                personTags = sortCollectionItems(
                    items = current.personTags,
                    sortOption = option,
                    nameSelector = { it.tag.name.trim().trimStart('#', '@').trim() },
                    countSelector = { it.noteCount },
                    latestDateSelector = { it.latestNoteDateMillis }
                )
            )
        }
    }

    fun toggleViewMode() {
        val nextMode = !_uiState.value.isGridView
        _uiState.update { it.copy(isGridView = nextMode) }
        viewModelScope.launch {
            userPreferencesManager.setTagIsGridView(nextMode)
        }
    }

    fun setCreateTagDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isCreateTagDialogOpen = open) }
    }

    fun setTagToRename(tag: Tag?) {
        _uiState.update { it.copy(tagToRename = tag) }
    }

    fun setTagToMerge(tag: Tag?) {
        _uiState.update { it.copy(tagToMerge = tag) }
    }

    fun setTagToDelete(tagItem: TagItem?) {
        _uiState.update { it.copy(tagToDelete = tagItem) }
    }

    fun deleteTagOnly(tag: Tag) {
        viewModelScope.launch {
            repository.deleteTagEverywhere(tag)
            if (_uiState.value.selectedTag?.id == tag.id) {
                _uiState.update { it.copy(selectedTag = null, notesInSelectedTag = emptyList()) }
            }
            setTagToDelete(null)
        }
    }

    fun deleteTagAndNotes(tag: Tag) {
        viewModelScope.launch {
            repository.deleteTagAndNotes(tag)
            if (_uiState.value.selectedTag?.id == tag.id) {
                _uiState.update { it.copy(selectedTag = null, notesInSelectedTag = emptyList()) }
            }
            setTagToDelete(null)
        }
    }

    fun renameTag(tag: Tag, newName: String) {
        viewModelScope.launch {
            repository.renameTag(tag.id, newName, tag.type)
            recalculateTags()
            setTagToRename(null)
        }
    }

    fun mergeTags(sourceTag: Tag, targetTag: Tag) {
        viewModelScope.launch {
            repository.mergeTags(sourceTag.id, targetTag.id)
            recalculateTags()
            setTagToMerge(null)
        }
    }
}
