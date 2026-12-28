package dev.voicejournal.ui.notedetail

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import android.content.res.Configuration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import dev.voicejournal.ui.notedetail.components.AddItemSheet
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.ui.util.findActivity
import dev.voicejournal.ui.designsystem.components.audio.UnifiedAudioPlayerBar
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import dev.voicejournal.ui.notedetail.components.TranscriptionButton
import dev.voicejournal.ui.notedetail.components.TranscriptSection
import dev.voicejournal.ui.notedetail.components.EditorToolbar
import dev.voicejournal.ui.media.MediaViewerDialog
import dev.voicejournal.ui.media.MediaViewerState
import dev.voicejournal.ui.media.toMediaAttachments
import dev.voicejournal.ui.notedetail.components.ImageMosaic
import dev.voicejournal.ui.notedetail.components.JournalTagsDialog
import dev.voicejournal.ui.notedetail.components.DateTimePicker
import dev.voicejournal.ui.notedetail.components.MicFabState
import dev.voicejournal.ui.notedetail.components.MicRecordingPill
import dev.voicejournal.ui.notedetail.components.NoteDetailHeader
import dev.voicejournal.ui.notedetail.components.UserTextInput
import dev.voicejournal.ui.designsystem.theme.AppTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.voicejournal.util.TimeFormatter
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NoteDetailScreen(
    navController: NavController,
    entryId: Long,
    initialFolder: String? = null,
    initialTag: String? = null,
    initialTagType: String? = null,
    viewModel: NoteDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val trackSelectionState by viewModel.trackSelectionState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showTagsDialog by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var datePickerTab by rememberSaveable { mutableIntStateOf(0) }
    var showAddItemSheet by rememberSaveable { mutableStateOf(false) }
    var showShareSheet by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteSelectedTracksDialog by rememberSaveable { mutableStateOf(false) }
    var showArchiveConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showDraftConfirmDialog by rememberSaveable { mutableStateOf(false) }

    var selectedMediaViewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val focusRequester = remember { FocusRequester() }
    var lastBackPressTime by rememberSaveable { mutableLongStateOf(0L) }
    var showDiscardRecordingConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var modelPickerTrackId by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    fun handleExit() {
        if (trackSelectionState.isSelectionMode) {
            viewModel.clearTrackSelection()
            return
        }
        if (uiState.micFabState != MicFabState.IDLE) {
            val now = System.currentTimeMillis()
            if (now - lastBackPressTime < 2000L) {
                viewModel.discardRecordingAndReset()
                navController.popBackStack()
            } else {
                lastBackPressTime = now
                Toast.makeText(context, "Recording in progress. Press back again to discard and exit.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        // Instant autosave: flush immediately and navigate back with zero confirmation dialog
        viewModel.flushAutosaveNow()
        navController.popBackStack()
    }

    BackHandler(enabled = true) {
        handleExit()
    }

    // Flush autosave on ON_PAUSE / ON_STOP (before app backgrounding, RAM kill, or AppLock engagement)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushAutosaveNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Show 5-second Undo Snackbar when removing an image or audio track under instant autosave
    // Suppress while MediaViewerDialog is open so it renders inside the viewer instead of behind the Dialog window.
    val mediaUndoLabel = uiState.lastRemovedMediaUndoLabel
    val mediaUndoId = uiState.lastRemovedMediaUndoId
    val isMediaViewerOpen = selectedMediaViewerIndex != null
    LaunchedEffect(mediaUndoLabel, mediaUndoId, isMediaViewerOpen) {
        if (!isMediaViewerOpen && !mediaUndoLabel.isNullOrBlank()) {
            val result = snackbarHostState.showSnackbar(
                message = mediaUndoLabel,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastMediaRemoval()
            } else {
                viewModel.clearMediaUndoBanner()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val activity = context.findActivity()
            if (activity?.isChangingConfigurations != true) {
                viewModel.onLeaveScreen()
            }
        }
    }

    LaunchedEffect(entryId, initialFolder, initialTag, initialTagType) {
        if (entryId > 0) {
            viewModel.loadEntry(entryId)
        } else {
            viewModel.resetNewEntryState(
                initialFolder = initialFolder,
                initialTag = initialTag,
                initialTagType = initialTagType
            )
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = NoteDetailViewModel.MAX_ATTACHED_IMAGES)
    ) { uris ->
        val remaining = (NoteDetailViewModel.MAX_ATTACHED_IMAGES - uiState.attachedImages.size).coerceAtLeast(0)
        uris.take(remaining).forEach { uri ->
            viewModel.addMediaUri(uri.toString())
        }
        if (uris.size > remaining) {
            Toast.makeText(
                context,
                "Added $remaining item(s). Maximum ${NoteDetailViewModel.MAX_ATTACHED_IMAGES} per note.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val singlePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            if (uiState.attachedImages.size < NoteDetailViewModel.MAX_ATTACHED_IMAGES) {
                viewModel.addMediaUri(it.toString())
            }
        }
    }

    var currentPhotoFile by rememberSaveable { mutableStateOf<File?>(null) }
    var currentVideoFile by rememberSaveable { mutableStateOf<File?>(null) }

    val videoCaptureContract = remember {
        object : ActivityResultContracts.CaptureVideo() {
            override fun createIntent(context: android.content.Context, input: android.net.Uri): android.content.Intent {
                return super.createIntent(context, input).apply {
                    putExtra(android.provider.MediaStore.EXTRA_DURATION_LIMIT, 60)
                    putExtra(android.provider.MediaStore.EXTRA_VIDEO_QUALITY, 1)
                }
            }
        }
    }

    val videoCaptureLauncher = rememberLauncherForActivityResult(
        contract = videoCaptureContract
    ) { success ->
        val file = currentVideoFile
        currentVideoFile = null
        if (file != null) {
            if (success) {
                viewModel.addVideo(file.absolutePath)
            } else {
                viewModel.discardTempImageFile(file.absolutePath)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = currentPhotoFile
        currentPhotoFile = null
        if (file != null) {
            if (success) {
                viewModel.addImage(file.absolutePath)
            } else {
                viewModel.discardTempImageFile(file.absolutePath)
            }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            if (uiState.audioTracks.size < 3) {
                viewModel.addAudioFile(it.toString())
            } else {
                Toast.makeText(context, "Maximum 3 audio tracks per note", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startRecordingTrack {
                Toast.makeText(context, "Maximum 3 audio tracks per note", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Microphone permission is required to record audio", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleStartRecordingPermission() {
        if (uiState.audioTracks.size >= 3) {
            Toast.makeText(context, "Maximum 3 audio tracks per note", Toast.LENGTH_SHORT).show()
            return
        }
        val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
            viewModel.startRecordingTrack {
                Toast.makeText(context, "Maximum 3 audio tracks per note", Toast.LENGTH_SHORT).show()
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val formattedDate = remember(uiState.createdAt) {
        TimeFormatter.formatHeaderDate(uiState.createdAt)
    }
    val formattedTime = remember(uiState.createdAt, uiState.timeFormat, context) {
        TimeFormatter.formatTime(uiState.createdAt, uiState.timeFormat, context)
    }

    val colors = AppTheme.colors

    val density = LocalDensity.current
    val currentImeBottom by rememberUpdatedState(WindowInsets.ime.getBottom(density))
    val noteEditorBringIntoViewSpec = remember(density) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float
            ): Float {
                // When keyboard is closed (not active), NEVER scroll the note container!
                // This completely prevents Bug 1: clicking the blank space / bottom margin from
                // prematurely sucking down the note to the top/bottom before the keyboard opens.
                val isKeyboardActive = currentImeBottom > 0
                if (!isKeyboardActive) {
                    return 0f
                }

                // If the item requesting to be brought into view is large (like the entire BasicTextField itself
                // on initial focus gain), NEVER scroll the container to its bottom or top!
                // Full containers should not jump the viewport; only targeted cursor rects should scroll.
                if (size > containerSize * 0.5f) {
                    return 0f
                }

                // Graceful breathing room (+1 line height above where mic/toolbar sits: 56dp mic + 8dp bottom padding + 24dp text line = 88dp):
                val gracefulBreathingPx = with(density) { 88.dp.toPx() }
                val targetBottom = containerSize - gracefulBreathingPx

                // 1. If cursor is ALREADY visible above the target bottom and below top, DO NOT JUMP:
                if (offset >= 0f && offset + size <= targetBottom) {
                    return 0f
                }

                // 2. Only if the cursor is obscured below the target bottom:
                if (offset + size > targetBottom) {
                    return (offset + size) - targetBottom
                }

                // 3. If cursor is above the visible viewport (e.g. typing or arrowing up):
                if (offset < 0f) {
                    return offset
                }

                return 0f
            }
        }
    }
    val scrollState = rememberScrollState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        topBar = {
            NoteDetailHeader(
                onClose = { handleExit() },
                onMoodSelect = { viewModel.setMood(it) },
                currentMood = uiState.selectedMood,
                onAddPhoto = { showAddItemSheet = true },
                createdAt = uiState.createdAt,
                updatedAt = uiState.updatedAt,
                canUndo = viewModel.richTextState.canUndo,
                canRedo = viewModel.richTextState.canRedo,
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                isDraft = uiState.isDraft,
                isArchived = uiState.isArchived,
                autosaveStatus = uiState.autosaveStatus,
                onToggleDraft = if (!viewModel.isEntryEmpty()) {
                    {
                        if (uiState.isDraft) {
                            viewModel.toggleDraftStatus { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            showDraftConfirmDialog = true
                        }
                    }
                } else null,
                onArchiveClick = if (!viewModel.isEntryEmpty() && !uiState.isDraft) {
                    {
                        if (uiState.isArchived) {
                            viewModel.toggleArchiveStatus { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            showArchiveConfirmDialog = true
                        }
                    }
                } else null,
                onShareNote = if (!viewModel.isEntryEmpty()) { { showShareSheet = true } } else null,
                onDeleteNote = if (uiState.entryId > 0 && !viewModel.isEntryEmpty()) { { showDeleteConfirmDialog = true } } else null,
                isSelectionMode = trackSelectionState.isSelectionMode,
                selectedCount = trackSelectionState.totalSelectedCount,
                onClearSelection = { viewModel.clearTrackSelection() },
                onDeleteSelectedTracks = { showDeleteSelectedTracksDialog = true },
                timeFormat = uiState.timeFormat,
                isMoodEnabled = uiState.isMoodEnabled
            )
        },
        bottomBar = {
            if (uiState.isMarkdownEnabled) {
                EditorToolbar(
                    richTextState = viewModel.richTextState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isLandscape) Modifier else Modifier.imePadding())
                )
            }
        },
        floatingActionButton = {
            MicRecordingPill(
                state = uiState.micFabState,
                durationMs = uiState.recordingDurationMs,
                onStartRecording = { handleStartRecordingPermission() },
                onPauseRecording = { viewModel.pauseRecordingTrack() },
                onResumeRecording = { viewModel.resumeRecordingTrack() },
                onSaveTrack = {
                    viewModel.saveCurrentRecordingTrack {
                        Toast.makeText(context, "Maximum 3 audio tracks per note", Toast.LENGTH_SHORT).show()
                    }
                },
                onCancelRecording = {
                    if (uiState.micFabState == MicFabState.RECORDING) {
                        viewModel.pauseRecordingTrack()
                    }
                    showDiscardRecordingConfirmDialog = true
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(paddingValues)
                .then(if (uiState.isMarkdownEnabled) Modifier else Modifier.imePadding())
        ) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides noteEditorBringIntoViewSpec) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .verticalScroll(scrollState)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                // Video Processing / Optimization Banner
            if (uiState.isProcessingVideo) {
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(Radius.RadiusMd),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceMd),
                        verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val pctText = uiState.videoProcessProgress?.let { " ${(it * 100).toInt()}%" } ?: ""
                            Text(
                                text = (uiState.videoProcessLabel ?: "Optimizing video…") + pctText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            TextButton(onClick = { viewModel.cancelVideoProcessing() }) {
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.primary
                                )
                            }
                        }
                        val progress = uiState.videoProcessProgress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary
                            )
                        }
                    }
                }
            }

                // Photo & Video Mosaic Section
            if (uiState.attachedImages.isNotEmpty()) {
                ImageMosaic(
                    images = uiState.attachedImages,
                    mediaItems = uiState.attachedMediaItems,
                    enabled = !trackSelectionState.isSelectionMode,
                    onImageClick = { idx ->
                        if (!trackSelectionState.isSelectionMode && idx in uiState.attachedImages.indices) {
                            selectedMediaViewerIndex = idx
                        }
                    }
                )
            }

            // Title Field
            OutlinedTextField(
                value = uiState.titleText,
                onValueChange = { viewModel.setTitleText(it) },
                placeholder = {
                    Text(
                        "Add title",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    color = colors.textPrimary
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )

            // Date, Time & Tag Control FlowRow
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                val pillShape = RoundedCornerShape(Radius.RadiusPill)
                Surface(
                    color = colors.surfaceVariant,
                    shape = pillShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(pillShape)
                        .clickable {
                            datePickerTab = 0
                            showDatePicker = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.SpaceMd, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(IconSize.IconXs)
                        )
                        Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                        Text(
                            text = formattedDate,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    color = colors.surfaceVariant,
                    shape = pillShape,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clip(pillShape)
                        .clickable {
                            datePickerTab = 1
                            showDatePicker = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.SpaceMd, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(IconSize.IconXs)
                        )
                        Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                        Text(
                            text = formattedTime,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                val hasAnyTagsEnabled = uiState.isFolderEnabled || uiState.isTopicsEnabled || uiState.isPeopleEnabled
                if (hasAnyTagsEnabled) {
                    val visibleTags = remember(uiState.tags, uiState.isFolderEnabled, uiState.isTopicsEnabled, uiState.isPeopleEnabled, uiState.isMoodEnabled) {
                        uiState.tags.filter { tag ->
                            when (tag.type) {
                                TagType.TOPIC -> uiState.isTopicsEnabled
                                TagType.PERSON -> uiState.isPeopleEnabled
                                TagType.FOLDER -> uiState.isFolderEnabled
                                TagType.MOOD -> uiState.isMoodEnabled
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .physicalMinTouchTarget()
                            .clip(pillShape)
                            .clickable { showTagsDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = if (visibleTags.isNotEmpty()) colors.primaryContainer else colors.surfaceVariant,
                            shape = pillShape,
                            modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.SpaceMd, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🏷️ ", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = if (visibleTags.isNotEmpty()) "Tags (${visibleTags.size})" else "Tags",
                                    color = if (visibleTags.isNotEmpty()) colors.primary else colors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Multi-Track Audio Players with Long-Press & Selection State (Max 3 tracks)
            if (uiState.audioTracks.isNotEmpty()) {
                uiState.audioTracks.forEachIndexed { index, track ->
                    val isTrackSelected = track.id in trackSelectionState.selectedTrackIds
                    val isTrackActive = uiState.playingTrackId == track.id
                    val isPlayingThisTrack = isTrackActive && uiState.isPlaying
                    val isExpanded = uiState.expandedTrackId == track.id
                    val isTrackTranscribing = uiState.isTranscribing && uiState.transcribingTrackId == track.id

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isTrackSelected) colors.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                            .border(
                                width = if (isTrackSelected) 2.dp else 0.dp,
                                color = if (isTrackSelected) colors.primary else Color.Transparent,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (trackSelectionState.isSelectionMode) {
                                        viewModel.toggleTrackSelection(track.id)
                                    }
                                },
                                onLongClick = {
                                    viewModel.toggleTrackSelectionMode(track.id)
                                }
                            )
                            .padding(4.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Track label row ("Voice Note" / "Track N" + selection checkmark)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (uiState.audioTracks.size > 1) "Track ${index + 1}" else "Voice Note",
                                    color = if (isTrackSelected) colors.primary else colors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                if (isTrackSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .background(colors.primary, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            // Progressive Disclosure Player: [UnifiedAudioPlayerBar(compact = false) with trailing [Aa]]
                            UnifiedAudioPlayerBar(
                                isPlaying = isPlayingThisTrack,
                                isBuffering = false,
                                isAudioError = isTrackActive && !uiState.errorMessage.isNullOrBlank(),
                                isActive = isTrackActive,
                                currentPositionMs = uiState.displayPositionForTrack(track.id),
                                durationMs = uiState.effectiveDurationForTrack(track),
                                waveformAmplitudes = track.waveformAmplitudes,
                                onPlayPauseClick = {
                                    if (trackSelectionState.isSelectionMode) {
                                        viewModel.toggleTrackSelection(track.id)
                                    } else {
                                        viewModel.togglePlaybackForTrack(track)
                                    }
                                },
                                onSeekFraction = { frac ->
                                    if (trackSelectionState.isSelectionMode) {
                                        viewModel.toggleTrackSelection(track.id)
                                    } else {
                                        viewModel.seekTrackToFraction(track, frac)
                                    }
                                },
                                compact = false,
                                playbackSpeed = uiState.speedForTrack(track.id),
                                onCycleSpeed = { viewModel.cyclePlaybackSpeed(track) },
                                onSkipBackward = { viewModel.skipTrackBackward(track) },
                                onSkipForward = { viewModel.skipTrackForward(track) },
                                trackKey = track.id,
                                modifier = Modifier.fillMaxWidth(),
                                trailingContent = if (uiState.isSpeechToTextEnabled) {
                                    {
                                        Box {
                                            TranscriptionButton(
                                                isTranscribing = isTrackTranscribing,
                                                onClick = {
                                                    if (trackSelectionState.isSelectionMode) {
                                                        viewModel.toggleTrackSelection(track.id)
                                                    } else {
                                                        viewModel.toggleAaTranscriptForTrack(track)
                                                    }
                                                },
                                                onLongClick = {
                                                    if (!trackSelectionState.isSelectionMode && !uiState.isTranscribing) {
                                                        modelPickerTrackId = track.id
                                                    }
                                                }
                                            )

                                            DropdownMenu(
                                                expanded = modelPickerTrackId == track.id && !uiState.isTranscribing,
                                                onDismissRequest = { modelPickerTrackId = null },
                                                containerColor = colors.surface,
                                                shape = RoundedCornerShape(Radius.RadiusMd)
                                            ) {
                                                Text(
                                                    text = "Transcribe with",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.textSecondary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                                )
                                                HorizontalDivider(color = colors.border)

                                                val options = uiState.availableDownloadedModelOptions()
                                                if (options.isEmpty()) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = "No offline models downloaded",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = colors.textSecondary
                                                            )
                                                        },
                                                        onClick = {},
                                                        enabled = false
                                                    )
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = "Download ${uiState.selectedModelSpec.displayName}",
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                color = colors.primary,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        },
                                                        onClick = {
                                                            modelPickerTrackId = null
                                                            viewModel.toggleAaTranscriptForTrack(track)
                                                        }
                                                    )
                                                } else {
                                                    options.forEach { option ->
                                                        DropdownMenuItem(
                                                            text = {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                ) {
                                                                    Text(
                                                                        text = option.displayLabel,
                                                                        style = MaterialTheme.typography.bodyMedium,
                                                                        color = if (option.isActive) colors.primary else colors.textPrimary,
                                                                        fontWeight = if (option.isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                                        modifier = Modifier.weight(1f, fill = false)
                                                                    )
                                                                    if (option.isActive) {
                                                                        Surface(
                                                                            color = colors.primary.copy(alpha = 0.16f),
                                                                            shape = RoundedCornerShape(Radius.RadiusPill)
                                                                        ) {
                                                                            Text(
                                                                                text = "Active",
                                                                                style = MaterialTheme.typography.labelSmall,
                                                                                color = colors.primary,
                                                                                fontWeight = FontWeight.SemiBold,
                                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            trailingIcon = if (option.isActive) {
                                                                {
                                                                    Icon(
                                                                        imageVector = Icons.Default.Check,
                                                                        contentDescription = "Active",
                                                                        tint = colors.primary,
                                                                        modifier = Modifier.size(18.dp)
                                                                    )
                                                                }
                                                            } else null,
                                                            onClick = {
                                                                modelPickerTrackId = null
                                                                viewModel.switchModelAndTranscribeTrack(
                                                                    track = track,
                                                                    spec = option.spec,
                                                                    indicVariant = option.indicVariant
                                                                )
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else null
                            )

                            // Expandable transcript panel (below the player row)
                            TranscriptSection(
                                transcript = track.transcript,
                                isExpanded = isExpanded,
                                isTranscribing = isTrackTranscribing,
                                isTranscriptionFailed = track.isTranscriptionFailed,
                                onRegenerateClick = {
                                    if (trackSelectionState.isSelectionMode) {
                                        viewModel.toggleTrackSelection(track.id)
                                    } else {
                                        viewModel.regenerateTranscriptForTrack(track)
                                    }
                                },
                                onCancelClick = if (isTrackTranscribing) {
                                    {
                                        if (trackSelectionState.isSelectionMode) {
                                            viewModel.toggleTrackSelection(track.id)
                                        } else {
                                            viewModel.cancelTranscriptionForTrack(track.id)
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            // Text Content Input Area
            UserTextInput(
                richTextState = viewModel.richTextState,
                focusRequester = focusRequester,
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                modifier = Modifier.fillMaxWidth()
            )

            // Standardized bottom breathing space:
            // Ensures the last lines of note text can be comfortably scrolled well above
            // the footer/keyboard with ample room to view and edit without feeling cramped.
            // Also forwards taps to focus so tapping the empty margin pops up the keyboard.
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val endPos = viewModel.richTextState.document.length
                        viewModel.richTextState.updateSelection(TextRange(endPos))
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    }
            )
        }
    }
}
}

    // Interactive Date & Time Picker Dialog
    if (showDatePicker) {
        DateTimePicker(
            initialDateTimeMillis = uiState.createdAt,
            initialTab = datePickerTab,
            onDateTimeSelected = { selectedMillis ->
                viewModel.setDateTime(selectedMillis)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    // Add Attachment Bottom Sheet
    if (showAddItemSheet) {
        val remainingMedia = (NoteDetailViewModel.MAX_ATTACHED_IMAGES - uiState.attachedImages.size).coerceAtLeast(0)
        AddItemSheet(
            remainingMediaSlots = remainingMedia,
            onDismiss = { showAddItemSheet = false },
            onTakePhotoClick = {
                if (remainingMedia <= 0) {
                    Toast.makeText(
                        context,
                        "Maximum ${NoteDetailViewModel.MAX_ATTACHED_IMAGES} media items per note",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@AddItemSheet
                }
                var createdFile: File? = null
                try {
                    val photoFile = MediaStorageManager.generateImageFile(context)
                    createdFile = photoFile
                    currentPhotoFile = photoFile
                    val photoUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        photoFile
                    )
                    dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                    cameraLauncher.launch(photoUri)
                } catch (e: Exception) {
                    currentPhotoFile = null
                    createdFile?.let { viewModel.discardTempImageFile(it.absolutePath) }
                    Toast.makeText(context, "Failed to launch camera: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            onRecordVideoClick = {
                if (remainingMedia <= 0) {
                    Toast.makeText(
                        context,
                        "Maximum ${NoteDetailViewModel.MAX_ATTACHED_IMAGES} media items per note",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@AddItemSheet
                }
                var createdFile: File? = null
                try {
                    val videoFile = MediaStorageManager.generateVideoFile(context, "mp4")
                    createdFile = videoFile
                    currentVideoFile = videoFile
                    val videoUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        videoFile
                    )
                    dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                    videoCaptureLauncher.launch(videoUri)
                } catch (e: Exception) {
                    currentVideoFile = null
                    createdFile?.let { viewModel.discardTempImageFile(it.absolutePath) }
                    Toast.makeText(context, "Failed to launch video camera: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            onAddMediaClick = {
                if (remainingMedia <= 0) {
                    Toast.makeText(
                        context,
                        "Maximum ${NoteDetailViewModel.MAX_ATTACHED_IMAGES} media items per note",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@AddItemSheet
                }
                dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                if (remainingMedia == 1) {
                    singlePhotoPickerLauncher.launch(request)
                } else {
                    photoPickerLauncher.launch(request)
                }
            },
            onAddVoiceRecordingClick = {
                if (uiState.audioTracks.size < 3) {
                    dev.voicejournal.ui.util.AppLockStateManager.notifySystemPickerLaunched()
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                } else {
                    Toast.makeText(context, "Maximum 3 audio tracks per note", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showShareSheet) {
        dev.voicejournal.ui.notedetail.components.ShareNoteSheet(
            state = uiState,
            onDismiss = { showShareSheet = false },
            onShare = { options ->
                dev.voicejournal.ui.notedetail.share.NoteShareHelper.shareNote(
                    context = context,
                    state = uiState,
                    options = options
                )
            }
        )
    }

    // June Dedicated Manage Tags Modal Dialog
    if (showTagsDialog) {
        JournalTagsDialog(
            tags = uiState.tags,
            allAvailableTags = uiState.allAvailableTags,
            isFolderEnabled = uiState.isFolderEnabled,
            isTopicsEnabled = uiState.isTopicsEnabled,
            isPeopleEnabled = uiState.isPeopleEnabled,
            showEmptyNoteHint = uiState.entryId <= 0L && viewModel.isEntryEmpty(),
            onTagsChanged = { newTags -> viewModel.setTags(newTags) },
            onDismiss = { showTagsDialog = false }
        )
    }

    // Delete Entire Note Confirmation Dialog
    if (showDeleteConfirmDialog) {
        dev.voicejournal.ui.components.MoveToTrashDialog(
            message = "Are you sure you want to move this note to Trash?",
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteEntry { navController.popBackStack() }
            },
            onDismiss = { showDeleteConfirmDialog = false }
        )
    }

    // Delete Selected Voice Tracks Confirmation Dialog
    if (showDeleteSelectedTracksDialog) {
        val count = trackSelectionState.totalSelectedCount
        AppAlertDialog(
            onDismissRequest = { showDeleteSelectedTracksDialog = false },
            title = {
                Text(
                    text = if (count == 1) "Delete selected voice note?" else "Delete selected voice notes?",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (count == 1) {
                        "Are you sure you want to delete the selected voice note?"
                    } else {
                        "Are you sure you want to delete the selected $count voice notes?"
                    },
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSelectedTracksDialog = false
                        viewModel.deleteSelectedItems()
                    }
                ) {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedTracksDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    // Move to Drafts Confirmation Dialog
    if (showDraftConfirmDialog) {
        AppAlertDialog(
            onDismissRequest = { showDraftConfirmDialog = false },
            title = {
                Text(
                    text = "Move to Drafts?",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to move this note to Drafts? It will be hidden from your Journal and Calendar tabs until you publish it again.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDraftConfirmDialog = false
                        viewModel.toggleDraftStatus { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(
                        text = "Move to Drafts",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDraftConfirmDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    // Archive Confirmation Dialog
    if (showArchiveConfirmDialog) {
        AppAlertDialog(
            onDismissRequest = { showArchiveConfirmDialog = false },
            title = {
                Text(
                    text = "Archive note?",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to archive this note? It will be hidden from your Journal and Calendar tabs and moved to Archive.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showArchiveConfirmDialog = false
                        viewModel.archiveCurrentNote {
                            Toast.makeText(context, "Note archived", Toast.LENGTH_SHORT).show()
                            navController.popBackStack()
                        }
                    }
                ) {
                    Text(
                        text = "Archive",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirmDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    // Full-screen Media Viewer Dialog (Photos & Videos)
    selectedMediaViewerIndex?.let { initialIdx ->
        if (uiState.attachedImages.isNotEmpty()) {
            val viewerItems = remember(uiState.attachedMediaItems, uiState.attachedImages) {
                if (uiState.attachedMediaItems.size == uiState.attachedImages.size) {
                    uiState.attachedMediaItems.toMediaAttachments()
                } else {
                    uiState.attachedImages.toMediaAttachments()
                }
            }
            MediaViewerDialog(
                state = MediaViewerState(
                    items = viewerItems,
                    initialIndex = initialIdx.coerceIn(0, viewerItems.lastIndex),
                    noteTitle = uiState.titleText,
                    noteTimestampMs = uiState.createdAt,
                    canEdit = true
                ),
                timeFormat = uiState.timeFormat,
                supportsUndo = true,
                undoLabel = uiState.lastRemovedMediaUndoLabel,
                undoId = uiState.lastRemovedMediaUndoId,
                onUndoDelete = { viewModel.undoLastMediaRemoval() },
                onDismissUndo = { viewModel.clearMediaUndoBanner() },
                onPauseActiveAudio = { viewModel.pauseAudioForVideo() },
                onDismiss = { selectedMediaViewerIndex = null },
                onDelete = { attachment ->
                    viewModel.deleteSingleImage(attachment.uri)
                },
                onSetAsCover = { attachment ->
                    viewModel.setCoverImage(attachment.uri)
                }
            )
        } else {
            selectedMediaViewerIndex = null
        }
    }

    // Error Message Dialog
    val currentErrorMessage = uiState.errorMessage
    if (!currentErrorMessage.isNullOrBlank()) {
        val errorTitle = uiState.errorTitle ?: if (
            currentErrorMessage.contains("audio", ignoreCase = true) ||
            currentErrorMessage.contains("playback", ignoreCase = true)
        ) {
            "Playback Error"
        } else {
            "Error"
        }
        AppAlertDialog(
            onDismissRequest = { viewModel.clearErrorMessage() },
            title = {
                Text(
                    text = errorTitle,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = currentErrorMessage,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearErrorMessage() }) {
                    Text(
                        text = "OK",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }

    // STT Model Download Prompt Dialog
    if (uiState.showModelDownloadPromptTrack != null) {
        val targetSpec = uiState.targetDownloadModelSpec
        val targetVariant = uiState.targetDownloadIndicVariant
        val modelLabel = if (targetSpec == SttModelSpec.INDIC_CONFORMER && targetVariant != null) {
            "IndicConformer — ${targetVariant.displayName}"
        } else {
            targetSpec.displayName
        }
        val sizeBytes = if (targetSpec == SttModelSpec.INDIC_CONFORMER && targetVariant != null) {
            targetVariant.totalSizeBytes
        } else {
            targetSpec.sizeBytes
        }
        val sizeMb = (sizeBytes + 500_000L) / 1_000_000L
        val isDownloading = uiState.isDownloadingModel || uiState.modelDownloadProgress != null

        AppAlertDialog(
            onDismissRequest = {
                if (!isDownloading) viewModel.dismissModelDownloadPrompt()
            },
            title = {
                Text(
                    text = "Download Model",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = if (!uiState.isInternetAccessEnabled) {
                            "Internet Access is turned off in Privacy & Security. Enable it to download $modelLabel (~${sizeMb} MB) for offline audio transcription?"
                        } else {
                            "$modelLabel (~${sizeMb} MB) is required for offline audio transcription. Would you like to download it now?"
                        },
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (isDownloading) {
                        Spacer(modifier = Modifier.height(Spacing.SpaceLg))
                        val progress = uiState.modelDownloadProgress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary
                            )
                            Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                            Text(
                                text = "Downloading: ${(progress * 100).toInt()}%",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary
                            )
                            Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                            Text(
                                text = "Starting download...",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!isDownloading) {
                    TextButton(onClick = { viewModel.confirmDownloadModel() }) {
                        Text(
                            text = if (!uiState.isInternetAccessEnabled) "Enable & Download" else "Download",
                            color = colors.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                if (isDownloading) {
                    TextButton(onClick = { viewModel.cancelModelDownload() }) {
                        Text(
                            text = "Cancel",
                            color = colors.error,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    TextButton(onClick = { viewModel.dismissModelDownloadPrompt() }) {
                        Text(
                            text = "Cancel",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        )
    }

    // Discard Active Recording Confirmation Dialog
    if (showDiscardRecordingConfirmDialog) {
        AppAlertDialog(
            onDismissRequest = { showDiscardRecordingConfirmDialog = false },
            title = {
                Text(
                    text = "Discard recording?",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to discard this voice recording?",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardRecordingConfirmDialog = false
                        viewModel.discardRecordingAndReset()
                    }
                ) {
                    Text(
                        text = "Discard",
                        color = colors.error,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardRecordingConfirmDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}
