package dev.voicejournal.ui.notedetail.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.components.dialogs.AppModalBottomSheet
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.notedetail.NoteDetailUiState
import dev.voicejournal.ui.notedetail.share.NoteShareFormatter
import dev.voicejournal.ui.notedetail.share.NoteShareHelper
import dev.voicejournal.ui.notedetail.share.ShareNoteOptions
import dev.voicejournal.util.TimeFormatter

private fun getNotesIcon(tintColor: Color): ImageVector = ImageVector.Builder(
    name = "Notes",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(tintColor)) {
        moveTo(3f, 18f)
        horizontalLineToRelative(12f)
        verticalLineToRelative(-2f)
        horizontalLineTo(3f)
        verticalLineToRelative(2f)
        close()
        moveTo(3f, 6f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(18f)
        verticalLineTo(6f)
        horizontalLineTo(3f)
        close()
        moveTo(3f, 13f)
        horizontalLineToRelative(18f)
        verticalLineToRelative(-2f)
        horizontalLineTo(3f)
        verticalLineToRelative(2f)
        close()
    }
}.build()

private fun getTranscriptIcon(tintColor: Color): ImageVector = ImageVector.Builder(
    name = "Transcript",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(tintColor)) {
        moveTo(12f, 14f)
        curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
        verticalLineTo(5f)
        curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
        reflectiveCurveTo(9f, 3.34f, 9f, 5f)
        verticalLineToRelative(6f)
        curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
        close()
        moveTo(17f, 11f)
        curveToRelative(0f, 2.76f, -2.24f, 5f, -5f, 5f)
        reflectiveCurveToRelative(-5f, -2.24f, -5f, -5f)
        horizontalLineTo(5f)
        curveToRelative(0f, 3.53f, 2.61f, 6.43f, 6f, 6.92f)
        verticalLineTo(21f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(-3.08f)
        curveToRelative(3.39f, -0.49f, 6f, -3.39f, 6f, -6.92f)
        horizontalLineToRelative(-2f)
        close()
    }
}.build()

private fun getTagIcon(tintColor: Color): ImageVector = ImageVector.Builder(
    name = "TagDetails",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(tintColor)) {
        moveTo(21.41f, 11.58f)
        lineToRelative(-9f, -9f)
        curveTo(12.05f, 2.22f, 11.55f, 2f, 11f, 2f)
        horizontalLineTo(4f)
        curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
        verticalLineToRelative(7f)
        curveToRelative(0f, 0.55f, 0.22f, 1.05f, 0.59f, 1.42f)
        lineToRelative(9f, 9f)
        curveToRelative(0.36f, 0.36f, 0.86f, 0.58f, 1.41f, 0.58f)
        reflectiveCurveToRelative(1.05f, -0.22f, 1.41f, -0.59f)
        lineToRelative(7f, -7f)
        curveToRelative(0.37f, -0.36f, 0.59f, -0.86f, 0.59f, -1.41f)
        reflectiveCurveToRelative(-0.23f, -1.06f, -0.59f, -1.42f)
        close()
        moveTo(5.5f, 7f)
        curveTo(4.67f, 7f, 4f, 6.33f, 4f, 5.5f)
        reflectiveCurveTo(4.67f, 4f, 5.5f, 4f)
        reflectiveCurveTo(7f, 4.67f, 7f, 5.5f)
        reflectiveCurveTo(6.33f, 7f, 5.5f, 7f)
        close()
    }
}.build()

