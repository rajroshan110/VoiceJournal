package dev.voicejournal.ui.journal.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.voicejournal.domain.model.AudioTrack
import dev.voicejournal.domain.model.JournalEntry
import dev.voicejournal.domain.model.JournalFeedStyle
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.designsystem.components.audio.UnifiedAudioPlayerBar
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.util.TimeFormatter
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryCard(
    entry: JournalEntry,
    activeTrackId: String? = null,
    isPlaying: Boolean = false,
    isBuffering: Boolean = false,
    isAudioError: Boolean = false,
    currentPositionMs: Long = 0L,
    timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    isMoodEnabled: Boolean = true,
    isActiveEntry: Boolean = false,
    isClassicCardStyle: Boolean = false,
    feedStyle: JournalFeedStyle = if (isClassicCardStyle) JournalFeedStyle.CLASSIC else JournalFeedStyle.EDITORIAL,
    onPlayPauseTrackClick: (AudioTrack) -> Unit = {},
    onSeekTrackFraction: (AudioTrack, Float) -> Unit = { _, _ -> },
    onCardClick: () -> Unit,
    onImageClick: (Int) -> Unit,
    isSelected: Boolean = false,
    onLongClick: () -> Unit = {},
    showDragHandle: Boolean = false,
    isDragging: Boolean = false,
    dragHandle: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors

    val formattedDateText = remember(entry.timestamp, timeFormat, context) {
        TimeFormatter.formatDateWithTime(entry.timestamp, timeFormat, context)
    }

    val cleanTitle = entry.title?.trim()?.takeIf { it.isNotBlank() }
    // Keep offline transcriptions hidden on the Journal feed; show only user-authored note content
    val noteContent = remember(entry.plainUserText) {
        entry.plainUserText?.trim()?.takeIf { it.isNotBlank() }
    }

    if (feedStyle == JournalFeedStyle.COMPACT) {
        CompactEntryRow(
            cleanTitle = cleanTitle,
            noteContent = noteContent,
            hasAudio = entry.allAudioTracks.isNotEmpty(),
            updatedAt = entry.updatedAt,
            isSelected = isSelected,
            isActiveEntry = isActiveEntry,
            onClick = onCardClick,
            onLongClick = onLongClick,
            showDragHandle = showDragHandle,
            isDragging = isDragging,
            dragHandle = dragHandle,
            modifier = modifier
        )
        return
    }

    if (feedStyle == JournalFeedStyle.CLASSIC) {
        val previewTextToShow: String? = cleanTitle ?: noteContent
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceX2s)
                .clip(RoundedCornerShape(Radius.RadiusLg))
                .border(
                    width = if (isDragging) 1.dp else if (isSelected) Border.getSelectionBorder(true, colors.primary, colors.border).width else Border.WidthThin,
                    color = when {
                        isDragging -> colors.primary.copy(alpha = 0.65f)
                        isSelected -> colors.primary
                        else -> colors.border
                    },
                    shape = RoundedCornerShape(Radius.RadiusLg)
                )
                .combinedClickable(
                    onClick = onCardClick,
                    onLongClick = onLongClick
                ),
            shape = RoundedCornerShape(Radius.RadiusLg),
            colors = CardDefaults.cardColors(
                containerColor = if (isDragging) colors.surfaceVariant else colors.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceXs)
            ) {
                EntryMetadataRow(
                    isPinned = entry.isPinned,
                    formattedDateText = formattedDateText,
                    mood = entry.mood,
                    isMoodEnabled = isMoodEnabled,
                    isSelected = isSelected,
                    isActiveEntry = false,
                    isClassic = true,
                    dragHandle = if (showDragHandle) dragHandle else null
                )

                Spacer(modifier = Modifier.height(Spacing.SpaceXs))

                EntryMediaRow(
                    thumbnails = entry.mediaThumbnails,
                    mediaItems = entry.images,
                    onImageClick = onImageClick,
                    modifier = Modifier.padding(bottom = Spacing.SpaceXs)
                )

                if (previewTextToShow != null) {
                    Text(
                        text = previewTextToShow,
                        style = if (cleanTitle != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (cleanTitle != null) FontWeight.Bold else FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = Spacing.SpaceX2s)
                    )
                }

                EntryAudioTracksColumn(
                    tracks = entry.allAudioTracks,
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isAudioError = isAudioError,
                    currentPositionMs = currentPositionMs,
                    onPlayPauseTrackClick = onPlayPauseTrackClick,
                    onSeekTrackFraction = onSeekTrackFraction,
                    modifier = Modifier.padding(top = Spacing.SpaceX3s)
                )
            }
        }
        return
    }

    val targetContainerColor = when {
        isDragging -> colors.surfaceVariant
        isSelected -> colors.primaryContainer.copy(alpha = 0.24f)
        isActiveEntry -> colors.primaryContainer.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    val animatedBgColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = MotionSpecs.DurationFast),
        label = "EntryRowColor"
    )
    val rowBgColor = if (isDragging) colors.surfaceVariant else animatedBgColor

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(rowBgColor)
            .combinedClickable(
                onClick = onCardClick,
                onLongClick = onLongClick
            )
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(colors.primary)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.SpaceLg, vertical = 14.dp)
        ) {
            EntryMetadataRow(
                isPinned = entry.isPinned,
                formattedDateText = formattedDateText,
                mood = entry.mood,
                isMoodEnabled = isMoodEnabled,
                isSelected = isSelected,
                isActiveEntry = isActiveEntry,
                isClassic = false,
                dragHandle = if (showDragHandle) dragHandle else null
            )

            if (entry.mediaThumbnails.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                EntryMediaRow(
                    thumbnails = entry.mediaThumbnails,
                    mediaItems = entry.images,
                    onImageClick = onImageClick
                )
            }

            if (cleanTitle != null || noteContent != null) {
                Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                if (cleanTitle != null) {
                    Text(
                        text = cleanTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (noteContent != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = noteContent,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else if (noteContent != null) {
                    Text(
                        text = noteContent,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Normal,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (entry.allAudioTracks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                EntryAudioTracksColumn(
                    tracks = entry.allAudioTracks,
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isAudioError = isAudioError,
                    currentPositionMs = currentPositionMs,
                    onPlayPauseTrackClick = onPlayPauseTrackClick,
                    onSeekTrackFraction = onSeekTrackFraction
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactEntryRow(
    cleanTitle: String?,
    noteContent: String?,
    hasAudio: Boolean,
    updatedAt: Long,
    isSelected: Boolean,
    isActiveEntry: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    showDragHandle: Boolean = false,
    isDragging: Boolean = false,
    dragHandle: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val animatedBgColor by animateColorAsState(
        targetValue = when {
            isDragging -> colors.surfaceVariant
            isSelected -> colors.primaryContainer.copy(alpha = 0.24f)
            isActiveEntry -> colors.primaryContainer.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = MotionSpecs.DurationFast),
        label = "CompactEntryRowColor"
    )
    val rowBgColor = if (isDragging) colors.surfaceVariant else animatedBgColor
    val modifiedAgeText = remember(updatedAt) {
        TimeFormatter.formatCompactRelativeAge(updatedAt)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(rowBgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(colors.primary)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = Spacing.SpaceLg,
                    end = if (showDragHandle && dragHandle != null) Spacing.SpaceMd else Spacing.SpaceLg,
                    top = 10.dp,
                    bottom = 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val displayLine = cleanTitle ?: noteContent ?: if (hasAudio) "Voice note" else "Untitled note"
            val isFallback = cleanTitle == null && noteContent == null

            Text(
                text = displayLine,
                style = if (isFallback) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                fontWeight = if (cleanTitle != null) FontWeight.Medium else FontWeight.Normal,
                color = if (isFallback) colors.textSecondary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(Spacing.SpaceMd))

            Text(
                text = modifiedAgeText,
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = if (isActiveEntry) colors.primary else colors.textSecondary,
                fontWeight = if (isActiveEntry) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false
            )
            if (showDragHandle && dragHandle != null) {
                Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                dragHandle(Modifier)
            }
        }
    }
}

@Composable
private fun EntryMetadataRow(
    isPinned: Boolean,
    formattedDateText: String,
    mood: String?,
    isMoodEnabled: Boolean,
    isSelected: Boolean,
    isActiveEntry: Boolean,
    isClassic: Boolean,
    dragHandle: (@Composable (Modifier) -> Unit)? = null
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (isPinned) {
                Icon(
                    imageVector = getPinIcon(colors.primary, filled = true),
                    contentDescription = "Pinned note",
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = formattedDateText,
                style = if (isClassic) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = if (!isClassic && isActiveEntry) colors.primary else colors.textSecondary,
                fontWeight = if (!isClassic && isActiveEntry) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            val moodToShow = if (isMoodEnabled) mood?.takeIf { it.isNotBlank() } else null
            if (moodToShow != null) {
                Text(
                    text = moodToShow,
                    style = if (isClassic) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
                )
            }
            if (dragHandle != null) {
                if (moodToShow != null) {
                    Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                }
                dragHandle(Modifier)
            }
            if (isSelected) {
                if (moodToShow != null || dragHandle != null) {
                    Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                }
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = colors.primary,
                    modifier = Modifier.size(IconSize.IconSm)
                )
            }
        }
    }
}

@Composable
private fun EntryMediaRow(
    thumbnails: List<String>,
    mediaItems: List<dev.voicejournal.domain.model.EntryImage> = emptyList(),
    onImageClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (thumbnails.isEmpty()) return
    val context = LocalContext.current
    val colors = AppTheme.colors
    val overflowCount = (thumbnails.size - 4).coerceAtLeast(0)
    val itemsByPath = remember(mediaItems) { mediaItems.associateBy { it.imagePath } }

    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
        modifier = modifier.fillMaxWidth()
    ) {
        thumbnails.take(4).forEachIndexed { index, imagePath ->
            androidx.compose.runtime.key(imagePath) {
            val meta = itemsByPath[imagePath]
            val isVideo = meta?.isVideo == true || dev.voicejournal.data.storage.MediaStorageManager.isVideoPath(imagePath)
            var resolvedThumb by remember(imagePath, meta?.thumbnailPath) {
                mutableStateOf(
                    if (isVideo) meta?.thumbnailPath?.takeIf { it.isNotBlank() } else imagePath
                )
            }
            LaunchedEffect(imagePath, isVideo, meta?.thumbnailPath) {
                if (isVideo) {
                    val current = resolvedThumb
                    val exists = current != null && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        File(current).exists()
                    }
                    if (!exists) {
                        resolvedThumb = dev.voicejournal.data.media.VideoProcessor.ensureThumbnail(context, imagePath)
                    }
                }
            }
            val displayPath = resolvedThumb
            val cacheKey = remember(displayPath) {
                displayPath?.let { dev.voicejournal.data.storage.MediaStorageManager.mediaMemoryCacheKey(it) }
            }
            val imageRequest = remember(displayPath, cacheKey, context) {
                displayPath?.let { path ->
                    val modelObj: Any = if (path.startsWith("/")) File(path) else path
                    ImageRequest.Builder(context)
                        .data(modelObj)
                        .apply {
                            if (cacheKey != null) memoryCacheKey(cacheKey)
                        }
                        .size(160)
                        .crossfade(false)
                        .build()
                }
            }
            val isOverflowTile = index == 3 && overflowCount > 0
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(Radius.RadiusSm))
                    .background(if (isVideo) androidx.compose.ui.graphics.Color(0xFF141416) else colors.surfaceVariant)
                    .clickable { onImageClick(index) }
            ) {
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = when {
                            isOverflowTile -> "Media preview ${index + 1}, plus $overflowCount more"
                            isVideo -> "Video preview ${index + 1}"
                            else -> "Media preview ${index + 1}"
                        },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isVideo && !isOverflowTile) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(20.dp)
                            .background(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                                androidx.compose.foundation.shape.CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Video",
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (isOverflowTile) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.52f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+$overflowCount",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun EntryAudioTracksColumn(
    tracks: List<AudioTrack>,
    activeTrackId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isAudioError: Boolean,
    currentPositionMs: Long,
    onPlayPauseTrackClick: (AudioTrack) -> Unit,
    onSeekTrackFraction: (AudioTrack, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val tracksToRender = tracks.take(3)
    if (tracksToRender.isEmpty()) return

    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
        modifier = modifier.fillMaxWidth()
    ) {
        tracksToRender.forEach { track ->
            val isTrackActive = activeTrackId == track.id
            val isTrackPlaying = isTrackActive && isPlaying
            val isTrackBuffering = isTrackActive && isBuffering
            val isTrackError = isTrackActive && isAudioError
            val trackPos = if (isTrackActive) currentPositionMs else 0L

            UnifiedAudioPlayerBar(
                isPlaying = isTrackPlaying,
                isBuffering = isTrackBuffering,
                isAudioError = isTrackError,
                isActive = isTrackActive,
                currentPositionMs = trackPos,
                durationMs = track.durationMs.coerceAtLeast(1000L),
                waveformAmplitudes = track.waveformAmplitudes,
                onPlayPauseClick = { onPlayPauseTrackClick(track) },
                onSeekFraction = if (isTrackPlaying) { fraction -> onSeekTrackFraction(track, fraction) } else null,
                compact = true,
                trackKey = track.id
            )
        }
    }
}
