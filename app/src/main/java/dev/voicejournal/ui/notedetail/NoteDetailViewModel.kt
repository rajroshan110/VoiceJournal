package dev.voicejournal.ui.notedetail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.audio.AudioFileRepair
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.AudioWaveformExtractor
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.AudioFormat
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.EntryImage
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.domain.usecase.DeleteEntryUseCase
import dev.voicejournal.domain.usecase.GetAllTagsUseCase
import dev.voicejournal.domain.usecase.GetEntryByIdUseCase
import dev.voicejournal.domain.usecase.SaveEntryUseCase
import dev.voicejournal.domain.usecase.GenerateTranscriptUseCase
import dev.voicejournal.transcription.AudioFileResolver
import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.engine.SttFailureGuidance
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import kotlinx.coroutines.CancellationException
import dev.voicejournal.ui.notedetail.components.MicFabState
import dev.voicejournal.ui.notedetail.editor.engine.RichTextState
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.serializer.RichTextHtmlSerializer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

data class TrackSelectionState(
    val isSelectionMode: Boolean = false,
    val selectedTrackIds: Set<String> = emptySet(),
    val selectedImagePaths: Set<String> = emptySet()
) {
    val totalSelectedCount: Int get() = selectedTrackIds.size + selectedImagePaths.size
}

data class NoteSnapshot(
    val titleText: String = "",
    val userHtml: String = "",
    val selectedMood: String = "😊",
    val attachedImages: List<String> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val audioTrackPaths: List<String> = emptyList()
)

data class DownloadedModelOption(
    val spec: SttModelSpec,
    val indicVariant: IndicConformerVariant? = null,
    val displayLabel: String,
    val isActive: Boolean
)

data class NoteDetailUiState(
    val entryId: Long = -1L,
    val entry: JournalEntry? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val micFabState: MicFabState = MicFabState.IDLE,
    val isRecording: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playingTrackId: String? = null,
    val currentPositionMs: Long = 0L,
    val trackSpeeds: Map<String, Float> = emptyMap(),
    val trackPositions: Map<String, Long> = emptyMap(),
    val trackDurations: Map<String, Long> = emptyMap(),
    val transcriptExpanded: Boolean = false,
    val expandedTrackId: String? = null,
    val titleText: String = "",
    val userText: String = "",
    val attachedImages: List<String> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val allAvailableTags: List<Tag> = emptyList(),
    val selectedMood: String = "😊",
    val audioFormat: AudioFormat = AudioFormat.WAV_16KHZ,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    val isMarkdownEnabled: Boolean = false,
    val isSpeechToTextEnabled: Boolean = true,
    val isFolderEnabled: Boolean = true,
    val isTopicsEnabled: Boolean = true,
    val isPeopleEnabled: Boolean = true,
    val isMoodEnabled: Boolean = true,
    val audioTracks: List<AudioTrack> = emptyList(),
    val isTranscribing: Boolean = false,
    val transcribingTrackId: String? = null,
    val showModelDownloadPromptTrack: AudioTrack? = null,
    val selectedModelSpec: SttModelSpec = SttModelSpec.PARAKEET_ULTRA,
    val downloadedModels: Set<SttModelSpec> = emptySet(),
    val targetDownloadModelSpec: SttModelSpec = SttModelSpec.PARAKEET_ULTRA,
    val selectedIndicVariant: IndicConformerVariant = IndicConformerVariant.HI,
    val downloadedIndicVariants: Set<IndicConformerVariant> = emptySet(),
    val targetDownloadIndicVariant: IndicConformerVariant? = null,
    val isModelDownloaded: Boolean = false,
    val modelDownloadProgress: Float? = null,
    val isDownloadingModel: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val isDraft: Boolean = false,
    val errorTitle: String? = null,
    val errorMessage: String? = null
) {
    fun speedForTrack(trackId: String): Float = trackSpeeds[trackId] ?: 1.0f

    fun displayPositionForTrack(trackId: String): Long =
        if (playingTrackId == trackId) currentPositionMs else (trackPositions[trackId] ?: 0L)

    fun effectiveDurationForTrack(track: AudioTrack): Long =
        trackDurations[track.id]?.takeIf { it > 0L } ?: track.durationMs
    /**
     * Lists all locally downloaded STT model options (and IndicConformer variants)
     * for quick switching from the NoteDetail long-press model picker.
     */
    fun availableDownloadedModelOptions(): List<DownloadedModelOption> {
        val options = mutableListOf<DownloadedModelOption>()
        SttModelSpec.entries.forEach { spec ->
            if (spec == SttModelSpec.INDIC_CONFORMER) {
                downloadedIndicVariants
                    .sortedBy { it.displayName }
                    .forEach { variant ->
                        options += DownloadedModelOption(
                            spec = SttModelSpec.INDIC_CONFORMER,
                            indicVariant = variant,
                            displayLabel = "IndicConformer · ${variant.displayName} (${variant.code})",
                            isActive = selectedModelSpec == SttModelSpec.INDIC_CONFORMER &&
                                selectedIndicVariant == variant
                        )
                    }
            } else if (spec in downloadedModels) {
                options += DownloadedModelOption(
                    spec = spec,
                    indicVariant = null,
                    displayLabel = spec.displayName,
                    isActive = selectedModelSpec == spec
                )
            }
        }
        return options
    }
}