private fun getPhotoIcon(tintColor: Color): ImageVector = ImageVector.Builder(
    name = "Photos",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(tintColor)) {
        moveTo(21f, 19f)
        verticalLineTo(5f)
        curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
        horizontalLineTo(5f)
        curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
        verticalLineToRelative(14f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(14f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
        close()
        moveTo(8.5f, 13.5f)
        lineToRelative(2.5f, 3.01f)
        lineTo(14.5f, 12f)
        lineToRelative(4.5f, 6f)
        horizontalLineTo(5f)
        lineToRelative(3.5f, -4.5f)
        close()
    }
}.build()

private fun getAudioClipIcon(tintColor: Color): ImageVector = ImageVector.Builder(
    name = "AudioClip",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(fill = SolidColor(tintColor)) {
        moveTo(12f, 3f)
        verticalLineToRelative(10.55f)
        curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2f, -0.55f)
        curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f)
        reflectiveCurveToRelative(1.79f, 4f, 4f, 4f)
        reflectiveCurveToRelative(4f, -1.79f, 4f, -4f)
        verticalLineTo(7f)
        horizontalLineToRelative(4f)
        verticalLineTo(3f)
        horizontalLineToRelative(-6f)
        close()
    }
}.build()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareNoteSheet(
    state: NoteDetailUiState,
    onDismiss: () -> Unit,
    onShare: (ShareNoteOptions) -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current

    val plainBodyText = remember(state.userText) {
        NoteShareFormatter.extractPlainBodyText(state.userText)
    }
    val hasBodyText = plainBodyText.isNotBlank()
    val transcriptCount = remember(state.audioTracks) {
        state.audioTracks.count { !it.transcript.isNullOrBlank() }
    }
    val imageCount = state.attachedImages.size
    val videoCount = remember(state.attachedMediaItems, state.attachedImages) {
        if (state.attachedMediaItems.isNotEmpty()) {
            state.attachedMediaItems.count { it.isVideo }
        } else {
            state.attachedImages.count { dev.voicejournal.data.storage.MediaStorageManager.isVideoPath(it) }
        }
    }
    val photoOnlyCount = (imageCount - videoCount).coerceAtLeast(0)
    val totalVideoBytes = remember(state.attachedMediaItems, state.attachedImages) {
        state.attachedImages
            .filter { dev.voicejournal.data.storage.MediaStorageManager.isVideoPath(it) }
            .sumOf { path ->
                runCatching { java.io.File(path).takeIf { it.exists() }?.length() ?: 0L }.getOrDefault(0L)
            }
    }
    val audioCount = state.audioTracks.size
    val hasTitleOrTags = state.titleText.isNotBlank() || state.tags.isNotEmpty()

    var includeMetadata by remember { mutableStateOf(false) }
    var includeBodyText by remember { mutableStateOf(hasBodyText) }
    var includeTranscripts by remember { mutableStateOf(false) }
    var includeImages by remember { mutableStateOf(imageCount > 0) }
    var includeAudio by remember { mutableStateOf(audioCount > 0) }
    var textCopied by remember { mutableStateOf(false) }

    val currentOptions = remember(
        includeMetadata,
        includeBodyText,
        includeTranscripts,
        includeImages,
        includeAudio,
        hasBodyText,
        transcriptCount,
        imageCount,
        audioCount
    ) {
        ShareNoteOptions(
            includeMetadata = includeMetadata,
            includeBodyText = hasBodyText && includeBodyText,
            includeTranscripts = transcriptCount > 0 && includeTranscripts,
            includeImages = imageCount > 0 && includeImages,
            includeAudio = audioCount > 0 && includeAudio
        )
    }

    val formattedDate = remember(state.createdAt, state.timeFormat, context) {
        if (state.createdAt > 0L) {
            TimeFormatter.formatHeaderDateTime(state.createdAt, state.timeFormat, context)
        } else null
    }
    val formattedModifiedDate = remember(state.updatedAt, state.createdAt, state.timeFormat, context) {
        val targetTime = if (state.updatedAt > 0L) state.updatedAt else state.createdAt
        if (targetTime > 0L) {
            TimeFormatter.formatHeaderDateTime(targetTime, state.timeFormat, context)
        } else null
    }

    val previewText = remember(state, formattedDate, formattedModifiedDate, currentOptions) {
        NoteShareFormatter.formatNoteText(
            title = state.titleText,
            formattedDate = formattedDate,
            formattedModifiedDate = formattedModifiedDate,
            mood = if (state.isMoodEnabled) state.selectedMood else null,
            tags = state.tags,
            userHtml = state.userText,
            audioTracks = state.audioTracks,
            options = currentOptions
        )
    }

    val txtFileName = remember(state.titleText, state.createdAt) {
        NoteShareFormatter.buildTextFileName(state.titleText, state.createdAt)
    }

    val selectedImageCount = if (currentOptions.includeImages) imageCount else 0
    val selectedAudioCount = if (currentOptions.includeAudio) audioCount else 0
    val hasTextToShare = previewText.isNotBlank()
    val canShare = hasTextToShare || selectedImageCount > 0 || selectedAudioCount > 0

    val ctaLabel = remember(hasTextToShare, selectedImageCount, selectedAudioCount, videoCount, photoOnlyCount) {
        when {
            !canShare -> "Select content to share"
            hasTextToShare && (selectedImageCount + selectedAudioCount) > 0 ->
                "Share .txt & Media"
            hasTextToShare ->
                "Share as .txt File"
            selectedImageCount > 0 && selectedAudioCount == 0 -> when {
                videoCount > 0 && photoOnlyCount > 0 -> "Share Media"
                videoCount == 1 -> "Share Video"
                videoCount > 1 -> "Share $videoCount Videos"
                selectedImageCount == 1 -> "Share Photo"
                else -> "Share $selectedImageCount Photos"
            }
            selectedAudioCount > 0 && selectedImageCount == 0 ->
                if (selectedAudioCount == 1) "Share Recording" else "Share $selectedAudioCount Recordings"
            selectedImageCount > 0 && selectedAudioCount > 0 ->
                "Share Media"
            else -> "Share Note"
        }
    }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.SpaceLg)
                .padding(bottom = Spacing.SpaceXl)
        ) {
            // Hero Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.SpaceX2s, bottom = Spacing.SpaceMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer)
                        .border(BorderStroke(Border.WidthThin, colors.primary.copy(alpha = 0.25f)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share Note",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Send to email, messaging, or files",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Live Preview Card
            Surface(
                color = colors.background,
                shape = RoundedCornerShape(Radius.RadiusLg),
                border = BorderStroke(Border.WidthThin, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PREVIEW",
                            color = colors.primary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        AnimatedVisibility(
                            visible = hasTextToShare,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Surface(
                                color = colors.primaryContainer,
                                shape = CircleShape,
                                border = BorderStroke(Border.WidthThin, colors.primary.copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = txtFileName,
                                    color = colors.primary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .widthIn(max = 200.dp)
                                        .padding(horizontal = Spacing.SpaceXs, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (hasTextToShare) {
                        Text(
                            text = previewText,
                            color = colors.textPrimary.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (selectedImageCount > 0 || selectedAudioCount > 0) {
                        Text(
                            text = "Media only — no text will be attached.",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            text = "Toggle at least one section below to share.",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (selectedImageCount > 0 || selectedAudioCount > 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            if (selectedImageCount > 0) {
                                PreviewMediaBadge(
                                    text = if (selectedImageCount == 1) "1 photo" else "$selectedImageCount photos"
                                )
                            }
                            if (selectedAudioCount > 0) {
                                PreviewMediaBadge(
                                    text = if (selectedAudioCount == 1) "1 audio" else "$selectedAudioCount audio"
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(Spacing.SpaceLg))

            Text(
                text = "INCLUDE IN SHARE",
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = Spacing.SpaceXs, start = 2.dp)
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
            ) {
                if (hasBodyText) {
                    val wordCount = remember(plainBodyText) {
                        plainBodyText.split(Regex("\\s+")).count { it.isNotBlank() }
                    }
                    ShareContentOptionRow(
                        icon = getNotesIcon(if (includeBodyText) colors.primary else colors.textSecondary),
                        title = "Note Text",
                        subtitle = if (wordCount == 1) "1 word" else "$wordCount words",
                        checked = includeBodyText,
                        onToggle = { includeBodyText = !includeBodyText },
                        trailingAction = {
                            Surface(
                                color = if (textCopied) colors.primaryContainer else colors.background,
                                shape = CircleShape,
                                border = BorderStroke(
                                    Border.WidthThin,
                                    if (textCopied) colors.primary.copy(alpha = 0.5f) else colors.border
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        clipboard.setPrimaryClip(
                                            android.content.ClipData.newPlainText("Note Text", plainBodyText.trim())
                                        )
                                        textCopied = true
                                        android.widget.Toast.makeText(context, "Note text copied", android.widget.Toast.LENGTH_SHORT).show()
                                        NoteShareHelper.shareBodyTextOnly(context, plainBodyText)
                                    }
                            ) {
                                Text(
                                    text = if (textCopied) "Copied" else "Copy",
                                    color = if (textCopied) colors.primary else colors.textPrimary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = Spacing.SpaceMd, vertical = 6.dp)
                                )
                            }
                        }
                    )
                }

                if (transcriptCount > 0) {
                    ShareContentOptionRow(
                        icon = getTranscriptIcon(if (includeTranscripts) colors.primary else colors.textSecondary),
                        title = if (transcriptCount == 1) "Transcript" else "Transcripts",
                        subtitle = if (transcriptCount == 1) "1 voice transcript" else "$transcriptCount voice transcripts",
                        checked = includeTranscripts,
                        onToggle = { includeTranscripts = !includeTranscripts }
                    )
                }

                ShareContentOptionRow(
                    icon = getTagIcon(if (includeMetadata) colors.primary else colors.textSecondary),
                    title = if (hasTitleOrTags) "Title, Date, Mood & Tags" else "Date & Mood",
                    subtitle = if (hasTitleOrTags) "Header and note metadata" else "Timestamp & mood emoji",
                    checked = includeMetadata,
                    onToggle = { includeMetadata = !includeMetadata }
                )

                if (imageCount > 0) {
                    val mediaTitle = when {
                        videoCount > 0 && photoOnlyCount > 0 -> "Photos & Videos"
                        videoCount == 1 -> "Video"
                        videoCount > 1 -> "Videos"
                        imageCount == 1 -> "Photo"
                        else -> "Photos"
                    }
                    val mediaSubtitle = buildString {
                        if (photoOnlyCount > 0) {
                            append(if (photoOnlyCount == 1) "1 photo" else "$photoOnlyCount photos")
                        }
                        if (videoCount > 0) {
                            if (photoOnlyCount > 0) append(", ")
                            append(if (videoCount == 1) "1 video" else "$videoCount videos")
                            if (totalVideoBytes > 0L) {
                                append(" • ")
                                append(dev.voicejournal.ui.media.MediaFileActions.formatFileSize(totalVideoBytes))
                            }
                        }
                    }
                    ShareContentOptionRow(
                        icon = getPhotoIcon(if (includeImages) colors.primary else colors.textSecondary),
                        title = mediaTitle,
                        subtitle = mediaSubtitle,
                        checked = includeImages,
                        onToggle = { includeImages = !includeImages }
                    )
                }

                if (audioCount > 0) {
                    ShareContentOptionRow(
                        icon = getAudioClipIcon(if (includeAudio) colors.primary else colors.textSecondary),
                        title = if (audioCount == 1) "Audio Recording" else "Audio Recordings",
                        subtitle = if (audioCount == 1) "1 audio file" else "$audioCount audio files",
                        checked = includeAudio,
                        onToggle = { includeAudio = !includeAudio }
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.SpaceLg))

            Button(
                onClick = {
                    onShare(currentOptions)
                    onDismiss()
                },
                enabled = canShare,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceVariant,
                    disabledContentColor = colors.textSecondary.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(Radius.RadiusLg)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.IconSm)
                )
                Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                Text(
                    text = ctaLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PreviewMediaBadge(text: String) {
    val colors = AppTheme.colors
    Surface(
        color = colors.surfaceVariant,
        shape = CircleShape,
        border = BorderStroke(Border.WidthThin, colors.border)
    ) {
        Text(
            text = text,
            color = colors.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = Spacing.SpaceXs, vertical = 3.dp)
        )
    }
}

@Composable
private fun ShareContentOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.RadiusMd)
    val bgColor by animateColorAsState(
        targetValue = if (checked) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceVariant,
        animationSpec = tween(160),
        label = "OptionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.primary.copy(alpha = 0.45f) else colors.border,
        animationSpec = tween(160),
        label = "OptionBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(BorderStroke(Border.WidthThin, borderColor), shape)
            .clickable(onClick = onToggle)
            .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(Radius.RadiusSm))
                .background(if (checked) colors.primary.copy(alpha = 0.14f) else colors.background),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) colors.primary else colors.textSecondary,
                modifier = Modifier.size(IconSize.IconSm)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (trailingAction != null) {
            trailingAction()
        }

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (checked) colors.primary else Color.Transparent)
                .border(
                    BorderStroke(1.5.dp, if (checked) colors.primary else colors.textSecondary.copy(alpha = 0.45f)),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
