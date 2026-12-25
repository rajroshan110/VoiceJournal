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
import dev.voicejournal.audio.ActiveRecordingMarker
import dev.voicejournal.audio.ActiveRecordingTracker
import dev.voicejournal.audio.AudioFileRepair
import dev.voicejournal.audio.AudioPlayerManager
import dev.voicejournal.audio.AudioRecorderManager
import dev.voicejournal.audio.AudioWaveformExtractor
import dev.voicejournal.audio.PlayerState
import dev.voicejournal.audio.RecordingState
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.media.VideoProcessResult
import dev.voicejournal.data.media.VideoProcessor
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
import androidx.compose.ui.text.TextRange
import dev.voicejournal.ui.notedetail.editor.engine.RichTextState
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.serializer.RichTextHtmlSerializer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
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
    val selectedTrackIds: Set<String> = emptySet()
) {
    val totalSelectedCount: Int get() = selectedTrackIds.size
}

enum class AutosaveStatus {
    IDLE,
    SAVING,
    SAVED,
    ERROR
}

data class RemovedMediaUndo(
    val tracks: List<AudioTrack> = emptyList(),
    val images: List<String> = emptyList(),
    val indexedImages: List<Pair<Int, String>> = emptyList(),
    val label: String = ""
)

data class NoteSnapshot(
    val titleText: String = "",
    val userHtml: String = "",
    val selectedMood: String = "😊",
    val attachedImages: List<String> = emptyList(),
    val attachedMediaItems: List<EntryImage> = emptyList(),
    val isProcessingVideo: Boolean = false,
    val videoProcessProgress: Float? = null,
    val videoProcessLabel: String? = null,
    val tags: List<Tag> = emptyList(),
    val audioTrackPaths: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val isDraft: Boolean = false,
    val isArchived: Boolean = false,
    val transcriptsByTrackId: Map<String, String?> = emptyMap()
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
    val attachedMediaItems: List<EntryImage> = emptyList(),
    val isProcessingVideo: Boolean = false,
    val videoProcessProgress: Float? = null,
    val videoProcessLabel: String? = null,
    val tags: List<Tag> = emptyList(),
    val allAvailableTags: List<Tag> = emptyList(),
    val selectedMood: String = "😊",
    val audioFormat: AudioFormat = AudioFormat.WAV_16KHZ,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    val isMarkdownEnabled: Boolean = false,
    val isSpeechToTextEnabled: Boolean = true,
    val isInternetAccessEnabled: Boolean = true,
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
    val isArchived: Boolean = false,
    val autosaveStatus: AutosaveStatus = AutosaveStatus.IDLE,
    val lastAutosavedAtMs: Long? = null,
    val lastRemovedMediaUndoLabel: String? = null,
    val lastRemovedMediaUndoId: Long = 0L,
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
    private var lastPersistedSnapshot: NoteSnapshot? = null
    private var entryUuid: String = UUID.randomUUID().toString()
    private var isCreatedInCurrentSession = false
    @Volatile private var isHydratingFromDb = false

    private val saveMutex = Mutex()
    private var autosaveJob: Job? = null
    private val persistenceScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val pendingFileDeletions = mutableSetOf<String>()
    private val pendingFileAdditions = mutableSetOf<String>()
    private val deferredFileDeletions = mutableSetOf<String>()
    private val imageUuidsByPath = mutableMapOf<String, String>()
    private val mediaMetaByPath = mutableMapOf<String, EntryImage>()
    private var lastRemovedMedia: RemovedMediaUndo? = null
    private val pendingVideoQueue = ArrayDeque<String>()
    private var videoProcessJob: Job? = null
    @Volatile private var isSaving = false
    @Volatile private var isDeletingEntry = false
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
            userPreferencesManager.isInternetAccessEnabled.collect { enabled ->
                _uiState.update { it.copy(isInternetAccessEnabled = enabled) }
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
                                    micFabState = if (recState.isPaused) MicFabState.PAUSED else MicFabState.RECORDING,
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

        // Observe recorder stop requests triggered from the foreground service notification
        viewModelScope.launch {
            audioRecorderManager.externalStopRequests.collect {
                if (_uiState.value.micFabState != MicFabState.IDLE) {
                    saveCurrentRecordingTrack {}
                }
            }
        }

        // Automatically observe rich text document updates to sync live UI state (for Share) and schedule autosave
        viewModelScope.launch {
            snapshotFlow { richTextState.document }
                .collect { doc ->
                    if (isHydratingFromDb || !isInitialized) return@collect
                    val html = RichTextHtmlSerializer.toHtml(doc)
                    _uiState.update { current ->
                        if (current.userText == html) current else current.copy(userText = html)
                    }
                    updateUnsavedChangesState()
                    if (createCurrentSnapshot() != lastPersistedSnapshot) {
                        scheduleDebouncedAutosave()
                    }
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
            audioTrackPaths = state.audioTracks.map { it.path },
            createdAt = state.createdAt,
            isDraft = state.isDraft,
            isArchived = state.isArchived,
            transcriptsByTrackId = state.audioTracks.associate { it.id to it.transcript }
        )
    }

    private fun updateUnsavedChangesState() {
        val current = createCurrentSnapshot()
        val isDirty = current != lastPersistedSnapshot
        if (_uiState.value.hasUnsavedChanges != isDirty) {
            _uiState.value = _uiState.value.copy(hasUnsavedChanges = isDirty)
        }
    }

    private fun scheduleDebouncedAutosave(delayMs: Long = AUTOSAVE_DEBOUNCE_MS) {
        if (isDeletingEntry || isHydratingFromDb) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(delayMs)
            persistCurrentEntry(forceUpdateTimestamp = false)
        }
    }

    fun flushAutosaveNow(onComplete: (() -> Unit)? = null) {
        if (isDeletingEntry || isHydratingFromDb) {
            onComplete?.invoke()
            return
        }
        autosaveJob?.cancel()
        autosaveJob = null
        persistenceScope.launch {
            persistCurrentEntry(forceUpdateTimestamp = false)
            onComplete?.invoke()
        }
    }

    private suspend fun persistCurrentEntry(forceUpdateTimestamp: Boolean = false): Long? {
        return withContext(NonCancellable) {
            saveMutex.withLock {
                if (isDeletingEntry) return@withLock null
                val state = _uiState.value
                val snapshot = createCurrentSnapshot()
                val plainText = RichTextHtmlSerializer.toPlainText(richTextState.document)
                val isEmpty = state.titleText.isBlank() &&
                    plainText.isBlank() &&
                    state.audioTracks.isEmpty() &&
                    state.attachedImages.isEmpty()

                if (state.entryId <= 0L && isEmpty) {
                    return@withLock null
                }
                if (!forceUpdateTimestamp && state.entryId > 0L && snapshot == lastPersistedSnapshot) {
                    return@withLock state.entryId
                }

                // If a note that already exists was completely cleared, avoid overwriting with empty
                // mid-edit; empty brand-new notes are cleaned up when leaving the screen.
                if (state.entryId > 0L && isEmpty) {
                    _uiState.update { it.copy(hasUnsavedChanges = false) }
                    return@withLock state.entryId
                }

                isSaving = true
                _uiState.update { it.copy(autosaveStatus = AutosaveStatus.SAVING) }

                val primaryTrack = state.audioTracks.firstOrNull()
                val updatedAt = System.currentTimeMillis()
                val entryToSave = JournalEntry(
                    id = if (state.entryId > 0L) state.entryId else 0L,
                    uuid = entryUuid,
                    createdAt = state.createdAt,
                    updatedAt = updatedAt,
                    title = state.titleText.ifBlank { null },
                    audioPath = primaryTrack?.path ?: "",
                    audioFormat = state.audioFormat,
                    duration = primaryTrack?.durationMs ?: 0L,
                    transcript = primaryTrack?.transcript,
                    transcriptCreatedAt = primaryTrack?.transcriptCreatedAt,
                    transcriptModel = primaryTrack?.transcriptModel,
                    transcriptLanguage = primaryTrack?.transcriptLanguage,
                    transcriptVersion = primaryTrack?.transcriptVersion,
                    userText = snapshot.userHtml,
                    moodEmoji = state.selectedMood,
                    hasTranscript = !primaryTrack?.transcript.isNullOrEmpty(),
                    tags = state.tags,
                    images = state.attachedImages.mapIndexed { index, path ->
                        val meta = mediaMetaByPath[path]
                        EntryImage(
                            entryId = if (state.entryId > 0L) state.entryId else 0L,
                            imagePath = path,
                            displayOrder = index,
                            uuid = imageUuidsByPath.getOrPut(path) { meta?.uuid ?: UUID.randomUUID().toString() },
                            mediaType = meta?.mediaType ?: if (MediaStorageManager.isVideoPath(path)) EntryImage.MEDIA_TYPE_VIDEO else EntryImage.MEDIA_TYPE_IMAGE,
                            durationMs = meta?.durationMs,
                            thumbnailPath = meta?.thumbnailPath
                        )
                    },
                    audioTracks = state.audioTracks,
                    isArchived = state.isArchived,
                    isDraft = state.isDraft,
                    isPinned = if (state.isArchived || state.isDraft) false else (state.entry?.isPinned ?: false),
                    manualOrder = if (state.isArchived || state.isDraft) null else state.entry?.manualOrder,
                    deletedAt = state.entry?.deletedAt
                )

                try {
                    val savedId = saveEntryUseCase(entryToSave)
                    val wasNew = state.entryId <= 0L
                    if (wasNew) {
                        isCreatedInCurrentSession = true
                        loadedEntryId = savedId
                        if (_uiState.value.micFabState != MicFabState.IDLE) {
                            ActiveRecordingTracker.read(context)?.let { marker ->
                                ActiveRecordingTracker.save(context, marker.copy(entryId = savedId, isNewEntry = false))
                            }
                        }
                    }
                    val committedAdditions = state.audioTracks.map { it.path }.toSet() + state.attachedImages.toSet()
                    pendingFileAdditions.removeAll(committedAdditions)
                    lastPersistedSnapshot = snapshot
                    val savedEntry = entryToSave.copy(id = savedId)
                    _uiState.update { current ->
                        current.copy(
                            entryId = savedId,
                            entry = savedEntry,
                            userText = snapshot.userHtml,
                            updatedAt = updatedAt,
                            hasUnsavedChanges = createCurrentSnapshot() != snapshot,
                            autosaveStatus = AutosaveStatus.SAVED,
                            lastAutosavedAtMs = updatedAt
                        )
                    }
                    savedId
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("NoteDetailViewModel", "Autosave failed: ${e.message}")
                    _uiState.update {
                        it.copy(
                            autosaveStatus = AutosaveStatus.ERROR,
                            errorTitle = "Auto-save failed",
                            errorMessage = "Could not save your changes right now. Please check available storage."
                        )
                    }
                    null
                } finally {
                    isSaving = false
                }
            }
        }
    }

    fun undo() {
        val snapshot = richTextState.undo() ?: return
        _uiState.update { it.copy(titleText = snapshot.title) }
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun redo() {
        val snapshot = richTextState.redo() ?: return
        _uiState.update { it.copy(titleText = snapshot.title) }
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    private fun buildMediaItemsForPaths(paths: List<String>): List<EntryImage> {
        val entryId = _uiState.value.entryId.coerceAtLeast(0L)
        return paths.mapIndexed { index, path ->
            val meta = mediaMetaByPath[path]
            EntryImage(
                entryId = entryId,
                imagePath = path,
                displayOrder = index,
                uuid = imageUuidsByPath.getOrPut(path) { meta?.uuid ?: UUID.randomUUID().toString() },
                mediaType = meta?.mediaType ?: if (MediaStorageManager.isVideoPath(path)) EntryImage.MEDIA_TYPE_VIDEO else EntryImage.MEDIA_TYPE_IMAGE,
                durationMs = meta?.durationMs,
                thumbnailPath = meta?.thumbnailPath
            )
        }
    }

    fun undoLastMediaRemoval() {
        val undo = lastRemovedMedia ?: return
        lastRemovedMedia = null
        val restoredThumbPaths = undo.images.mapNotNull { mediaMetaByPath[it]?.thumbnailPath }
        val restoredPaths = undo.tracks.map { it.path } + undo.images + restoredThumbPaths
        deferredFileDeletions.removeAll(restoredPaths.toSet())
        pendingFileDeletions.removeAll(restoredPaths.toSet())

        _uiState.update { state ->
            val mergedTracks = (state.audioTracks + undo.tracks.filter { r ->
                state.audioTracks.none { it.id == r.id || it.path == r.path }
            }).take(3)
            val restoredImages = if (undo.indexedImages.isNotEmpty()) {
                val mutable = state.attachedImages.toMutableList()
                undo.indexedImages
                    .sortedBy { it.first }
                    .forEach { (idx, path) ->
                        if (path !in mutable && mutable.size < MAX_ATTACHED_IMAGES) {
                            mutable.add(idx.coerceIn(0, mutable.size), path)
                        }
                    }
                mutable.take(MAX_ATTACHED_IMAGES)
            } else {
                (state.attachedImages + undo.images.filter { it !in state.attachedImages }).take(MAX_ATTACHED_IMAGES)
            }
            state.copy(
                audioTracks = mergedTracks,
                attachedImages = restoredImages,
                attachedMediaItems = buildMediaItemsForPaths(restoredImages),
                lastRemovedMediaUndoLabel = null
            )
        }
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun clearMediaUndoBanner() {
        if (_uiState.value.lastRemovedMediaUndoLabel != null) {
            _uiState.update { it.copy(lastRemovedMediaUndoLabel = null) }
        }
    }

    companion object {
        internal const val AUTOSAVE_DEBOUNCE_MS = 500L
        const val MAX_ATTACHED_IMAGES = 10
    }

    // --- Multi-Track Audio Selection & Deletion Methods ---

    fun toggleTrackSelection(trackId: String) {
        val currentTracks = _trackSelectionState.value.selectedTrackIds
        val newTracks = if (trackId in currentTracks) {
            currentTracks - trackId
        } else {
            currentTracks + trackId
        }

        _trackSelectionState.value = _trackSelectionState.value.copy(
            isSelectionMode = newTracks.isNotEmpty(),
            selectedTrackIds = newTracks
        )
    }

    fun toggleTrackSelectionMode(trackId: String) {
        val current = _trackSelectionState.value
        if (current.isSelectionMode && current.selectedTrackIds.contains(trackId) && current.totalSelectedCount == 1) {
            _trackSelectionState.value = TrackSelectionState()
        } else {
            _trackSelectionState.value = _trackSelectionState.value.copy(
                isSelectionMode = true,
                selectedTrackIds = current.selectedTrackIds + trackId
            )
        }
    }

    fun clearTrackSelection() {
        _trackSelectionState.value = TrackSelectionState()
    }

    fun deleteSelectedAudioTracks() {
        deleteSelectedItems()
    }

    fun deleteSelectedItems() {
        val idsToDelete = _trackSelectionState.value.selectedTrackIds
        if (idsToDelete.isEmpty()) return

        val tracksToDelete = _uiState.value.audioTracks.filter { it.id in idsToDelete }
        val remainingTracks = _uiState.value.audioTracks.filter { it.id !in idsToDelete }

        // Stop audio playback if deleting currently playing track
        if (_uiState.value.playingTrackId in idsToDelete) {
            audioPlayerManager.stop()
        }

        // Defer physical deletion until screen exit so the user can Undo immediately
        deferredFileDeletions.addAll(tracksToDelete.map { it.path })
        val undoLabel = if (tracksToDelete.size == 1) "Voice note removed" else "${tracksToDelete.size} voice notes removed"
        lastRemovedMedia = RemovedMediaUndo(
            tracks = tracksToDelete,
            label = undoLabel
        )

        _uiState.update { state ->
            state.copy(
                audioTracks = remainingTracks,
                playingTrackId = if (state.playingTrackId in idsToDelete) null else state.playingTrackId,
                expandedTrackId = if (state.expandedTrackId in idsToDelete) null else state.expandedTrackId,
                lastRemovedMediaUndoLabel = undoLabel,
                lastRemovedMediaUndoId = state.lastRemovedMediaUndoId + 1L
            )
        }
        clearTrackSelection()
        updateUnsavedChangesState()
        flushAutosaveNow()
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
        deferredFileDeletions.clear()
        imageUuidsByPath.clear()
        mediaMetaByPath.clear()
        lastRemovedMedia = null
        entryUuid = UUID.randomUUID().toString()
        isCreatedInCurrentSession = false
        clearTrackSelection()
        isHydratingFromDb = true
        richTextState.setTitleInternal("")
        richTextState.setDocument(RichTextDocument.EMPTY)
        isHydratingFromDb = false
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
                hasUnsavedChanges = false,
                isDraft = false,
                isArchived = false,
                autosaveStatus = AutosaveStatus.IDLE
            )
        }
        initialSnapshot = createCurrentSnapshot()
        lastPersistedSnapshot = initialSnapshot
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
            // One-shot initial load: prevents subsequent Room emissions triggered by our own
            // autosaves from clobbering active edits, cursor, IME composition, or Undo history.
            val entry = getEntryByIdUseCase(id).first()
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

                entryUuid = e.uuid.ifBlank { UUID.randomUUID().toString() }
                isCreatedInCurrentSession = false
                val doc = RichTextHtmlSerializer.fromHtml(e.userText)
                isHydratingFromDb = true
                richTextState.setTitleInternal(e.title ?: "")
                // Keep the caret at start on first load so BasicTextField does not
                // jump to the end or inherit a stale selection before the user's first tap.
                richTextState.setDocument(doc, TextRange.Zero)
                isHydratingFromDb = false

                pendingFileDeletions.clear()
                pendingFileAdditions.clear()
                deferredFileDeletions.clear()
                imageUuidsByPath.clear()
                mediaMetaByPath.clear()
                e.images.forEach { img ->
                    if (img.uuid.isNotBlank()) {
                        imageUuidsByPath[img.imagePath] = img.uuid
                    }
                    mediaMetaByPath[img.imagePath] = img
                }
                lastRemovedMedia = null

                _uiState.value = _uiState.value.copy(
                    entryId = e.id,
                    entry = e,
                    createdAt = e.createdAt,
                    updatedAt = e.updatedAt,
                    titleText = e.title ?: "",
                    userText = RichTextHtmlSerializer.toHtml(doc),
                    attachedImages = e.images.map { it.imagePath },
                    attachedMediaItems = e.images,
                    tags = e.tags,
                    selectedMood = e.moodEmoji ?: "😊",
                    audioFormat = e.audioFormat,
                    audioTracks = tracks,
                    playingTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    currentPositionMs = currentPos,
                    hasUnsavedChanges = false,
                    isDraft = e.isDraft,
                    isArchived = e.isArchived,
                    autosaveStatus = AutosaveStatus.SAVED,
                    lastAutosavedAtMs = e.updatedAt
                )
                extractMissingTrackWaveforms(tracks)
                initialSnapshot = createCurrentSnapshot()
                lastPersistedSnapshot = initialSnapshot
                updateUnsavedChangesState()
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
            val wavFile = audioRecorderManager.startRecording(prefFormat, entryId = _uiState.value.entryId)
            if (audioRecorderManager.state.value !is RecordingState.Error) {
                ActiveRecordingTracker.save(
                    context = context,
                    marker = ActiveRecordingMarker(
                        entryId = _uiState.value.entryId,
                        entryUuid = entryUuid,
                        wavFilePath = wavFile.absolutePath,
                        requestedFormat = prefFormat,
                        startedAtMs = System.currentTimeMillis(),
                        isNewEntry = _uiState.value.entryId <= 0L
                    )
                )
                _uiState.value = _uiState.value.copy(
                    micFabState = MicFabState.RECORDING,
                    isRecording = true,
                    audioFormat = prefFormat,
                    recordingDurationMs = 0L
                )
            } else {
                ActiveRecordingTracker.clear(context)
                _uiState.value = _uiState.value.copy(
                    micFabState = MicFabState.IDLE,
                    isRecording = false,
                    recordingDurationMs = 0L,
                    errorTitle = "Recording Error",
                    errorMessage = (audioRecorderManager.state.value as? RecordingState.Error)?.msg
                        ?: "Could not start recording."
                )
            }
        }
    }

    fun pauseRecordingTrack() {
        if (_uiState.value.micFabState == MicFabState.RECORDING) {
            audioRecorderManager.pauseRecording(entryId = _uiState.value.entryId)
            _uiState.value = _uiState.value.copy(micFabState = MicFabState.PAUSED)
        }
    }

    fun resumeRecordingTrack() {
        if (_uiState.value.micFabState == MicFabState.PAUSED) {
            audioRecorderManager.resumeRecording(entryId = _uiState.value.entryId)
            _uiState.value = _uiState.value.copy(micFabState = MicFabState.RECORDING)
        }
    }

    fun saveCurrentRecordingTrack(onLimitReached: () -> Unit) {
        val currentTracks = _uiState.value.audioTracks
        if (currentTracks.size >= 3) {
            viewModelScope.launch {
                audioRecorderManager.cancelRecording()
                ActiveRecordingTracker.clear(context)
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
                val updatedTracks = (currentTracks + newTrack).take(3)
                _uiState.value = _uiState.value.copy(
                    audioTracks = updatedTracks,
                    micFabState = MicFabState.IDLE,
                    isRecording = false,
                    recordingDurationMs = 0L
                )
                updateUnsavedChangesState()
                // Persist track into Room BEFORE clearing the recovery marker!
                val savedId = persistCurrentEntry(forceUpdateTimestamp = true)
                if (savedId != null) {
                    ActiveRecordingTracker.clear(context)
                }
            } else {
                ActiveRecordingTracker.clear(context)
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
            ActiveRecordingTracker.clear(context)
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

        // Cancel any pending debounce and flush latest state safely without deleting new media.
        // Never wipe pendingFileAdditions here (AppLock or OS unmount may trigger onDispose!).
        autosaveJob?.cancel()
        autosaveJob = null
        val filesStillReferenced = _uiState.value.audioTracks.map { it.path }.toSet() +
            _uiState.value.attachedImages.toSet() +
            _uiState.value.attachedMediaItems.mapNotNull { it.thumbnailPath }.toSet()
        val unreferencedDeferred = deferredFileDeletions.filter { it !in filesStillReferenced }
        deferredFileDeletions.clear()
        lastRemovedMedia = null

        val shouldDeleteEmptyNewNote = isCreatedInCurrentSession &&
            !isDeletingEntry &&
            _uiState.value.entryId > 0L &&
            isEntryEmpty()
        val emptyNewNoteId = if (shouldDeleteEmptyNewNote) _uiState.value.entryId else -1L

        persistenceScope.launch {
            if (emptyNewNoteId > 0L) {
                try {
                    deleteEntryUseCase(emptyNewNoteId)
                } catch (_: Exception) {}
            } else {
                persistCurrentEntry(forceUpdateTimestamp = false)
            }
            unreferencedDeferred.forEach { deletePhysicalFileSync(it) }
        }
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
            if (!_uiState.value.isInternetAccessEnabled) {
                userPreferencesManager.setInternetAccessEnabled(true)
                _uiState.update { it.copy(isInternetAccessEnabled = true) }
            }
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
        flushAutosaveNow()
    }

    fun setDateTime(createdAt: Long) {
        _uiState.value = _uiState.value.copy(createdAt = createdAt)
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun setTitleText(title: String) {
        richTextState.onTitleChange(title)
        _uiState.value = _uiState.value.copy(titleText = title)
        updateUnsavedChangesState()
        scheduleDebouncedAutosave()
    }

    fun setInputText(text: String) {
        if (richTextState.document.text != text) {
            richTextState.setDocument(richTextState.document.copy(text = text))
        }
        _uiState.value = _uiState.value.copy(userText = RichTextHtmlSerializer.toHtml(richTextState.document))
        updateUnsavedChangesState()
        scheduleDebouncedAutosave()
    }

    fun setMood(mood: String) {
        _uiState.value = _uiState.value.copy(selectedMood = mood)
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun setTags(newTags: List<Tag>) {
        _uiState.value = _uiState.value.copy(tags = newTags)
        updateUnsavedChangesState()
        flushAutosaveNow()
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
                val updatedTracks = (_uiState.value.audioTracks + newTrack).take(3)
                _uiState.value = _uiState.value.copy(audioTracks = updatedTracks)
                updateUnsavedChangesState()
                flushAutosaveNow()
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

    fun addMediaUri(uriString: String) {
        val mime = runCatching {
            if (uriString.startsWith("/")) {
                if (MediaStorageManager.isVideoPath(uriString)) "video/*" else "image/*"
            } else {
                context.contentResolver.getType(android.net.Uri.parse(uriString))
            }
        }.getOrNull()
        val isVideo = mime?.startsWith("video/", ignoreCase = true) == true ||
            MediaStorageManager.isVideoPath(uriString)
        if (isVideo) {
            addVideo(uriString)
        } else {
            addImage(uriString)
        }
    }

    fun addVideo(uriString: String) {
        val reservedCount = _uiState.value.attachedImages.size + pendingVideoQueue.size +
            if (videoProcessJob?.isActive == true) 1 else 0
        if (reservedCount >= MAX_ATTACHED_IMAGES) {
            if (MediaStorageManager.isInternalMedia(context, uriString)) {
                discardTempImageFile(uriString)
            }
            _uiState.update {
                it.copy(
                    errorTitle = "Media Limit Reached",
                    errorMessage = "Maximum $MAX_ATTACHED_IMAGES photos and videos per note."
                )
            }
            return
        }
        pendingVideoQueue.addLast(uriString)
        if (videoProcessJob?.isActive == true) {
            return
        }
        processNextQueuedVideo()
    }

    private fun processNextQueuedVideo() {
        val uriString = pendingVideoQueue.removeFirstOrNull() ?: run {
            _uiState.update {
                it.copy(
                    isProcessingVideo = false,
                    videoProcessProgress = null,
                    videoProcessLabel = null
                )
            }
            return
        }
        val isInternalTempSource = MediaStorageManager.isInternalMedia(context, uriString)
        val remainingAfterCurrent = pendingVideoQueue.size

        videoProcessJob = viewModelScope.launch {
            val baseLabel = if (remainingAfterCurrent > 0) {
                "Preparing video (${remainingAfterCurrent + 1} queued)…"
            } else {
                "Preparing video…"
            }
            _uiState.update {
                it.copy(
                    isProcessingVideo = true,
                    videoProcessProgress = null,
                    videoProcessLabel = baseLabel
                )
            }
            var finalVideoPath: String? = null
            try {
                when (
                    val result = VideoProcessor.processVideo(
                        context = context,
                        uriString = uriString,
                        onProgress = { label, progress ->
                            val queueSuffix = if (pendingVideoQueue.isNotEmpty()) {
                                " (${pendingVideoQueue.size} more queued)"
                            } else ""
                            _uiState.update {
                                it.copy(
                                    videoProcessLabel = label + queueSuffix,
                                    videoProcessProgress = progress
                                )
                            }
                        }
                    )
                ) {
                    is VideoProcessResult.Success -> {
                        finalVideoPath = result.videoPath
                        var added = false
                        val uuid = UUID.randomUUID().toString()
                        val item = EntryImage(
                            entryId = _uiState.value.entryId.coerceAtLeast(0L),
                            imagePath = result.videoPath,
                            displayOrder = _uiState.value.attachedImages.size,
                            uuid = uuid,
                            mediaType = EntryImage.MEDIA_TYPE_VIDEO,
                            durationMs = result.durationMs,
                            thumbnailPath = result.thumbnailPath
                        )
                        _uiState.update { state ->
                            if (state.attachedImages.size < MAX_ATTACHED_IMAGES && result.videoPath !in state.attachedImages) {
                                added = true
                                imageUuidsByPath[result.videoPath] = uuid
                                mediaMetaByPath[result.videoPath] = item
                                val nextPaths = state.attachedImages + result.videoPath
                                state.copy(
                                    attachedImages = nextPaths,
                                    attachedMediaItems = buildMediaItemsForPaths(nextPaths)
                                )
                            } else {
                                state
                            }
                        }
                        if (added) {
                            updateUnsavedChangesState()
                            flushAutosaveNow()
                        } else {
                            deletePhysicalFilesAsync(listOfNotNull(result.videoPath, result.thumbnailPath))
                        }
                    }
                    is VideoProcessResult.TooLong -> {
                        val formatted = VideoProcessor.formatDurationShort(result.durationMs)
                        _uiState.update {
                            it.copy(
                                errorTitle = "Video Too Long",
                                errorMessage = "This video is $formatted long. Maximum allowed length is 60 seconds."
                            )
                        }
                    }
                    is VideoProcessResult.InsufficientStorage -> {
                        _uiState.update {
                            it.copy(
                                errorTitle = "Not Enough Storage",
                                errorMessage = "Free up some storage space before adding this video."
                            )
                        }
                    }
                    is VideoProcessResult.Error -> {
                        _uiState.update {
                            it.copy(
                                errorTitle = "Video Error",
                                errorMessage = result.message
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                // Clean up internal camera temp file so it never leaks a duplicate copy in filesDir/videos/
                if (isInternalTempSource && uriString != finalVideoPath) {
                    discardTempImageFile(uriString)
                }
            }
            processNextQueuedVideo()
        }
    }

    fun cancelVideoProcessing() {
        val queuedInternal = pendingVideoQueue.filter { MediaStorageManager.isInternalMedia(context, it) }
        pendingVideoQueue.clear()
        if (queuedInternal.isNotEmpty()) {
            deletePhysicalFilesAsync(queuedInternal)
        }
        videoProcessJob?.cancel()
        videoProcessJob = null
        _uiState.update {
            it.copy(
                isProcessingVideo = false,
                videoProcessProgress = null,
                videoProcessLabel = null
            )
        }
    }

    fun pauseAudioForVideo() {
        if (_uiState.value.isPlaying || _uiState.value.playingTrackId != null) {
            audioPlayerManager.stop()
            _uiState.update { it.copy(isPlaying = false, playingTrackId = null) }
        }
    }

    fun addImage(uriString: String) {
        if (_uiState.value.attachedImages.size >= MAX_ATTACHED_IMAGES) return
        viewModelScope.launch {
            val permanentPath = withContext(ioDispatcher) {
                saveImageToInternalStorage(uriString)
            }
            if (permanentPath != null) {
                var added = false
                _uiState.update { state ->
                    if (state.attachedImages.size < MAX_ATTACHED_IMAGES && permanentPath !in state.attachedImages) {
                        added = true
                        val uuid = imageUuidsByPath.getOrPut(permanentPath) { UUID.randomUUID().toString() }
                        mediaMetaByPath[permanentPath] = EntryImage(
                            entryId = state.entryId.coerceAtLeast(0L),
                            imagePath = permanentPath,
                            displayOrder = state.attachedImages.size,
                            uuid = uuid,
                            mediaType = EntryImage.MEDIA_TYPE_IMAGE
                        )
                        val nextPaths = state.attachedImages + permanentPath
                        state.copy(
                            attachedImages = nextPaths,
                            attachedMediaItems = buildMediaItemsForPaths(nextPaths)
                        )
                    } else {
                        state
                    }
                }
                if (added) {
                    updateUnsavedChangesState()
                    flushAutosaveNow()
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
        val currentImages = _uiState.value.attachedImages
        val removedIndex = currentImages.indexOf(uriString)
        if (removedIndex == -1) return
        val removedMeta = mediaMetaByPath[uriString]
        val isVideo = removedMeta?.isVideo == true || MediaStorageManager.isVideoPath(uriString)
        val undoLabel = if (isVideo) "Video removed" else "Photo removed"
        deferredFileDeletions.add(uriString)
        removedMeta?.thumbnailPath?.let { if (it.isNotBlank()) deferredFileDeletions.add(it) }
        lastRemovedMedia = RemovedMediaUndo(
            images = listOf(uriString),
            indexedImages = listOf(removedIndex to uriString),
            label = undoLabel
        )
        _uiState.update { state ->
            val nextPaths = state.attachedImages.filter { it != uriString }
            state.copy(
                attachedImages = nextPaths,
                attachedMediaItems = buildMediaItemsForPaths(nextPaths),
                lastRemovedMediaUndoLabel = undoLabel,
                lastRemovedMediaUndoId = state.lastRemovedMediaUndoId + 1L
            )
        }
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun deleteSingleImage(uriString: String) {
        removeImage(uriString)
    }

    fun setCoverImage(imagePath: String) {
        val currentImages = _uiState.value.attachedImages
        val idx = currentImages.indexOf(imagePath)
        if (idx <= 0) return
        val reordered = currentImages.toMutableList().apply {
            removeAt(idx)
            add(0, imagePath)
        }
        _uiState.update { state ->
            state.copy(
                attachedImages = reordered,
                attachedMediaItems = buildMediaItemsForPaths(reordered)
            )
        }
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun addTag(tag: Tag) {
        val current = _uiState.value.tags
        if (current.none { it.name.equals(tag.name, ignoreCase = true) }) {
            _uiState.value = _uiState.value.copy(tags = current + tag)
            updateUnsavedChangesState()
            flushAutosaveNow()
        }
    }

    fun removeTag(tag: Tag) {
        _uiState.value = _uiState.value.copy(
            tags = _uiState.value.tags.filter { it != tag }
        )
        updateUnsavedChangesState()
        flushAutosaveNow()
    }

    fun toggleDraftStatus(onFeedback: (String) -> Unit) {
        if (isEntryEmpty()) {
            onFeedback("Cannot move an empty note to Drafts")
            return
        }
        val moveToDraft = !_uiState.value.isDraft
        _uiState.update {
            it.copy(
                isDraft = moveToDraft,
                isArchived = if (moveToDraft) false else it.isArchived
            )
        }
        updateUnsavedChangesState()
        viewModelScope.launch {
            val savedId = persistCurrentEntry(forceUpdateTimestamp = true)
            if (savedId != null) {
                onFeedback(if (moveToDraft) "Moved to Drafts" else "Published to Journal")
            }
        }
    }

    fun toggleArchiveStatus(onFeedback: (String) -> Unit) {
        if (isEntryEmpty()) {
            onFeedback("Cannot archive an empty note!")
            return
        }
        if (_uiState.value.isDraft) {
            onFeedback("Publish the draft before archiving")
            return
        }
        val moveToArchive = !_uiState.value.isArchived
        _uiState.update { it.copy(isArchived = moveToArchive) }
        updateUnsavedChangesState()
        viewModelScope.launch {
            val savedId = persistCurrentEntry(forceUpdateTimestamp = true)
            if (savedId != null) {
                onFeedback(if (moveToArchive) "Note archived" else "Note unarchived")
            }
        }
    }

    fun saveEntryWithFeedback(onFeedback: (String) -> Unit) {
        viewModelScope.launch {
            if (_uiState.value.micFabState != MicFabState.IDLE) {
                saveCurrentRecordingTrack {}
            }
            if (isEntryEmpty()) {
                onFeedback("Empty note!")
                return@launch
            }
            val savedId = persistCurrentEntry(forceUpdateTimestamp = false)
            if (savedId != null) {
                clearTrackSelection()
                onFeedback("Note saved")
            }
        }
    }

    fun hasContentModifications(): Boolean {
        val state = _uiState.value
        val plainText = RichTextHtmlSerializer.toPlainText(richTextState.document)
        val initialText = state.entry?.plainUserText ?: ""
        val hasTextChanged = plainText.trim() != initialText.trim()
        val hasTitleChanged = state.titleText.trim() != (state.entry?.title ?: "").trim()
        val hasAudioChanged = state.audioTracks.size != (state.entry?.audioTracks?.size ?: 0)
        val hasImagesChanged = state.attachedImages != (state.entry?.images?.map { it.imagePath } ?: emptyList<String>())

        val hasAnyContent = state.titleText.isNotBlank() || plainText.isNotBlank() || state.audioTracks.isNotEmpty() || state.attachedImages.isNotEmpty()

        return (hasTextChanged || hasTitleChanged || hasAudioChanged || hasImagesChanged) && hasAnyContent
    }

    fun saveDraftOnExit(onSuccess: () -> Unit) {
        if (isEntryEmpty()) {
            onSuccess()
            return
        }
        _uiState.update { it.copy(isDraft = true, isArchived = false) }
        viewModelScope.launch {
            persistCurrentEntry(forceUpdateTimestamp = true)
            onSuccess()
        }
    }

    fun deleteEntry(onSuccess: () -> Unit) {
        isDeletingEntry = true
        autosaveJob?.cancel()
        autosaveJob = null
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
        _uiState.update { it.copy(isArchived = true) }
        viewModelScope.launch {
            val savedId = persistCurrentEntry(forceUpdateTimestamp = true)
            if (savedId != null) {
                onSuccess()
            }
        }
    }
}