@HiltViewModel
class NoteDetailViewModel internal constructor(
    @ApplicationContext private val context: Context,
    private val getEntryByIdUseCase: GetEntryByIdUseCase,
    private val saveEntryUseCase: SaveEntryUseCase,
    private val deleteEntryUseCase: DeleteEntryUseCase,
    private val getAllTagsUseCase: GetAllTagsUseCase,
    private val audioRecorderManager: AudioRecorderManager,
    private val audioPlayerManager: AudioPlayerManager,
    private val userPreferencesManager: UserPreferencesManager,
    private val speechToTextEngine: SpeechToTextEngine,
    private val generateTranscriptUseCase: GenerateTranscriptUseCase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val imageDecoder: ImageDecoder = AndroidImageDecoder
) : ViewModel() {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        getEntryByIdUseCase: GetEntryByIdUseCase,
        saveEntryUseCase: SaveEntryUseCase,
        deleteEntryUseCase: DeleteEntryUseCase,
        getAllTagsUseCase: GetAllTagsUseCase,
        audioRecorderManager: AudioRecorderManager,
        audioPlayerManager: AudioPlayerManager,
        userPreferencesManager: UserPreferencesManager,
        speechToTextEngine: SpeechToTextEngine,
        generateTranscriptUseCase: GenerateTranscriptUseCase
    ) : this(
        context = context,
        getEntryByIdUseCase = getEntryByIdUseCase,
        saveEntryUseCase = saveEntryUseCase,
        deleteEntryUseCase = deleteEntryUseCase,
        getAllTagsUseCase = getAllTagsUseCase,
        audioRecorderManager = audioRecorderManager,
        audioPlayerManager = audioPlayerManager,
        userPreferencesManager = userPreferencesManager,
        speechToTextEngine = speechToTextEngine,
        generateTranscriptUseCase = generateTranscriptUseCase,
        ioDispatcher = Dispatchers.IO
    )

    private val _uiState = MutableStateFlow(
        NoteDetailUiState(
            isFolderEnabled = userPreferencesManager.isFolderEnabledState.value,
            isTopicsEnabled = userPreferencesManager.isTopicsEnabledState.value,
            isPeopleEnabled = userPreferencesManager.isPeopleEnabledState.value,
            isMoodEnabled = userPreferencesManager.isMoodEnabledState.value
        )
    )
    val uiState: StateFlow<NoteDetailUiState> = _uiState.asStateFlow()

    private val _trackSelectionState = MutableStateFlow(TrackSelectionState())
    val trackSelectionState: StateFlow<TrackSelectionState> = _trackSelectionState.asStateFlow()

    val richTextState = RichTextState()

    private var pausedRecordingAccumulatedMs: Long = 0L
    private var initialSnapshot: NoteSnapshot = NoteSnapshot()

    private val pendingFileDeletions = mutableSetOf<String>()
    private val pendingFileAdditions = mutableSetOf<String>()
    @Volatile private var isSaving = false
    @Volatile private var isModelDownloadCancelled = false

    private var isInitialized = false
    private var loadedEntryId: Long? = null
    private var loadJob: Job? = null
    private var playbackPrepJob: Job? = null
    private var transcriptionJob: Job? = null
    private var activeTranscriptionSessionId: Long = 0L
    private var latestPartialTranscriptInSession: String? = null

    init {
        viewModelScope.launch {
            userPreferencesManager.timeFormat.collect { format ->
                _uiState.update { it.copy(timeFormat = format) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isMarkdownEnabled.collect { enabled ->
                _uiState.update { it.copy(isMarkdownEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isSpeechToTextEnabled.collect { enabled ->
                _uiState.update { it.copy(isSpeechToTextEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isFolderEnabled.collect { enabled ->
                _uiState.update { it.copy(isFolderEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isTopicsEnabled.collect { enabled ->
                _uiState.update { it.copy(isTopicsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isPeopleEnabled.collect { enabled ->
                _uiState.update { it.copy(isPeopleEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            userPreferencesManager.isMoodEnabled.collect { enabled ->
                _uiState.update { it.copy(isMoodEnabled = enabled) }
            }
        }
        // Observe SpeechToTextEngine selected model, downloaded models, and progress
        viewModelScope.launch {
            speechToTextEngine.selectedModel.collect { spec ->
                _uiState.update { state ->
                    state.copy(selectedModelSpec = spec)
                }
            }
        }
        viewModelScope.launch {
            speechToTextEngine.downloadedModels.collect { downloaded ->
                _uiState.update { state ->
                    state.copy(downloadedModels = downloaded)
                }
            }
        }
        viewModelScope.launch {
            generateTranscriptUseCase.selectedIndicVariant.collect { variant ->
                _uiState.update { state ->
                    state.copy(selectedIndicVariant = variant)
                }
            }
        }
        viewModelScope.launch {
            speechToTextEngine.downloadedIndicVariants.collect { variants ->
                _uiState.update { state ->
                    state.copy(downloadedIndicVariants = variants)
                }
            }
        }
        viewModelScope.launch {
            speechToTextEngine.isModelDownloaded.collect { downloaded ->
                _uiState.update { it.copy(isModelDownloaded = downloaded) }
            }
        }
        viewModelScope.launch {
            speechToTextEngine.downloadProgress.collect { progress ->
                _uiState.update { it.copy(modelDownloadProgress = progress) }
            }
        }
        // Observe all tags in database for suggestion bar
        viewModelScope.launch {
            getAllTagsUseCase().catch { }.collect { tags ->
                _uiState.update { it.copy(allAvailableTags = tags) }
            }
        }

        // Observe recorder state
        viewModelScope.launch {
            audioRecorderManager.state.collect { recState ->
                when (recState) {
                    is RecordingState.Recording -> {
                        _uiState.update { state ->
                            if (state.micFabState != MicFabState.IDLE) {
                                state.copy(
                                    isRecording = true,
                                    recordingDurationMs = recState.durationMs
                                )
                            } else {
                                state
                            }
                        }
                    }
                    is RecordingState.Stopped -> {
                        _uiState.update { it.copy(isRecording = false) }
                    }
                    is RecordingState.Error -> {
                        _uiState.update {
                            it.copy(
                                isRecording = false,
                                micFabState = MicFabState.IDLE
                            )
                        }
                    }
                    else -> {}
                }
            }
        }

        // Observe player state for live playback position & duration updates
        viewModelScope.launch {
            audioPlayerManager.playbackState.collect { playState ->
                when (playState) {
                    is PlayerState.Playing -> {
                        _uiState.update { state ->
                            val matchingTrack = findMatchingTrack(
                                playState.audioPath,
                                playState.entryId,
                                state.audioTracks,
                                state.playingTrackId
                            )
                            val isMatchingEntry = playState.entryId == state.entryId || matchingTrack != null
                            if (isMatchingEntry && matchingTrack != null) {
                                state.copy(
                                    isPlaying = true,
                                    playingTrackId = matchingTrack.id,
                                    currentPositionMs = playState.currentPosition,
                                    trackDurations = if (playState.totalDuration > 0L) {
                                        state.trackDurations + (matchingTrack.id to playState.totalDuration)
                                    } else {
                                        state.trackDurations
                                    }
                                )
                            } else {
                                state
                            }
                        }
                    }
                    is PlayerState.Paused -> {
                        _uiState.update { state ->
                            val matchingTrack = findMatchingTrack(
                                playState.audioPath,
                                playState.entryId,
                                state.audioTracks,
                                state.playingTrackId
                            )
                            val isMatchingEntry = playState.entryId == state.entryId || matchingTrack != null
                            if (isMatchingEntry && matchingTrack != null) {
                                state.copy(
                                    isPlaying = false,
                                    playingTrackId = matchingTrack.id,
                                    currentPositionMs = playState.currentPosition,
                                    trackPositions = state.trackPositions + (matchingTrack.id to playState.currentPosition),
                                    trackDurations = if (playState.totalDuration > 0L) {
                                        state.trackDurations + (matchingTrack.id to playState.totalDuration)
                                    } else {
                                        state.trackDurations
                                    }
                                )
                            } else {
                                state
                            }
                        }
                    }
                    is PlayerState.Ended -> {
                        _uiState.update {
                            val updatedPositions = if (it.playingTrackId != null) {
                                it.trackPositions - it.playingTrackId
                            } else {
                                it.trackPositions
                            }
                            it.copy(
                                isPlaying = false,
                                playingTrackId = null,
                                currentPositionMs = 0L,
                                trackPositions = updatedPositions
                            )
                        }
                    }
                    is PlayerState.Idle -> {
                        _uiState.update {
                            it.copy(
                                isPlaying = false,
                                playingTrackId = null,
                                currentPositionMs = 0L
                            )
                        }
                    }
                    is PlayerState.Error -> {
                        _uiState.update {
                            it.copy(
                                isPlaying = false,
                                playingTrackId = null,
                                currentPositionMs = 0L,
                                errorMessage = playState.message
                            )
                        }
                    }
                }
            }
        }

        // Automatically observe rich text document updates to track unsaved modifications immediately
        viewModelScope.launch {
            snapshotFlow { richTextState.document }
                .collect {
                    updateUnsavedChangesState()
                }
        }
    }

    private fun createCurrentSnapshot(): NoteSnapshot {
        val state = _uiState.value
        val html = RichTextHtmlSerializer.toHtml(richTextState.document)
        return NoteSnapshot(
            titleText = state.titleText,
            userHtml = html,
            selectedMood = state.selectedMood,
            attachedImages = state.attachedImages,
            tags = state.tags,
            audioTrackPaths = state.audioTracks.map { it.path }
        )
    }

    private fun updateUnsavedChangesState() {
        val current = createCurrentSnapshot()
        val isDirty = current != initialSnapshot || pendingFileDeletions.isNotEmpty() || pendingFileAdditions.isNotEmpty()
        if (_uiState.value.hasUnsavedChanges != isDirty) {
            _uiState.value = _uiState.value.copy(hasUnsavedChanges = isDirty)
        }
    }

    // --- Multi-Item (Audio & Images) Selection & Deletion Methods ---

    fun toggleTrackSelection(trackId: String) {
        val currentTracks = _trackSelectionState.value.selectedTrackIds
        val currentImages = _trackSelectionState.value.selectedImagePaths
        val newTracks = if (trackId in currentTracks) {
            currentTracks - trackId
        } else {
            currentTracks + trackId
        }

        val hasSelectedItems = newTracks.isNotEmpty() || currentImages.isNotEmpty()
        _trackSelectionState.value = _trackSelectionState.value.copy(
            isSelectionMode = hasSelectedItems,
            selectedTrackIds = newTracks
        )
    }

    fun toggleTrackSelectionMode(trackId: String) {
        val current = _trackSelectionState.value
        val totalCount = current.totalSelectedCount
        if (current.isSelectionMode && current.selectedTrackIds.contains(trackId) && totalCount == 1) {
            _trackSelectionState.value = TrackSelectionState(isSelectionMode = false, selectedTrackIds = emptySet(), selectedImagePaths = emptySet())
        } else {
            _trackSelectionState.value = _trackSelectionState.value.copy(
                isSelectionMode = true,
                selectedTrackIds = current.selectedTrackIds + trackId
            )
        }
    }

    fun toggleImageSelection(imagePath: String) {
        val currentTracks = _trackSelectionState.value.selectedTrackIds
        val currentImages = _trackSelectionState.value.selectedImagePaths
        val newImages = if (imagePath in currentImages) {
            currentImages - imagePath
        } else {
            currentImages + imagePath
        }

        val hasSelectedItems = currentTracks.isNotEmpty() || newImages.isNotEmpty()
        _trackSelectionState.value = _trackSelectionState.value.copy(
            isSelectionMode = hasSelectedItems,
            selectedImagePaths = newImages
        )
    }

    fun toggleImageSelectionMode(imagePath: String) {
        val current = _trackSelectionState.value
        val totalCount = current.totalSelectedCount
        if (current.isSelectionMode && current.selectedImagePaths.contains(imagePath) && totalCount == 1) {
            _trackSelectionState.value = TrackSelectionState(isSelectionMode = false, selectedTrackIds = emptySet(), selectedImagePaths = emptySet())
        } else {
            _trackSelectionState.value = _trackSelectionState.value.copy(
                isSelectionMode = true,
                selectedImagePaths = current.selectedImagePaths + imagePath
            )
        }
    }

    fun clearTrackSelection() {
        _trackSelectionState.value = TrackSelectionState(isSelectionMode = false, selectedTrackIds = emptySet(), selectedImagePaths = emptySet())
    }

    fun deleteSelectedAudioTracks() {
        deleteSelectedItems()
    }

    fun deleteSelectedItems() {
        val idsToDelete = _trackSelectionState.value.selectedTrackIds
        val imagesToDelete = _trackSelectionState.value.selectedImagePaths
        if (idsToDelete.isEmpty() && imagesToDelete.isEmpty()) return

        val tracksToDelete = _uiState.value.audioTracks.filter { it.id in idsToDelete }
        val remainingTracks = _uiState.value.audioTracks.filter { it.id !in idsToDelete }

        // Stop audio playback if deleting currently playing track
        if (_uiState.value.playingTrackId in idsToDelete) {
            audioPlayerManager.stop()
        }

        // 1. Stage audio track deletions
        val filesToDeleteNow = mutableListOf<String>()
        tracksToDelete.forEach { track ->
            if (track.path in pendingFileAdditions) {
                pendingFileAdditions.remove(track.path)
                filesToDeleteNow.add(track.path)
            } else {
                pendingFileDeletions.add(track.path)
            }
        }

        // 2. Stage image deletions
        val remainingImages = _uiState.value.attachedImages.filter { it !in imagesToDelete }
        imagesToDelete.forEach { imgPath ->
            if (imgPath in pendingFileAdditions) {
                pendingFileAdditions.remove(imgPath)
                filesToDeleteNow.add(imgPath)
            } else {
                pendingFileDeletions.add(imgPath)
            }
        }
        deletePhysicalFilesAsync(filesToDeleteNow)

        _uiState.value = _uiState.value.copy(
            audioTracks = remainingTracks,
            attachedImages = remainingImages,
            playingTrackId = if (_uiState.value.playingTrackId in idsToDelete) null else _uiState.value.playingTrackId,
            expandedTrackId = if (_uiState.value.expandedTrackId in idsToDelete) null else _uiState.value.expandedTrackId
        )
        clearTrackSelection()
        updateUnsavedChangesState()
    }

    fun resetNewEntryState(
        initialFolder: String? = null,
        initialTag: String? = null,
        initialTagType: String? = null
    ) {
        if (isInitialized) return
        isInitialized = true
        loadedEntryId = null

        audioPlayerManager.stop()
        viewModelScope.launch {
            audioRecorderManager.cancelRecording()
        }
        pausedRecordingAccumulatedMs = 0L
        pendingFileDeletions.clear()
        pendingFileAdditions.clear()
        clearTrackSelection()
        richTextState.setDocument(RichTextDocument.EMPTY)
        val initialTags = mutableListOf<Tag>()
        if (!initialFolder.isNullOrBlank()) {
            initialTags.add(Tag(name = initialFolder, type = TagType.FOLDER))
        }
        if (!initialTag.isNullOrBlank()) {
            val type = try {
                if (!initialTagType.isNullOrBlank()) TagType.valueOf(initialTagType) else TagType.TOPIC
            } catch (e: Exception) {
                TagType.TOPIC
            }
            initialTags.add(Tag(name = initialTag, type = type))
        }
        _uiState.update { current ->
            NoteDetailUiState(
                entryId = -1L,
                entry = null,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                micFabState = MicFabState.IDLE,
                isRecording = false,
                isPlaying = false,
                titleText = "",
                userText = "",
                attachedImages = emptyList(),
                tags = initialTags,
                allAvailableTags = current.allAvailableTags,
                timeFormat = current.timeFormat,
                isMarkdownEnabled = current.isMarkdownEnabled,
                isSpeechToTextEnabled = current.isSpeechToTextEnabled,
                isFolderEnabled = current.isFolderEnabled,
                isTopicsEnabled = current.isTopicsEnabled,
                isPeopleEnabled = current.isPeopleEnabled,
                isMoodEnabled = current.isMoodEnabled,
                audioTracks = emptyList(),
                trackPositions = emptyMap(),
                trackSpeeds = emptyMap(),
                selectedModelSpec = current.selectedModelSpec,
                downloadedModels = current.downloadedModels,
                targetDownloadModelSpec = current.targetDownloadModelSpec,
                selectedIndicVariant = current.selectedIndicVariant,
                downloadedIndicVariants = current.downloadedIndicVariants,
                targetDownloadIndicVariant = current.targetDownloadIndicVariant,
                isModelDownloaded = current.isModelDownloaded,
                modelDownloadProgress = current.modelDownloadProgress,
                isDownloadingModel = current.isDownloadingModel,
                hasUnsavedChanges = false
            )
        }
        initialSnapshot = createCurrentSnapshot()
    }

    private fun findMatchingTrack(
        path: String?,
        entryId: Long?,
        tracks: List<AudioTrack>,
        activeTrackId: String? = _uiState.value.playingTrackId
    ): AudioTrack? {
        if (tracks.isEmpty()) return null
        if (!path.isNullOrEmpty()) {
            val fileName = File(path).name
            val foundByPath = tracks.find {
                it.path == path || (it.path.isNotBlank() && File(it.path).name == fileName)
            }
            if (foundByPath != null) return foundByPath
        }
        if (activeTrackId != null) {
            val foundActive = tracks.find { it.id == activeTrackId }
            if (foundActive != null) return foundActive
        }
        return tracks.firstOrNull()
    }

    fun loadEntry(id: Long) {
        if (id <= 0) {
            resetNewEntryState()
            return
        }
        if (isInitialized && loadedEntryId == id) return
        isInitialized = true
        loadedEntryId = id
        _uiState.update { it.copy(trackPositions = emptyMap()) }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            getEntryByIdUseCase(id).collect { entry ->
                entry?.let { e ->
                    val tracks = e.allAudioTracks.take(3)
                    val currentPlayState = audioPlayerManager.playbackState.value
                    var activeTrackId: String? = null
                    var isPlaying = false
                    var currentPos = 0L

                    when (currentPlayState) {
                        is PlayerState.Playing -> {
                            if (currentPlayState.entryId == e.id || tracks.any { it.path == currentPlayState.audioPath }) {
                                val match = tracks.find { it.path == currentPlayState.audioPath } ?: tracks.firstOrNull()
                                activeTrackId = match?.id
                                isPlaying = true
                                currentPos = currentPlayState.currentPosition
                            }
                        }
                        is PlayerState.Paused -> {
                            if (currentPlayState.entryId == e.id || tracks.any { it.path == currentPlayState.audioPath }) {
                                val match = tracks.find { it.path == currentPlayState.audioPath } ?: tracks.firstOrNull()
                                activeTrackId = match?.id
                                isPlaying = false
                                currentPos = currentPlayState.currentPosition
                            }
                        }
                        else -> {}
                    }

                    val doc = RichTextHtmlSerializer.fromHtml(e.userText)
                    // Keep the current caret when refreshing the document. On the first
                    // screen load this is TextRange.Zero, so BasicTextField does not
                    // bring the document's end into view before the user's first tap.
                    richTextState.setDocument(doc, richTextState.selection)

                    pendingFileDeletions.clear()
                    pendingFileAdditions.clear()

                    _uiState.value = _uiState.value.copy(
                        entryId = e.id,
                        entry = e,
                        createdAt = e.createdAt,
                        updatedAt = e.updatedAt,
                        titleText = e.title ?: "",
                        userText = RichTextHtmlSerializer.toHtml(doc),
                        attachedImages = e.images.map { it.imagePath },
                        tags = e.tags,
                        selectedMood = e.moodEmoji ?: "😊",
                        audioFormat = e.audioFormat,
                        audioTracks = tracks,
                        playingTrackId = activeTrackId,
                        isPlaying = isPlaying,
                        currentPositionMs = currentPos,
                        hasUnsavedChanges = false,
                        isDraft = e.isDraft
                    )
                    extractMissingTrackWaveforms(tracks)
                    initialSnapshot = createCurrentSnapshot()
                    updateUnsavedChangesState()
                }
            }
        }
    }

    fun startRecordingTrack(onLimitReached: () -> Unit) {
        if (_uiState.value.audioTracks.size >= 3) {
            onLimitReached()
            return
        }
        clearTrackSelection()
        viewModelScope.launch {
            pausedRecordingAccumulatedMs = 0L
            val prefFormat = userPreferencesManager.audioFormat.first()
            audioRecorderManager.startRecording(prefFormat)
            _uiState.value = _uiState.value.copy(
                micFabState = MicFabState.RECORDING,
                isRecording = true,
                audioFormat = prefFormat,
                recordingDurationMs = 0L
            )
        }
    }

    fun pauseRecordingTrack() {
        if (_uiState.value.micFabState == MicFabState.RECORDING) {
            audioRecorderManager.pauseRecording()
            _uiState.value = _uiState.value.copy(micFabState = MicFabState.PAUSED)
        }
    }

    fun resumeRecordingTrack() {
        if (_uiState.value.micFabState == MicFabState.PAUSED) {
            audioRecorderManager.resumeRecording()
            _uiState.value = _uiState.value.copy(micFabState = MicFabState.RECORDING)
        }
    }

    fun saveCurrentRecordingTrack(onLimitReached: () -> Unit) {
        val currentTracks = _uiState.value.audioTracks
        if (currentTracks.size >= 3) {
            viewModelScope.launch {
                audioRecorderManager.cancelRecording()
                pausedRecordingAccumulatedMs = 0L
                _uiState.value = _uiState.value.copy(micFabState = MicFabState.IDLE, isRecording = false)
                onLimitReached()
            }
            return
        }

        viewModelScope.launch {
            val resultFile = audioRecorderManager.stopRecording()
            val totalDur = _uiState.value.recordingDurationMs
            pausedRecordingAccumulatedMs = 0L

            if (resultFile != null && resultFile.exists() && resultFile.length() > 0L) {
                val recordedWave = audioRecorderManager.consumeRecordedWaveform()
                val newTrack = AudioTrack(
                    path = resultFile.absolutePath,
                    durationMs = if (totalDur > 0) totalDur else 1000L,
                    rawWaveformAmplitudes = recordedWave
                )
                pendingFileAdditions.add(resultFile.absolutePath)
                val updatedTracks = (currentTracks + newTrack).take(3)
                _uiState.value = _uiState.value.copy(
                    audioTracks = updatedTracks,
                    micFabState = MicFabState.IDLE,
                    isRecording = false,
                    recordingDurationMs = 0L
                )
                updateUnsavedChangesState()
            } else {
                _uiState.value = _uiState.value.copy(
                    micFabState = MicFabState.IDLE,
                    isRecording = false,
                    recordingDurationMs = 0L
                )
            }
        }
    }

    fun discardRecordingAndReset() {
        viewModelScope.launch {
            audioRecorderManager.cancelRecording()
            pausedRecordingAccumulatedMs = 0L
            _uiState.value = _uiState.value.copy(
                micFabState = MicFabState.IDLE,
                isRecording = false,
                recordingDurationMs = 0L
            )
        }
    }

    fun togglePlaybackForTrack(track: AudioTrack) {
        val currentPlayState = audioPlayerManager.playbackState.value
        val isCurrentTrackActive = _uiState.value.playingTrackId == track.id

        if (isCurrentTrackActive) {
            when (currentPlayState) {
                is PlayerState.Playing -> {
                    playbackPrepJob?.cancel()
                    val pausedAt = _uiState.value.currentPositionMs
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            trackPositions = it.trackPositions + (track.id to pausedAt)
                        )
                    }
                    audioPlayerManager.pause()
                    return
                }
                is PlayerState.Paused -> {
                    playbackPrepJob?.cancel()
                    audioPlayerManager.setPlaybackSpeed(_uiState.value.speedForTrack(track.id))
                    audioPlayerManager.resume()
                    return
                }
                else -> {}
            }
        }

        // Snapshot previous active track's position before switching to another track
        val prevTrackId = _uiState.value.playingTrackId
        val prevPos = _uiState.value.currentPositionMs
        if (prevTrackId != null && prevTrackId != track.id && prevPos > 0L) {
            _uiState.update {
                it.copy(trackPositions = it.trackPositions + (prevTrackId to prevPos))
            }
        }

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
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        playingTrackId = null,
                        currentPositionMs = 0L,
                        errorMessage = "Audio track file unavailable"
                    )
                }
                return@launch
            }

            val startPosMs = _uiState.value.trackPositions[track.id] ?: 0L
            val trackSpeed = _uiState.value.speedForTrack(track.id)

            // Immediately set currentPositionMs and update playingTrackId so UI has zero stale state
            _uiState.update {
                it.copy(
                    playingTrackId = track.id,
                    currentPositionMs = startPosMs,
                    isPlaying = true
                )
            }
            audioPlayerManager.play(
                audioPath = resolvedPath,
                title = "Voice Note",
                entryId = _uiState.value.entryId,
                initialSeekMs = startPosMs,
                playbackSpeed = trackSpeed
            )
        }
    }

    fun onLeaveScreen() {
        playbackPrepJob?.cancel()
        audioPlayerManager.stop()
        _uiState.update {
            it.copy(
                isPlaying = false,
                playingTrackId = null,
                currentPositionMs = 0L,
                trackPositions = emptyMap()
            )
        }
        clearErrorMessage()
        // Discard any uncommitted temporary draft files created during unsaved session
        val filesToDelete = pendingFileAdditions.toList()
        pendingFileAdditions.clear()
        pendingFileDeletions.clear()
        deletePhysicalFilesAsync(filesToDelete)
    }

    fun seekTrackToFraction(track: AudioTrack, fraction: Float) {
        val total = _uiState.value.effectiveDurationForTrack(track).coerceAtLeast(1000L)
        val targetPos = (fraction.coerceIn(0f, 1f) * total).toLong()
        if (_uiState.value.playingTrackId == track.id) {
            audioPlayerManager.seekTo(targetPos)
            _uiState.update {
                it.copy(
                    currentPositionMs = targetPos,
                    trackPositions = it.trackPositions + (track.id to targetPos)
                )
            }
        } else {
            // Silent pre-seek on Note Detail: moves playhead without starting playback
            _uiState.update {
                it.copy(trackPositions = it.trackPositions + (track.id to targetPos))
            }
        }
    }

    fun skipTrackBackward(track: AudioTrack, offsetMs: Long = 5_000L) {
        if (_uiState.value.playingTrackId == track.id) {
            val playerTarget = audioPlayerManager.skipBackward(offsetMs)
            val updatedPos = playerTarget ?: (_uiState.value.currentPositionMs - offsetMs).coerceAtLeast(0L)
            _uiState.update {
                it.copy(
                    currentPositionMs = updatedPos,
                    trackPositions = it.trackPositions + (track.id to updatedPos)
                )
            }
        }
    }

    fun skipTrackForward(track: AudioTrack, offsetMs: Long = 5_000L) {
        if (_uiState.value.playingTrackId == track.id) {
            val maxDur = _uiState.value.effectiveDurationForTrack(track).coerceAtLeast(0L)
            val playerTarget = audioPlayerManager.skipForward(offsetMs, fallbackDurationMs = maxDur)
            val updatedPos = playerTarget ?: (_uiState.value.currentPositionMs + offsetMs).coerceAtMost(maxDur)
            _uiState.update {
                it.copy(
                    currentPositionMs = updatedPos,
                    trackPositions = it.trackPositions + (track.id to updatedPos)
                )
            }
        }
    }

    fun cyclePlaybackSpeed(track: AudioTrack) {
        val currentSpeed = _uiState.value.speedForTrack(track.id)
        val nextSpeed = when {
            currentSpeed < 1.1f -> 1.25f
            currentSpeed < 1.4f -> 1.5f
            currentSpeed < 1.65f -> 1.75f
            currentSpeed < 1.9f -> 2.0f
            else -> 1.0f
        }
        _uiState.update {
            it.copy(trackSpeeds = it.trackSpeeds + (track.id to nextSpeed))
        }
        if (_uiState.value.playingTrackId == track.id) {
            audioPlayerManager.setPlaybackSpeed(nextSpeed)
        }
    }

    private fun extractMissingTrackWaveforms(tracks: List<AudioTrack>) {
        val missing = tracks.filter { AudioWaveformExtractor.needsDynamicReextract(it.rawWaveformAmplitudes) && it.path.isNotBlank() }
        if (missing.isEmpty()) return
        viewModelScope.launch(ioDispatcher) {
            val extractedById = mutableMapOf<String, List<Byte>>()
            for (track in missing) {
                val amps = AudioWaveformExtractor.extract(track.path)
                if (amps.isNotEmpty()) {
                    extractedById[track.id] = amps
                }
            }
            if (extractedById.isNotEmpty()) {
                _uiState.update { state ->
                    val updated = state.audioTracks.map { t ->
                        val amps = extractedById[t.id]
                        if (amps != null && AudioWaveformExtractor.needsDynamicReextract(t.rawWaveformAmplitudes)) {
                            t.copy(rawWaveformAmplitudes = amps)
                        } else {
                            t
                        }
                    }
                    state.copy(audioTracks = updated)
                }
            }
        }
    }

    fun toggleAaTranscriptForTrack(track: AudioTrack) {
        if (_uiState.value.isTranscribing) return
        val isExpanded = _uiState.value.expandedTrackId == track.id
        if (isExpanded) {
            _uiState.value = _uiState.value.copy(expandedTrackId = null)
        } else {
            if (!track.transcript.isNullOrEmpty()) {
                _uiState.value = _uiState.value.copy(expandedTrackId = track.id)
            } else {
                val targetSpec = _uiState.value.selectedModelSpec
                val targetVariant = if (targetSpec == SttModelSpec.INDIC_CONFORMER) {
                    _uiState.value.selectedIndicVariant
                } else {
                    null
                }
                val isDownloaded = if (targetVariant != null) {
                    generateTranscriptUseCase.isIndicVariantDownloadedSync(targetVariant)
                } else {
                    generateTranscriptUseCase.isModelDownloadedSync(targetSpec)
                }
                _uiState.update { it.copy(isModelDownloaded = isDownloaded) }
                if (isDownloaded) {
                    startTranscriptionForTrack(track)
                } else {
                    _uiState.update {
                        it.copy(
                            showModelDownloadPromptTrack = track,
                            targetDownloadModelSpec = targetSpec,
                            targetDownloadIndicVariant = targetVariant
                        )
                    }
                }
            }
        }
    }

    fun confirmDownloadModel() {
        val state = _uiState.value
        val track = state.showModelDownloadPromptTrack ?: return
        val targetSpec = state.targetDownloadModelSpec
        val targetVariant = state.targetDownloadIndicVariant
        isModelDownloadCancelled = false
        _uiState.update { it.copy(isDownloadingModel = true) }
        viewModelScope.launch {
            val success = if (targetSpec == SttModelSpec.INDIC_CONFORMER && targetVariant != null) {
                generateTranscriptUseCase.ensureIndicVariantDownloaded(targetVariant)
            } else {
                generateTranscriptUseCase.ensureModelDownloaded(targetSpec)
            }
            val wasCancelled = isModelDownloadCancelled
            _uiState.update {
                it.copy(
                    showModelDownloadPromptTrack = null,
                    targetDownloadIndicVariant = null,
                    isModelDownloaded = success,
                    isDownloadingModel = false
                )
            }
            if (success) {
                startTranscriptionForTrack(track)
            } else if (!wasCancelled) {
                val modelLabel = if (targetSpec == SttModelSpec.INDIC_CONFORMER && targetVariant != null) {
                    "IndicConformer — ${targetVariant.displayName}"
                } else {
                    targetSpec.displayName
                }
                _uiState.update {
                    it.copy(
                        errorMessage = "Failed to download $modelLabel. Please check network connection."
                    )
                }
            }
        }
    }

    fun cancelModelDownload() {
        isModelDownloadCancelled = true
        speechToTextEngine.cancelDownload()
        _uiState.update {
            it.copy(
                showModelDownloadPromptTrack = null,
                modelDownloadProgress = null,
                isDownloadingModel = false
            )
        }
    }

    fun dismissModelDownloadPrompt() {
        if (_uiState.value.isDownloadingModel) return
        _uiState.update { it.copy(showModelDownloadPromptTrack = null) }
    }

    fun regenerateTranscriptForTrack(track: AudioTrack) {
        if (_uiState.value.isTranscribing) return
        val targetSpec = _uiState.value.selectedModelSpec
        val targetVariant = if (targetSpec == SttModelSpec.INDIC_CONFORMER) {
            _uiState.value.selectedIndicVariant
        } else {
            null
        }
        val isDownloaded = if (targetVariant != null) {
            generateTranscriptUseCase.isIndicVariantDownloadedSync(targetVariant)
        } else {
            generateTranscriptUseCase.isModelDownloadedSync(targetSpec)
        }
        _uiState.value = _uiState.value.copy(isModelDownloaded = isDownloaded)
        if (isDownloaded) {
            startTranscriptionForTrack(track)
        } else {
            _uiState.value = _uiState.value.copy(
                showModelDownloadPromptTrack = track,
                targetDownloadModelSpec = targetSpec,
                targetDownloadIndicVariant = targetVariant
            )
        }
    }

    fun switchModelAndTranscribeTrack(
        track: AudioTrack,
        spec: SttModelSpec,
        indicVariant: IndicConformerVariant? = null
    ) {
        if (_uiState.value.isTranscribing) return
        viewModelScope.launch {
            speechToTextEngine.selectModel(spec)
            if (spec == SttModelSpec.INDIC_CONFORMER && indicVariant != null) {
                speechToTextEngine.selectIndicVariant(indicVariant)
            }
            _uiState.update { state ->
                state.copy(
                    selectedModelSpec = spec,
                    selectedIndicVariant = indicVariant ?: state.selectedIndicVariant
                )
            }
            val isDownloaded = if (spec == SttModelSpec.INDIC_CONFORMER) {
                val targetVariant = indicVariant ?: _uiState.value.selectedIndicVariant
                generateTranscriptUseCase.isIndicVariantDownloadedSync(targetVariant)
            } else {
                generateTranscriptUseCase.isModelDownloadedSync(spec)
            }
            _uiState.update { it.copy(isModelDownloaded = isDownloaded) }
            if (isDownloaded) {
                startTranscriptionForTrack(track)
            } else {
                _uiState.update {
                    it.copy(
                        showModelDownloadPromptTrack = track,
                        targetDownloadModelSpec = spec,
                        targetDownloadIndicVariant = if (spec == SttModelSpec.INDIC_CONFORMER) {
                            indicVariant ?: _uiState.value.selectedIndicVariant
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.value = _uiState.value.copy(errorTitle = null, errorMessage = null)
    }

    private fun handleTrackTranscriptionFailure(trackId: String, throwable: Throwable) {
        val state = _uiState.value
        val updatedTracks = state.audioTracks.map { t ->
            if (t.id == trackId) t.copy(isTranscriptionFailed = true) else t
        }
        val activeVariant = if (state.selectedModelSpec == SttModelSpec.INDIC_CONFORMER) {
            state.selectedIndicVariant
        } else {
            null
        }
        val friendlyMessage = SttFailureGuidance.buildFailureMessage(
            spec = state.selectedModelSpec,
            indicVariant = activeVariant,
            cause = throwable
        )
        _uiState.value = state.copy(
            audioTracks = updatedTracks,
            isTranscribing = false,
            transcribingTrackId = null,
            errorTitle = "Transcription Failed",
            errorMessage = friendlyMessage
        )
    }

    fun cancelTranscriptionForTrack(trackId: String) {
        val state = _uiState.value
        if (!state.isTranscribing || state.transcribingTrackId != trackId) return

        val partialText = latestPartialTranscriptInSession?.trim()?.takeIf { it.isNotEmpty() }
        activeTranscriptionSessionId++
        latestPartialTranscriptInSession = null
        transcriptionJob?.cancel()
        transcriptionJob = null

        val activeModel = state.selectedModelSpec
        val activeVariant = if (activeModel == SttModelSpec.INDIC_CONFORMER) {
            state.selectedIndicVariant
        } else {
            null
        }
        val modelLabel = if (activeVariant != null) {
            "${activeModel.displayName} (${activeVariant.displayName})"
        } else {
            activeModel.displayName
        }
        val langCode = activeVariant?.code ?: if (activeModel == SttModelSpec.HINGLISH_SWIFT) "hi" else "auto"

        val updatedTracks = state.audioTracks.map { t ->
            if (t.id != trackId) {
                t
            } else if (partialText != null) {
                t.copy(
                    transcript = partialText,
                    transcriptCreatedAt = System.currentTimeMillis(),
                    transcriptModel = modelLabel,
                    transcriptLanguage = langCode,
                    transcriptVersion = activeModel.version,
                    isTranscriptionFailed = false
                )
            } else {
                t.copy(isTranscriptionFailed = false)
            }
        }
        val finalTrackTranscript = updatedTracks.firstOrNull { it.id == trackId }?.transcript
        _uiState.value = state.copy(
            audioTracks = updatedTracks,
            isTranscribing = false,
            transcribingTrackId = null,
            expandedTrackId = if (!finalTrackTranscript.isNullOrEmpty()) trackId else null
        )
        if (partialText != null) {
            updateUnsavedChangesState()
            if (_uiState.value.entryId > 0) {
                saveCurrentEntryStateSilently()
            }
        }
    }

    private fun startTranscriptionForTrack(track: AudioTrack) {
        val totalPipelineStart = System.currentTimeMillis()
        Log.i("SttProfile", "=== [Pipeline Profiler] Starting Transcription User Request ===")

        transcriptionJob?.cancel()
        val sessionId = ++activeTranscriptionSessionId
        latestPartialTranscriptInSession = null

        transcriptionJob = viewModelScope.launch {
            val initialTracks = _uiState.value.audioTracks.map { t ->
                if (t.id == track.id) t.copy(isTranscriptionFailed = false) else t
            }
            _uiState.value = _uiState.value.copy(
                isTranscribing = true,
                transcribingTrackId = track.id,
                expandedTrackId = track.id,
                audioTracks = initialTracks
            )

            try {
                val rawPath = track.path
                val resolvedFile = AudioFileResolver.resolveAudioFile(context, rawPath)

                if (resolvedFile == null || !resolvedFile.exists() || resolvedFile.length() == 0L) {
                    if (sessionId == activeTranscriptionSessionId) {
                        _uiState.value = _uiState.value.copy(
                            isTranscribing = false,
                            transcribingTrackId = null,
                            errorTitle = "Transcription Failed",
                            errorMessage = "Audio file could not be accessed or contains no data."
                        )
                    }
                    return@launch
                }

                val result = generateTranscriptUseCase(
                    audioFile = resolvedFile,
                    language = "auto",
                    onPartialResult = { liveText ->
                        if (sessionId != activeTranscriptionSessionId || _uiState.value.transcribingTrackId != track.id) {
                            return@generateTranscriptUseCase
                        }
                        latestPartialTranscriptInSession = liveText
                        val updatedTracks = _uiState.value.audioTracks.map { t ->
                            if (t.id == track.id) {
                                t.copy(transcript = liveText, isTranscriptionFailed = false)
                            } else t
                        }
                        _uiState.value = _uiState.value.copy(audioTracks = updatedTracks)
                    }
                )
                if (sessionId != activeTranscriptionSessionId) return@launch
                result.onSuccess { transcriptRes ->
                    latestPartialTranscriptInSession = null
                    val updatedTracks = _uiState.value.audioTracks.map { t ->
                        if (t.id == track.id) {
                            t.copy(
                                transcript = transcriptRes.text,
                                transcriptCreatedAt = transcriptRes.createdAt,
                                transcriptModel = transcriptRes.model,
                                transcriptLanguage = transcriptRes.language,
                                transcriptVersion = transcriptRes.version,
                                isTranscriptionFailed = false
                            )
                        } else t
                    }
                    _uiState.value = _uiState.value.copy(
                        audioTracks = updatedTracks,
                        isTranscribing = false,
                        transcribingTrackId = null,
                        expandedTrackId = track.id
                    )
                    updateUnsavedChangesState()

                    val totalPipelineTime = System.currentTimeMillis() - totalPipelineStart
                    Log.i("SttProfile", "=== [Pipeline Profiler] TOTAL PIPELINE ELAPSED TIME: ${totalPipelineTime}ms ===")

                    // Automatically persist transcript to database if entry exists
                    if (_uiState.value.entryId > 0) {
                        saveCurrentEntryStateSilently()
                    }
                }.onFailure { err ->
                    if (sessionId == activeTranscriptionSessionId) {
                        handleTrackTranscriptionFailure(track.id, err)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (sessionId == activeTranscriptionSessionId) {
                    handleTrackTranscriptionFailure(track.id, t)
                }
            }
        }
    }

    private fun saveCurrentEntryStateSilently() {
        val dbStart = System.currentTimeMillis()
        val state = _uiState.value
        if (state.entryId <= 0) return
        val primaryTrack = state.audioTracks.firstOrNull()
        val userTextToSave = RichTextHtmlSerializer.toHtml(richTextState.document)
        val entryToSave = JournalEntry(
            id = state.entryId,
            createdAt = state.createdAt,
            updatedAt = System.currentTimeMillis(),
            title = state.titleText.ifBlank { null },
            audioPath = primaryTrack?.path ?: "",
            audioFormat = state.audioFormat,
            duration = primaryTrack?.durationMs ?: 0L,
            transcript = primaryTrack?.transcript,
            transcriptCreatedAt = primaryTrack?.transcriptCreatedAt,
            transcriptModel = primaryTrack?.transcriptModel,
            transcriptLanguage = primaryTrack?.transcriptLanguage,
            transcriptVersion = primaryTrack?.transcriptVersion,
            userText = userTextToSave,
            moodEmoji = state.selectedMood,
            hasTranscript = !primaryTrack?.transcript.isNullOrEmpty(),
            tags = state.tags,
            images = state.attachedImages.mapIndexed { index, p ->
                EntryImage(entryId = state.entryId, imagePath = p, displayOrder = index)
            },
            audioTracks = state.audioTracks,
            isArchived = state.entry?.isArchived ?: false,
            isPinned = state.entry?.isPinned ?: false,
            deletedAt = state.entry?.deletedAt
        )
        viewModelScope.launch {
            saveEntryUseCase(entryToSave)
        }
    }

    fun setDateTime(createdAt: Long) {
        _uiState.value = _uiState.value.copy(createdAt = createdAt)
        updateUnsavedChangesState()
    }

    fun setTitleText(title: String) {
        _uiState.value = _uiState.value.copy(titleText = title)
        updateUnsavedChangesState()
    }

    fun setInputText(text: String) {
        if (richTextState.document.text != text) {
            richTextState.setDocument(richTextState.document.copy(text = text))
        }
        _uiState.value = _uiState.value.copy(userText = RichTextHtmlSerializer.toHtml(richTextState.document))
        updateUnsavedChangesState()
    }

    fun setMood(mood: String) {
        _uiState.value = _uiState.value.copy(selectedMood = mood)
        updateUnsavedChangesState()
    }

    fun setTags(newTags: List<Tag>) {
        _uiState.value = _uiState.value.copy(tags = newTags)
        updateUnsavedChangesState()
    }

    fun addAudioFile(uriString: String) {
        if (_uiState.value.audioTracks.size >= 3) return
        viewModelScope.launch {
            val destFile = saveAudioToInternalStorage(uriString)
            if (destFile != null && destFile.exists()) {
                val durMs = try {
                    val mmr = android.media.MediaMetadataRetriever()
                    mmr.setDataSource(destFile.absolutePath)
                    val durStr = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                    mmr.release()
                    durStr?.toLongOrNull() ?: 1000L
                } catch (e: Exception) {
                    1000L
                }

                val extractedAmps = AudioWaveformExtractor.extract(destFile.absolutePath)
                val newTrack = AudioTrack(
                    path = destFile.absolutePath,
                    durationMs = durMs,
                    rawWaveformAmplitudes = extractedAmps
                )
                pendingFileAdditions.add(destFile.absolutePath)
                val updatedTracks = (_uiState.value.audioTracks + newTrack).take(3)
                _uiState.value = _uiState.value.copy(audioTracks = updatedTracks)
                updateUnsavedChangesState()
            }
        }
    }

    private suspend fun saveAudioToInternalStorage(uriString: String): File? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val uri = android.net.Uri.parse(uriString)
                val destFile = dev.voicejournal.data.storage.MediaStorageManager.generateRecordingFile(context, ".m4a")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                destFile
            } catch (e: Exception) {
                null
            }
        }
    }

    fun addImage(uriString: String) {
        if (_uiState.value.attachedImages.size >= 4) return
        viewModelScope.launch {
            val permanentPath = withContext(ioDispatcher) {
                saveImageToInternalStorage(uriString)
            }
            if (permanentPath != null) {
                var added = false
                _uiState.update { state ->
                    if (state.attachedImages.size < 4 && permanentPath !in state.attachedImages) {
                        added = true
                        state.copy(attachedImages = state.attachedImages + permanentPath)
                    } else {
                        state
                    }
                }
                if (added) {
                    pendingFileAdditions.add(permanentPath)
                    updateUnsavedChangesState()
                } else {
                    deletePhysicalFilesAsync(listOf(permanentPath))
                }
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Failed to add image. The selected image could not be processed.")
                }
            }
        }
    }

    fun discardTempImageFile(path: String) {
        deletePhysicalFilesAsync(listOf(path))
    }

    private fun saveImageToInternalStorage(uriString: String): String? {
        val isInternal = MediaStorageManager.isInternalMedia(context, uriString)
        if (isInternal) {
            val existingFile = File(uriString)
            if (!existingFile.exists() || existingFile.length() == 0L) {
                if (existingFile.exists()) {
                    try { existingFile.delete() } catch (_: Exception) {}
                }
                return null
            }
        }

        val maxDim = 2048
        var decodedBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        var finalBitmap: Bitmap? = null
        var destFile: File? = null

        return try {
            val orientation = readExifOrientation(uriString)

            val boundsStream = openImageStream(uriString)
            if (boundsStream == null) {
                if (isInternal) {
                    try { File(uriString).delete() } catch (_: Exception) {}
                }
                return null
            }
            val (outWidth, outHeight) = boundsStream.use { stream ->
                imageDecoder.decodeBounds(stream)
            }
            if (outWidth <= 0 || outHeight <= 0) {
                if (isInternal) {
                    try { File(uriString).delete() } catch (_: Exception) {}
                }
                return null
            }

            if (isInternal && max(outWidth, outHeight) <= maxDim && !needsExifTransform(orientation)) {
                return uriString
            }

            var inSampleSize = 1
            val halfHeight = outHeight / 2
            val halfWidth = outWidth / 2
            while ((halfHeight / inSampleSize) >= maxDim || (halfWidth / inSampleSize) >= maxDim) {
                inSampleSize *= 2
            }

            decodedBitmap = openImageStream(uriString)?.use { stream ->
                imageDecoder.decodeSampled(stream, inSampleSize)
            }
            if (decodedBitmap == null) {
                if (isInternal) {
                    try { File(uriString).delete() } catch (_: Exception) {}
                }
                return null
            }

            val longestSide = max(decodedBitmap.width, decodedBitmap.height)
            scaledBitmap = if (longestSide > maxDim) {
                val scale = maxDim.toFloat() / longestSide.toFloat()
                val targetW = (decodedBitmap.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (decodedBitmap.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decodedBitmap, targetW, targetH, true)
            } else {
                decodedBitmap
            }
            if (scaledBitmap !== decodedBitmap) {
                decodedBitmap.recycle()
                decodedBitmap = null
            }

            finalBitmap = applyExifOrientation(scaledBitmap, orientation)
            if (finalBitmap !== scaledBitmap) {
                scaledBitmap = null
            }

            val outputFile = MediaStorageManager.generateImageFile(context, "jpg")
            destFile = outputFile
            outputFile.outputStream().use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)) {
                    outputFile.delete()
                    return null
                }
            }

            if (isInternal) {
                try { File(uriString).delete() } catch (_: Exception) {}
            }

            outputFile.absolutePath
        } catch (e: Exception) {
            runCatching { Log.e("NoteDetailViewModel", "Failed to process image: ${e.message}") }
            try { destFile?.delete() } catch (_: Exception) {}
            null
        } finally {
            try { finalBitmap?.recycle() } catch (_: Exception) {}
            try { scaledBitmap?.recycle() } catch (_: Exception) {}
            try { decodedBitmap?.recycle() } catch (_: Exception) {}
        }
    }

    private fun openImageStream(uriString: String): InputStream? {
        return imageDecoder.openStream(context, uriString)
    }

    private fun readExifOrientation(uriString: String): Int {
        return try {
            openImageStream(uriString)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun needsExifTransform(orientation: Int): Boolean {
        return orientation != ExifInterface.ORIENTATION_NORMAL &&
            orientation != ExifInterface.ORIENTATION_UNDEFINED
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    private fun deletePhysicalFilesAsync(paths: List<String>) {
        if (paths.isEmpty()) return
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            paths.forEach { deletePhysicalFileSync(it) }
        }
    }

    private fun deletePhysicalFileSync(path: String) {
        if (MediaStorageManager.isInternalMedia(context, path)) {
            val file = File(path)
            if (file.exists()) {
                try {
                    file.delete()
                } catch (_: Exception) {}
            }
        }
    }

    fun removeImage(uriString: String) {
        if (uriString in pendingFileAdditions) {
            pendingFileAdditions.remove(uriString)
            deletePhysicalFilesAsync(listOf(uriString))
        } else {
            pendingFileDeletions.add(uriString)
        }
        _uiState.update { state ->
            state.copy(attachedImages = state.attachedImages.filter { it != uriString })
        }
        updateUnsavedChangesState()
    }

    fun deleteSingleImage(uriString: String) {
        removeImage(uriString)
    }

    fun addTag(tag: Tag) {
        val current = _uiState.value.tags
        if (current.none { it.name.equals(tag.name, ignoreCase = true) }) {
            _uiState.value = _uiState.value.copy(tags = current + tag)
            updateUnsavedChangesState()
        }
    }

    fun removeTag(tag: Tag) {
        _uiState.value = _uiState.value.copy(
            tags = _uiState.value.tags.filter { it != tag }
        )
        updateUnsavedChangesState()
    }

    fun saveEntryWithFeedback(onFeedback: (String) -> Unit) {
        val state = _uiState.value
        viewModelScope.launch {
            var updatedTracks = state.audioTracks
            if (state.micFabState != MicFabState.IDLE) {
                val resultFile = audioRecorderManager.stopRecording()
                val totalDur = state.recordingDurationMs
                if (resultFile != null && resultFile.exists() && resultFile.length() > 0L && updatedTracks.size < 3) {
                    val recordedWave = audioRecorderManager.consumeRecordedWaveform()
                    val newTrack = AudioTrack(path = resultFile.absolutePath, durationMs = totalDur, rawWaveformAmplitudes = recordedWave)
                    pendingFileAdditions.add(resultFile.absolutePath)
                    updatedTracks = (updatedTracks + newTrack).take(3)
                }
            }

            val primaryTrack = updatedTracks.firstOrNull()
            val primaryAudioPath = primaryTrack?.path ?: ""
            val primaryDuration = primaryTrack?.durationMs ?: 0L

            val userTextToSave = RichTextHtmlSerializer.toHtml(richTextState.document)
            val plainText = RichTextHtmlSerializer.toPlainText(richTextState.document)

            val isEmpty = state.titleText.isBlank() && plainText.isBlank() && updatedTracks.isEmpty() && state.attachedImages.isEmpty()
            if (isEmpty) {
                onFeedback("Empty note!")
                return@launch
            }

            val entryToSave = JournalEntry(
                id = if (state.entryId > 0) state.entryId else 0L,
                createdAt = state.createdAt,
                updatedAt = System.currentTimeMillis(),
                title = state.titleText.ifBlank { null },
                audioPath = primaryAudioPath,
                audioFormat = state.audioFormat,
                duration = primaryDuration,
                transcript = primaryTrack?.transcript,
                transcriptCreatedAt = primaryTrack?.transcriptCreatedAt,
                transcriptModel = primaryTrack?.transcriptModel,
                transcriptLanguage = primaryTrack?.transcriptLanguage,
                transcriptVersion = primaryTrack?.transcriptVersion,
                userText = userTextToSave,
                moodEmoji = state.selectedMood,
                hasTranscript = !primaryTrack?.transcript.isNullOrEmpty(),
                tags = state.tags,
                images = state.attachedImages.mapIndexed { index, path ->
                    EntryImage(entryId = if (state.entryId > 0) state.entryId else 0L, imagePath = path, displayOrder = index)
                },
                audioTracks = updatedTracks,
                isArchived = state.entry?.isArchived ?: false,
                isDraft = false,
                isPinned = state.entry?.isPinned ?: false,
                deletedAt = state.entry?.deletedAt
            )

            val committedAdditions = pendingFileAdditions.toSet()
            pendingFileAdditions.clear()
            isSaving = true

            val savedId = saveEntryUseCase(entryToSave)
            audioPlayerManager.stop()

            val filesToDelete = pendingFileDeletions.toList()
            pendingFileDeletions.clear()
            withContext(ioDispatcher) {
                filesToDelete.forEach { deletePhysicalFileSync(it) }
            }

            val savedEntry = entryToSave.copy(id = savedId)

            _uiState.value = _uiState.value.copy(
                entryId = savedId,
                entry = savedEntry,
                audioTracks = updatedTracks,
                micFabState = MicFabState.IDLE,
                isRecording = false,
                hasUnsavedChanges = false,
                isDraft = false
            )
            initialSnapshot = createCurrentSnapshot()
            clearTrackSelection()
            isSaving = false
            onFeedback("Note saved")
        }
    }

    fun hasContentModifications(): Boolean {
        val state = _uiState.value
        val plainText = RichTextHtmlSerializer.toPlainText(richTextState.document)
        val initialText = state.entry?.plainUserText ?: ""
        val hasTextChanged = plainText.trim() != initialText.trim()
        val hasTitleChanged = state.titleText.trim() != (state.entry?.title ?: "").trim()
        val hasAudioChanged = state.audioTracks.size != (state.entry?.audioTracks?.size ?: 0)
        val hasImagesChanged = state.attachedImages.size != (state.entry?.images?.size ?: 0)

        val hasAnyContent = state.titleText.isNotBlank() || plainText.isNotBlank() || state.audioTracks.isNotEmpty() || state.attachedImages.isNotEmpty()

        return (hasTextChanged || hasTitleChanged || hasAudioChanged || hasImagesChanged) && hasAnyContent
    }

    fun saveDraftOnExit(onSuccess: () -> Unit) {
        if (isSaving) {
            onSuccess()
            return
        }
        if (!hasContentModifications()) {
            onSuccess()
            return
        }
        val state = _uiState.value
        
        viewModelScope.launch {
            var updatedTracks = state.audioTracks
            if (state.micFabState != MicFabState.IDLE) {
                val resultFile = audioRecorderManager.stopRecording()
                val totalDur = state.recordingDurationMs
                if (resultFile != null && resultFile.exists() && resultFile.length() > 0L && updatedTracks.size < 3) {
                    val recordedWave = audioRecorderManager.consumeRecordedWaveform()
                    val newTrack = AudioTrack(path = resultFile.absolutePath, durationMs = totalDur, rawWaveformAmplitudes = recordedWave)
                    pendingFileAdditions.add(resultFile.absolutePath)
                    updatedTracks = (updatedTracks + newTrack).take(3)
                }
            }

            val primaryTrack = updatedTracks.firstOrNull()
            val primaryAudioPath = primaryTrack?.path ?: ""
            val primaryDuration = primaryTrack?.durationMs ?: 0L
            val userTextToSave = RichTextHtmlSerializer.toHtml(richTextState.document)
    
            val entryToSave = JournalEntry(
                id = if (state.entryId > 0) state.entryId else 0L,
                createdAt = state.createdAt,
                updatedAt = System.currentTimeMillis(),
                title = state.titleText.ifBlank { null },
                audioPath = primaryAudioPath,
                audioFormat = state.audioFormat,
                duration = primaryDuration,
                transcript = primaryTrack?.transcript,
                transcriptCreatedAt = primaryTrack?.transcriptCreatedAt,
                transcriptModel = primaryTrack?.transcriptModel,
                transcriptLanguage = primaryTrack?.transcriptLanguage,
                transcriptVersion = primaryTrack?.transcriptVersion,
                userText = userTextToSave,
                moodEmoji = state.selectedMood,
                hasTranscript = !primaryTrack?.transcript.isNullOrEmpty(),
                tags = state.tags,
                images = state.attachedImages.mapIndexed { index, path ->
                    EntryImage(entryId = if (state.entryId > 0) state.entryId else 0L, imagePath = path, displayOrder = index)
                },
                audioTracks = updatedTracks,
                isArchived = false,
                isDraft = true,
                deletedAt = null
            )
    
            // Clear synchronously before coroutine to prevent onLeaveScreen race
            pendingFileAdditions.clear()

            val savedId = saveEntryUseCase(entryToSave)
            audioPlayerManager.stop()

            val filesToDelete = pendingFileDeletions.toList()
            pendingFileDeletions.clear()
            withContext(ioDispatcher) {
                filesToDelete.forEach { deletePhysicalFileSync(it) }
            }

            _uiState.value = _uiState.value.copy(entryId = savedId, isDraft = true, hasUnsavedChanges = false)
            onSuccess()
        }
    }

    fun deleteEntry(onSuccess: () -> Unit) {
        val id = _uiState.value.entryId
        viewModelScope.launch {
            if (id > 0) {
                deleteEntryUseCase(id)
            }
            onSuccess()
        }
    }

    fun isEntryEmpty(): Boolean {
        val state = _uiState.value
        val plainText = RichTextHtmlSerializer.toPlainText(richTextState.document)
        return state.titleText.isBlank() && plainText.isBlank() && state.audioTracks.isEmpty() && state.attachedImages.isEmpty()
    }

    fun archiveCurrentNote(onSuccess: () -> Unit) {
        if (isEntryEmpty() || _uiState.value.isDraft) return
        val state = _uiState.value

        // Clear synchronously before coroutine to prevent onLeaveScreen race
        pendingFileAdditions.clear()

        viewModelScope.launch {
            if (state.entryId > 0) {
                val existing = state.entry
                if (existing != null) {
                    saveEntryUseCase(existing.copy(isArchived = true, isPinned = false))
                }
            } else {
                var updatedTracks = state.audioTracks
                if (state.micFabState != MicFabState.IDLE) {
                    val resultFile = audioRecorderManager.stopRecording()
                    val totalDur = state.recordingDurationMs
                    if (resultFile != null && resultFile.exists() && resultFile.length() > 0L && updatedTracks.size < 3) {
                        val recordedWave = audioRecorderManager.consumeRecordedWaveform()
                        val newTrack = AudioTrack(path = resultFile.absolutePath, durationMs = totalDur, rawWaveformAmplitudes = recordedWave)
                        updatedTracks = (updatedTracks + newTrack).take(3)
                    }
                }

                val primaryTrack = updatedTracks.firstOrNull()
                val userTextToSave = RichTextHtmlSerializer.toHtml(richTextState.document)
                val entryToSave = JournalEntry(
                    id = 0L,
                    createdAt = state.createdAt,
                    updatedAt = System.currentTimeMillis(),
                    title = state.titleText.ifBlank { null },
                    audioPath = primaryTrack?.path ?: "",
                    audioFormat = state.audioFormat,
                    duration = primaryTrack?.durationMs ?: 0L,
                    transcript = primaryTrack?.transcript,
                    userText = userTextToSave,
                    moodEmoji = state.selectedMood,
                    hasTranscript = !primaryTrack?.transcript.isNullOrEmpty(),
                    tags = state.tags,
                    images = state.attachedImages.mapIndexed { index, path ->
                        EntryImage(entryId = 0L, imagePath = path, displayOrder = index)
                    },
                    audioTracks = updatedTracks,
                    isArchived = true
                )
                saveEntryUseCase(entryToSave)
            }
            val filesToDelete = pendingFileDeletions.toList()
            pendingFileDeletions.clear()
            withContext(ioDispatcher) {
                filesToDelete.forEach { deletePhysicalFileSync(it) }
            }
            onSuccess()
        }
    }
}
