package dev.voicejournal.ui.journal

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioWaveformExtractor
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.repository.JournalRepository
import dev.voicejournal.domain.usecase.DeleteEntryUseCase
import dev.voicejournal.domain.usecase.ExtractUnifiedTagsUseCase
import dev.voicejournal.domain.usecase.GetAllEntriesUseCase
import dev.voicejournal.domain.usecase.GetAllTagsUseCase
import android.net.Uri
import dev.voicejournal.data.backup.ImportManager
import dev.voicejournal.data.backup.v1.dto.BackupErrorType
import dev.voicejournal.ui.components.mapBackupImportErrorToDialog
import dev.voicejournal.ui.journal.components.SortOption
import dev.voicejournal.ui.settings.BackupResultDialog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.audio.AudioFileRepair
import dev.voicejournal.data.storage.MediaStorageManager
import java.io.File
import javax.inject.Inject

enum class PlaybackStatus {
    Idle,
    Buffering,
    Playing,
    Paused,
    Error
}

@Immutable
data class CardPlaybackState(
    val activeEntryId: Long? = null,
    val activeTrackId: String? = null,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val status: PlaybackStatus = PlaybackStatus.Idle,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
sealed interface FeedState {
    data object Loading : FeedState
    data object EmptyGlobal : FeedState
    data object EmptyFiltered : FeedState
    @Immutable
    data class Success(val entries: List<JournalEntry>) : FeedState
    data class Error(val message: String) : FeedState
}

@Immutable
data class FilterState(
    val selectedTags: Set<String> = emptySet(),
    val selectedPeople: Set<String> = emptySet(),
    val selectedMoods: Set<String> = emptySet()
)

@Immutable
data class SelectionState(
    val isSelectionMode: Boolean = false,
    val selectedEntryIds: Set<Long> = emptySet()
)

@Immutable
data class JournalUiState(
    val feedState: FeedState = FeedState.Loading,
    val entries: List<JournalEntry> = emptyList(),
    val availableTags: List<Tag> = emptyList(),
    val availablePeople: List<String> = emptyList(),
    val filterState: FilterState = FilterState(),
    val sortOption: SortOption = SortOption.MODIFIED_DESC,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val permissionGranted: Boolean = true,
    val isRefreshing: Boolean = false,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    val isFolderEnabled: Boolean = false,
    val isNotesOrganisationEnabled: Boolean = false,
    val isTopicsEnabled: Boolean = true,
    val isPeopleEnabled: Boolean = true,
    val isMoodEnabled: Boolean = true,
    val journalFeedStyle: JournalFeedStyle = JournalFeedStyle.EDITORIAL,
    val isImporting: Boolean = false,
    val backupProgressText: String? = null,
    val backupResultDialog: BackupResultDialog? = null,
    val pendingPlainImportUri: android.net.Uri? = null,
    val pendingEncryptedImportUri: android.net.Uri? = null,
    val importPasswordError: String? = null
)

private data class JournalPrefConfig(
    val timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    val isFolderEnabled: Boolean = false,
    val isNotesOrganisationEnabled: Boolean = false,
    val isTopicsEnabled: Boolean = true,
    val isPeopleEnabled: Boolean = true,
    val isMoodEnabled: Boolean = true,
    val journalFeedStyle: JournalFeedStyle = JournalFeedStyle.EDITORIAL
)

private data class JournalStatusState(
    val searchActive: Boolean,
    val permission: Boolean,
    val refreshing: Boolean,
    val errorMsg: String?
)

private data class JournalBackupState(
    val isImporting: Boolean,
    val progressText: String?,
    val resultDialog: BackupResultDialog?,
    val pendingPlainImportUri: android.net.Uri? = null,
    val pendingEncryptedImportUri: android.net.Uri? = null,
    val importPasswordError: String? = null
)


@HiltViewModel
class JournalViewModel internal constructor(
    @ApplicationContext private val context: Context,
    private val savedStateHandle: SavedStateHandle,
    private val getAllEntriesUseCase: GetAllEntriesUseCase,
    private val getAllTagsUseCase: GetAllTagsUseCase,
    private val deleteEntryUseCase: DeleteEntryUseCase,
    private val extractUnifiedTagsUseCase: ExtractUnifiedTagsUseCase,
    private val journalRepository: JournalRepository,
    private val audioPlayerManager: AudioPlayerManager,
    private val userPreferencesManager: UserPreferencesManager,
    private val importManager: ImportManager,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        savedStateHandle: SavedStateHandle,
        getAllEntriesUseCase: GetAllEntriesUseCase,
        getAllTagsUseCase: GetAllTagsUseCase,
        deleteEntryUseCase: DeleteEntryUseCase,
        extractUnifiedTagsUseCase: ExtractUnifiedTagsUseCase,
        journalRepository: JournalRepository,
        audioPlayerManager: AudioPlayerManager,
        userPreferencesManager: UserPreferencesManager,
        importManager: ImportManager
    ) : this(
        context = context,
        savedStateHandle = savedStateHandle,
        getAllEntriesUseCase = getAllEntriesUseCase,
        getAllTagsUseCase = getAllTagsUseCase,
        deleteEntryUseCase = deleteEntryUseCase,
        extractUnifiedTagsUseCase = extractUnifiedTagsUseCase,
        journalRepository = journalRepository,
        audioPlayerManager = audioPlayerManager,
        userPreferencesManager = userPreferencesManager,
        importManager = importManager,
        defaultDispatcher = Dispatchers.Default,
        ioDispatcher = Dispatchers.IO
    )

    private val _filterState = MutableStateFlow(FilterState())
    private val _sortOption = MutableStateFlow<SortOption?>(null)
    private val _searchQuery = MutableStateFlow(savedStateHandle.get<String>("search_query") ?: "")
    private val _isSearchActive = MutableStateFlow(false)
    private val _permissionGranted = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _loadError = MutableStateFlow<String?>(null)
    private val _isImporting = MutableStateFlow(false)
    private val _backupProgressText = MutableStateFlow<String?>(null)
    private val _backupResultDialog = MutableStateFlow<BackupResultDialog?>(null)
    private val _pendingPlainImportUri = MutableStateFlow<android.net.Uri?>(null)
    private val _pendingEncryptedImportUri = MutableStateFlow<android.net.Uri?>(null)
    private val _importPasswordError = MutableStateFlow<String?>(null)

    private val _cardPlaybackState = MutableStateFlow(CardPlaybackState())
    val cardPlaybackState: StateFlow<CardPlaybackState> = _cardPlaybackState.asStateFlow()

    private val _selectionState = MutableStateFlow(SelectionState())
    val selectionState: StateFlow<SelectionState> = _selectionState.asStateFlow()

    @Volatile
    private var latestUnfilteredEntries: List<JournalEntry> = emptyList()

    private val _uiState = MutableStateFlow(JournalUiState())
    val uiState: StateFlow<JournalUiState> = _uiState.asStateFlow()

    private fun findTrackId(entryId: Long?, audioPath: String?): String? {
        if (audioPath.isNullOrBlank()) return null
        val targetEntry = _uiState.value.entries.firstOrNull { it.id == entryId }
            ?: _uiState.value.entries.firstOrNull { entry -> entry.allAudioTracks.any { it.path == audioPath || it.id == audioPath } }
        return targetEntry?.allAudioTracks?.firstOrNull { it.path == audioPath || it.id == audioPath }?.id
            ?: targetEntry?.allAudioTracks?.firstOrNull()?.id
    }

    init {
        viewModelScope.launch {
            audioPlayerManager.playbackState.collect { state ->
                val current = _cardPlaybackState.value
                when (state) {
                    is PlayerState.Playing -> {
                        val entryId = state.entryId ?: current.activeEntryId
                        val trackId = findTrackId(entryId, state.audioPath) ?: current.activeTrackId
                        _cardPlaybackState.value = current.copy(
                            activeEntryId = entryId,
                            activeTrackId = trackId,
                            status = PlaybackStatus.Playing,
                            currentPositionMs = state.currentPosition
                        )
                    }
                    is PlayerState.Paused -> {
                        val entryId = state.entryId ?: current.activeEntryId
                        val trackId = findTrackId(entryId, state.audioPath) ?: current.activeTrackId
                        _cardPlaybackState.value = current.copy(
                            activeEntryId = entryId,
                            activeTrackId = trackId,
                            status = PlaybackStatus.Paused,
                            currentPositionMs = state.currentPosition
                        )
                    }
                    is PlayerState.Ended -> {
                        _cardPlaybackState.value = current.copy(
                            activeEntryId = null,
                            activeTrackId = null,
                            status = PlaybackStatus.Idle,
                            currentPositionMs = 0L
                        )
                    }
                    is PlayerState.Idle -> {
                        if (current.status != PlaybackStatus.Error) {
                            _cardPlaybackState.value = current.copy(
                                activeEntryId = null,
                                activeTrackId = null,
                                status = PlaybackStatus.Idle,
                                currentPositionMs = 0L
                            )
                        }
                    }
                    is PlayerState.Error -> {
                        _cardPlaybackState.value = current.copy(
                            status = PlaybackStatus.Error,
                            currentPositionMs = 0L,
                            errorMessage = state.message
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            userPreferencesManager.sortOption
                .catch { emit(SortOption.MODIFIED_DESC) }
                .collect { opt ->
                    _sortOption.value = opt
                }
        }

        viewModelScope.launch {
            val rawEntriesFlow = getAllEntriesUseCase().catch { e ->
                _loadError.value = e.message ?: "Failed to load journal entries"
            }
            val rawTagsFlow = getAllTagsUseCase().catch { }

            val extractedDataFlow = combine(rawEntriesFlow, rawTagsFlow) { rawEntries, rawTags ->
                val extracted = extractUnifiedTagsUseCase(rawEntries, rawTags)
                Triple(rawEntries, extracted.allTags, extracted.allPeople)
            }.distinctUntilChanged().flowOn(defaultDispatcher)

            val prefConfigFlow = combine(
                combine(
                    userPreferencesManager.timeFormat,
                    userPreferencesManager.isFolderEnabled,
                    userPreferencesManager.isNotesOrganisationEnabled
                ) { tf, fe, noe -> Triple(tf, fe, noe) },
                combine(
                    userPreferencesManager.isTopicsEnabled,
                    userPreferencesManager.isPeopleEnabled,
                    userPreferencesManager.isMoodEnabled
                ) { te, pe, me -> Triple(te, pe, me) },
                userPreferencesManager.journalFeedStyle
            ) { p1, p2, feedStyle ->
                JournalPrefConfig(
                    timeFormat = p1.first,
                    isFolderEnabled = p1.second,
                    isNotesOrganisationEnabled = p1.third,
                    isTopicsEnabled = p2.first,
                    isPeopleEnabled = p2.second,
                    isMoodEnabled = p2.third,
                    journalFeedStyle = feedStyle
                )
            }

            val filteredDataFlow = combine(
                extractedDataFlow,
                _filterState,
                _sortOption.filterNotNull(),
                _searchQuery,
                prefConfigFlow
            ) { data, filters, sort, query, prefs ->
                val rawEntries = data.first
                latestUnfilteredEntries = rawEntries
                val allTags = data.second
                val extractedPeople = data.third
                scheduleWaveformBackfill(rawEntries)

                val filtered = rawEntries.filter { entry ->
                    val textContent = "${entry.title ?: ""} ${entry.plainUserText ?: ""} ${entry.transcript ?: ""}"

                    val matchesQuery = query.isBlank() || textContent.contains(query, ignoreCase = true)

                    val matchesTags = !prefs.isTopicsEnabled || filters.selectedTags.isEmpty() ||
                            entry.tags.any { tag ->
                                tag.type == TagType.TOPIC &&
                                filters.selectedTags.any { it.equals(tag.name.trim().trimStart('#', '@').trim(), ignoreCase = true) }
                            }

                    val matchesPeople = !prefs.isPeopleEnabled || filters.selectedPeople.isEmpty() ||
                            entry.tags.any { tag ->
                                tag.type == TagType.PERSON &&
                                filters.selectedPeople.any { it.equals(tag.name.trim().trimStart('#', '@').trim(), ignoreCase = true) }
                            } ||
                            entry.people.any { p ->
                                filters.selectedPeople.any { it.equals(p.trim().trimStart('#', '@').trim(), ignoreCase = true) }
                            }

                    val matchesMoods = !prefs.isMoodEnabled || filters.selectedMoods.isEmpty() || (entry.mood in filters.selectedMoods)

                    matchesQuery && matchesTags && matchesPeople && matchesMoods
                }

                val sorted = sortEntries(filtered, sort)

                val hasAnyFilters = (prefs.isTopicsEnabled && filters.selectedTags.isNotEmpty()) ||
                        (prefs.isPeopleEnabled && filters.selectedPeople.isNotEmpty()) ||
                        (prefs.isMoodEnabled && filters.selectedMoods.isNotEmpty()) ||
                        query.isNotBlank()

                val feed = when {
                    rawEntries.isEmpty() -> FeedState.EmptyGlobal
                    sorted.isEmpty() && hasAnyFilters -> FeedState.EmptyFiltered
                    else -> FeedState.Success(sorted)
                }

                JournalUiState(
                    feedState = feed,
                    entries = sorted,
                    availableTags = allTags,
                    availablePeople = extractedPeople,
                    filterState = filters,
                    sortOption = sort,
                    searchQuery = query,
                    timeFormat = prefs.timeFormat,
                    isFolderEnabled = prefs.isFolderEnabled,
                    isNotesOrganisationEnabled = prefs.isNotesOrganisationEnabled,
                    isTopicsEnabled = prefs.isTopicsEnabled,
                    isPeopleEnabled = prefs.isPeopleEnabled,
                    isMoodEnabled = prefs.isMoodEnabled,
                    journalFeedStyle = prefs.journalFeedStyle
                )
            }.distinctUntilChanged().flowOn(defaultDispatcher)

            val statusFlow = combine(
                _isSearchActive,
                _permissionGranted,
                _isRefreshing,
                _loadError
            ) { searchActive, permission, refreshing, errorMsg ->
                JournalStatusState(searchActive, permission, refreshing, errorMsg)
            }

            val backupFlow = combine(
                _isImporting,
                _backupProgressText,
                _backupResultDialog,
                _pendingPlainImportUri,
                _pendingEncryptedImportUri,
                _importPasswordError
            ) { args: Array<Any?> ->
                JournalBackupState(
                    isImporting = args[0] as Boolean,
                    progressText = args[1] as String?,
                    resultDialog = args[2] as BackupResultDialog?,
                    pendingPlainImportUri = args[3] as android.net.Uri?,
                    pendingEncryptedImportUri = args[4] as android.net.Uri?,
                    importPasswordError = args[5] as String?
                )
            }

            combine(
                filteredDataFlow,
                statusFlow,
                backupFlow
            ) { baseState, status, backup ->
                val stateWithStatus = if (status.errorMsg != null) {
                    baseState.copy(
                        feedState = FeedState.Error(status.errorMsg),
                        isSearchActive = status.searchActive,
                        permissionGranted = status.permission,
                        isRefreshing = status.refreshing
                    )
                } else {
                    baseState.copy(
                        isSearchActive = status.searchActive,
                        permissionGranted = status.permission,
                        isRefreshing = status.refreshing
                    )
                }
                stateWithStatus.copy(
                    isImporting = backup.isImporting,
                    backupProgressText = backup.progressText,
                    backupResultDialog = backup.resultDialog,
                    pendingPlainImportUri = backup.pendingPlainImportUri,
                    pendingEncryptedImportUri = backup.pendingEncryptedImportUri,
                    importPasswordError = backup.importPasswordError
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    private var playbackPrepJob: Job? = null
    private val waveformBackfillAttemptedIds = java.util.Collections.synchronizedSet(HashSet<Long>())

    private fun scheduleWaveformBackfill(entries: List<JournalEntry>) {
        val candidates = entries.filter { entry ->
            entry.id > 0L &&
                entry.id !in waveformBackfillAttemptedIds &&
                entry.allAudioTracks.any { AudioWaveformExtractor.needsDynamicReextract(it.rawWaveformAmplitudes) && it.path.isNotBlank() }
        }
        if (candidates.isEmpty()) return
        candidates.forEach { waveformBackfillAttemptedIds.add(it.id) }

        viewModelScope.launch(ioDispatcher) {
            for (entry in candidates) {
                val extractedByTrack = mutableMapOf<String, List<Byte>>()
                for (track in entry.allAudioTracks) {
                    if (AudioWaveformExtractor.needsDynamicReextract(track.rawWaveformAmplitudes) && track.path.isNotBlank()) {
                        val amps = AudioWaveformExtractor.extract(track.path)
                        if (amps.isNotEmpty()) {
                            extractedByTrack[track.id] = amps
                        }
                    }
                }
                if (extractedByTrack.isNotEmpty()) {
                    try {
                        journalRepository.updateTrackWaveforms(entry.id, extractedByTrack)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun playTrack(entry: JournalEntry, track: AudioTrack, initialSeekMs: Long? = null) {
        val currentPlayback = _cardPlaybackState.value

        if (currentPlayback.activeEntryId == entry.id && currentPlayback.activeTrackId == track.id) {
            if (currentPlayback.status == PlaybackStatus.Playing) {
                playbackPrepJob?.cancel()
                audioPlayerManager.pause()
            } else if (currentPlayback.status == PlaybackStatus.Paused) {
                playbackPrepJob?.cancel()
                audioPlayerManager.resume()
            } else {
                startPlaybackForTrack(track, entry.id, initialSeekMs)
            }
        } else {
            playbackPrepJob?.cancel()
            audioPlayerManager.stop()
            startPlaybackForTrack(track, entry.id, initialSeekMs)
        }
    }

    private fun startPlaybackForTrack(track: AudioTrack, parentEntryId: Long, initialSeekMs: Long? = null) {
        playbackPrepJob?.cancel()
        playbackPrepJob = viewModelScope.launch {
            val resolvedPath = withContext(ioDispatcher) {
                val directFile = if (track.path.isNotEmpty()) File(track.path) else null
                val fileToPlay = if (directFile != null && directFile.exists() && directFile.length() > 0L) {
                    directFile
                } else {
                    val resolvedFile = MediaStorageManager.getAudioFile(context, track.path)
                    if (resolvedFile.exists() && resolvedFile.length() > 0L) resolvedFile else null
                }

                if (fileToPlay != null && fileToPlay.extension.equals("wav", ignoreCase = true)) {
                    AudioFileRepair.repairWavFile(fileToPlay)
                }

                fileToPlay?.takeIf { it.exists() && it.length() > 0L }?.absolutePath
            }

            if (resolvedPath == null) {
                _cardPlaybackState.value = CardPlaybackState(
                    activeEntryId = parentEntryId,
                    activeTrackId = track.id,
                    status = PlaybackStatus.Error,
                    errorMessage = "Audio track file unavailable"
                )
                return@launch
            }

            _cardPlaybackState.value = CardPlaybackState(
                activeEntryId = parentEntryId,
                activeTrackId = track.id,
                status = PlaybackStatus.Buffering,
                currentPositionMs = initialSeekMs ?: 0L
            )

            audioPlayerManager.play(
                audioPath = resolvedPath,
                title = "Voice Note Track",
                entryId = parentEntryId,
                initialSeekMs = initialSeekMs ?: 0L,
                playbackSpeed = 1.0f
            )
        }
    }

    fun clearPlaybackError() {
        if (_cardPlaybackState.value.status == PlaybackStatus.Error) {
            _cardPlaybackState.value = CardPlaybackState()
        }
        if (audioPlayerManager.playbackState.value is PlayerState.Error) {
            audioPlayerManager.clearError()
        }
    }

    fun seekTrackToFraction(entry: JournalEntry, track: AudioTrack, fraction: Float) {
        val currentPlayback = _cardPlaybackState.value
        val isPlayingThisTrack = currentPlayback.activeEntryId == entry.id &&
            currentPlayback.activeTrackId == track.id &&
            currentPlayback.status == PlaybackStatus.Playing
        if (!isPlayingThisTrack) return

        val duration = track.durationMs.coerceAtLeast(1000L)
        val targetPos = (duration * fraction.coerceIn(0f, 1f)).toLong()
        audioPlayerManager.seekTo(targetPos)
        _cardPlaybackState.value = currentPlayback.copy(currentPositionMs = targetPos)
    }

    fun toggleSearch() {
        val next = !_isSearchActive.value
        _isSearchActive.value = next
        if (!next) {
            savedStateHandle["search_query"] = ""
            _searchQuery.value = ""
        }
    }

    fun updateSearchQuery(query: String) {
        savedStateHandle["search_query"] = query
        _searchQuery.value = query
    }

    fun setSearchQuery(query: String) = updateSearchQuery(query)

    fun toggleTagFilter(tagName: String) {
        val cleanTag = tagName.trim().trimStart('#', '@').trim()
        val current = _filterState.value.selectedTags
        val existing = current.firstOrNull { it.equals(cleanTag, ignoreCase = true) }
        val next = if (existing != null) {
            current.filterNot { it.equals(cleanTag, ignoreCase = true) }.toSet()
        } else {
            current + cleanTag
        }
        _filterState.value = _filterState.value.copy(selectedTags = next)
    }

    fun setTagFilter(tag: String) {
        val cleanTag = tag.trim().trimStart('#', '@').trim()
        if (cleanTag.isBlank()) return
        _filterState.value = _filterState.value.copy(selectedTags = setOf(cleanTag))
    }

    fun togglePersonFilter(person: String) {
        val cleanPerson = person.trim().trimStart('#', '@').trim()
        val current = _filterState.value.selectedPeople
        val existing = current.firstOrNull { it.equals(cleanPerson, ignoreCase = true) }
        val next = if (existing != null) {
            current.filterNot { it.equals(cleanPerson, ignoreCase = true) }.toSet()
        } else {
            current + cleanPerson
        }
        _filterState.value = _filterState.value.copy(selectedPeople = next)
    }

    fun setPersonFilter(person: String) {
        val cleanPerson = person.trim().trimStart('#', '@').trim()
        if (cleanPerson.isBlank()) return
        _filterState.value = _filterState.value.copy(selectedPeople = setOf(cleanPerson))
    }

    fun toggleMoodFilter(mood: String) {
        val current = _filterState.value.selectedMoods
        val next = if (mood in current) current - mood else current + mood
        _filterState.value = _filterState.value.copy(selectedMoods = next)
    }

    fun clearAllFilters() {
        _filterState.value = FilterState()
        _searchQuery.value = ""
    }

    fun setSortOption(option: SortOption) {
        val previousSort = _sortOption.value ?: SortOption.MODIFIED_DESC
        val entriesSnapshot = latestUnfilteredEntries
        val shouldSeedManualOrder = option == SortOption.MANUAL &&
            entriesSnapshot.isNotEmpty() &&
            entriesSnapshot.none { it.manualOrder != null }

        if (shouldSeedManualOrder) {
            val ordered = sortEntries(entriesSnapshot, previousSort)
            val seededOrders = buildSectionOrderMap(ordered)
            viewModelScope.launch {
                journalRepository.updateManualOrders(seededOrders)
                userPreferencesManager.setSortOption(option)
                _sortOption.value = option
            }
            return
        }

        _sortOption.value = option
        viewModelScope.launch {
            userPreferencesManager.setSortOption(option)
        }
    }

    fun reorderEntriesInSection(isPinnedSection: Boolean, orderedEntryIds: List<Long>) {
        if (orderedEntryIds.size < 2) return
        val updates = orderedEntryIds.mapIndexed { index, id -> id to index.toLong() }.toMap()
        viewModelScope.launch {
            journalRepository.updateManualOrders(updates)
        }
    }

    fun moveEntryByStep(entryId: Long, isPinnedSection: Boolean, delta: Int) {
        if (delta == 0) return
        val sectionEntries = _uiState.value.entries.filter { it.isPinned == isPinnedSection }
        val currentIndex = sectionEntries.indexOfFirst { it.id == entryId }
        if (currentIndex == -1) return
        val targetIndex = (currentIndex + delta).coerceIn(0, sectionEntries.lastIndex)
        if (targetIndex == currentIndex) return
        val reorderedIds = sectionEntries.map { it.id }.toMutableList().apply {
            val moved = removeAt(currentIndex)
            add(targetIndex, moved)
        }
        reorderEntriesInSection(isPinnedSection, reorderedIds)
    }

    fun refreshFeed() {
        viewModelScope.launch {
            _isRefreshing.value = true
            _loadError.value = null
            val startTime = System.currentTimeMillis()
            try {
                journalRepository.refreshAndHealData()
            } catch (e: Exception) {
                if (_uiState.value.entries.isEmpty()) {
                    _loadError.value = e.message ?: "Failed to refresh data"
                }
            } finally {
                val elapsed = System.currentTimeMillis() - startTime
                val remaining = 400L - elapsed
                if (remaining > 0L) {
                    kotlinx.coroutines.delay(remaining)
                }
                _isRefreshing.value = false
            }
        }
    }

    fun retryFeedLoad() {
        _loadError.value = null
    }

    fun setPermissionGranted(granted: Boolean) {
        _permissionGranted.value = granted
    }

    fun toggleEntrySelection(entryId: Long) {
        val current = _selectionState.value.selectedEntryIds
        val next = if (entryId in current) current - entryId else current + entryId
        _selectionState.value = SelectionState(
            isSelectionMode = next.isNotEmpty(),
            selectedEntryIds = next
        )
    }

    fun clearSelection() {
        _selectionState.value = SelectionState()
    }

    fun deleteSelectedEntries() {
        val idsToDelete = _selectionState.value.selectedEntryIds
        if (idsToDelete.isEmpty()) return

        viewModelScope.launch {
            val entriesToDelete = _uiState.value.entries.filter { it.id in idsToDelete }
            entriesToDelete.forEach { entry ->
                deleteEntryUseCase(entry.id)
            }
            clearSelection()
        }
    }

    fun deleteSingleEntry(entryId: Long) {
        viewModelScope.launch {
            deleteEntryUseCase(entryId)
        }
    }

    fun archiveSelectedEntries() {
        val idsToArchive = _selectionState.value.selectedEntryIds
        if (idsToArchive.isEmpty()) return

        viewModelScope.launch {
            val entriesToArchive = _uiState.value.entries.filter { it.id in idsToArchive }
            entriesToArchive.forEach { entry ->
                journalRepository.archiveEntry(entry.id)
            }
            clearSelection()
        }
    }

    fun togglePinSelectedEntries() {
        val ids = _selectionState.value.selectedEntryIds
        if (ids.isEmpty()) return

        val selectedEntries = _uiState.value.entries.filter { it.id in ids }
        val shouldPin = selectedEntries.any { !it.isPinned }

        viewModelScope.launch {
            journalRepository.setPinnedEntries(ids.toList(), shouldPin)
            clearSelection()
        }
    }

    fun setPinnedEntries(entryIds: List<Long>, isPinned: Boolean) {
        if (entryIds.isEmpty()) return
        viewModelScope.launch {
            journalRepository.setPinnedEntries(entryIds, isPinned)
        }
    }

    fun batchCategorizeSelectedEntries(
        targetFolder: String?,
        tagsToAssign: List<Tag>,
        tagsToRemove: List<Tag>,
        folderToRemove: String?
    ) {
        val ids = _selectionState.value.selectedEntryIds
        if (ids.isEmpty()) return

        viewModelScope.launch {
            journalRepository.batchCategorizeEntries(
                ids = ids.toList(),
                targetFolder = targetFolder,
                tagsToAssign = tagsToAssign,
                tagsToRemove = tagsToRemove,
                folderToRemove = folderToRemove
            )
            clearSelection()
        }
    }

    fun stopAudioOnLeave(navigatingToEntryId: Long? = null) {
        val activeId = _cardPlaybackState.value.activeEntryId
        if (navigatingToEntryId == null || activeId == null || navigatingToEntryId != activeId) {
            playbackPrepJob?.cancel()
            audioPlayerManager.stop()
            _cardPlaybackState.value = CardPlaybackState()
        }
    }

    fun prepareImportFromUri(sourceUri: android.net.Uri) {
        viewModelScope.launch {
            _pendingPlainImportUri.value = null
            _pendingEncryptedImportUri.value = null
            _importPasswordError.value = null
            val isEncrypted = importManager.isEncryptedUri(sourceUri)
            if (isEncrypted) {
                _pendingEncryptedImportUri.value = sourceUri
            } else {
                _pendingPlainImportUri.value = sourceUri
            }
        }
    }

    fun dismissPendingImport() {
        _pendingPlainImportUri.value = null
        _pendingEncryptedImportUri.value = null
        _importPasswordError.value = null
    }

    fun importBackupFromUri(sourceUri: android.net.Uri, passphrase: CharArray? = null) {
        viewModelScope.launch {
            _isImporting.value = true
            _backupProgressText.value = if (passphrase != null) "Decrypting backup…" else "Validating backup…"
            _importPasswordError.value = null
            _backupResultDialog.value = null

            val result = importManager.importFromUri(sourceUri, passphrase) { progress ->
                _backupProgressText.value = progress
            }
            _isImporting.value = false
            _backupProgressText.value = null
            when {
                result.success -> {
                    _pendingPlainImportUri.value = null
                    _pendingEncryptedImportUri.value = null
                    _importPasswordError.value = null
                    _backupResultDialog.value = BackupResultDialog(
                        title = "Backup Restored",
                        message = "Your backup has been restored successfully."
                    )
                }
                result.errorType == BackupErrorType.WRONG_PASSWORD -> {
                    _pendingEncryptedImportUri.value = sourceUri
                    _importPasswordError.value = "Incorrect password. Please try again."
                }
                result.errorType == BackupErrorType.PASSWORD_REQUIRED -> {
                    _pendingPlainImportUri.value = null
                    _pendingEncryptedImportUri.value = sourceUri
                    _importPasswordError.value = null
                }
                else -> {
                    _pendingPlainImportUri.value = null
                    _pendingEncryptedImportUri.value = null
                    _importPasswordError.value = null
                    _backupResultDialog.value = mapBackupImportErrorToDialog(result.validationErrors, null, result.errorType)
                }
            }
        }
    }

    fun dismissBackupResultDialog() {
        _backupResultDialog.value = null
    }
}

internal fun sortEntries(entries: List<JournalEntry>, sort: SortOption): List<JournalEntry> {
    val baseComparator: Comparator<JournalEntry> = when (sort) {
        SortOption.CREATED_DESC -> compareByDescending { it.createdAt }
        SortOption.CREATED_ASC -> compareBy { it.createdAt }
        SortOption.MODIFIED_DESC -> compareByDescending { it.updatedAt }
        SortOption.MODIFIED_ASC -> compareBy { it.updatedAt }
        SortOption.DURATION_DESC -> compareByDescending<JournalEntry> { it.audioDurationMs }
            .thenByDescending { it.updatedAt }
        SortOption.DURATION_ASC -> compareBy<JournalEntry> { it.audioDurationMs == 0L }
            .thenBy { it.audioDurationMs }
            .thenByDescending { it.updatedAt }
        SortOption.TITLE_ASC -> compareBy<JournalEntry> {
            val key = it.title?.trim()?.takeIf { s -> s.isNotEmpty() }
                ?: it.plainUserText?.trim()?.takeIf { s -> s.isNotEmpty() }
            key == null
        }.thenBy(String.CASE_INSENSITIVE_ORDER) {
            it.title?.trim()?.takeIf { s -> s.isNotEmpty() }
                ?: it.plainUserText?.trim()?.takeIf { s -> s.isNotEmpty() }
                ?: ""
        }.thenByDescending { it.createdAt }
        SortOption.TITLE_DESC -> compareBy<JournalEntry> {
            val key = it.title?.trim()?.takeIf { s -> s.isNotEmpty() }
                ?: it.plainUserText?.trim()?.takeIf { s -> s.isNotEmpty() }
            key == null
        }.thenByDescending(String.CASE_INSENSITIVE_ORDER) {
            it.title?.trim()?.takeIf { s -> s.isNotEmpty() }
                ?: it.plainUserText?.trim()?.takeIf { s -> s.isNotEmpty() }
                ?: ""
        }.thenByDescending { it.createdAt }
        SortOption.MANUAL -> compareBy<JournalEntry> { it.manualOrder != null }
            .thenBy { it.manualOrder ?: 0L }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.id }
    }
    return entries.sortedWith(
        compareByDescending<JournalEntry> { it.isPinned }.then(baseComparator)
    )
}

internal fun buildSectionOrderMap(entries: List<JournalEntry>): Map<Long, Long> {
    val result = LinkedHashMap<Long, Long>(entries.size)
    entries.filter { it.isPinned }.forEachIndexed { index, entry ->
        result[entry.id] = index.toLong()
    }
    entries.filterNot { it.isPinned }.forEachIndexed { index, entry ->
        result[entry.id] = index.toLong()
    }
    return result
}
