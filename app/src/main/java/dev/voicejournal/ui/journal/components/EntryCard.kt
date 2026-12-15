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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.domain.model.TagType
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    isTopicsEnabled: Boolean = true,
    isPeopleEnabled: Boolean = true,
    isFolderEnabled: Boolean = true,
    isActiveEntry: Boolean = false,
    isClassicCardStyle: Boolean = false,
    onPlayPauseTrackClick: (AudioTrack) -> Unit = {},
    onSeekTrackFraction: (AudioTrack, Float) -> Unit = { _, _ -> },
    onCardClick: () -> Unit,
    onImageClick: (String) -> Unit,
    onTagClick: (Tag) -> Unit,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onLongClick: () -> Unit = {},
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

    if (isClassicCardStyle) {
        val previewTextToShow: String? = cleanTitle ?: noteContent
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceX2s)
                .clip(RoundedCornerShape(Radius.RadiusLg))
                .border(
                    Border.getSelectionBorder(isSelected, colors.primary, colors.border),
                    shape = RoundedCornerShape(Radius.RadiusLg)
                )
                .combinedClickable(
                    onClick = onCardClick,
                    onLongClick = onLongClick
                ),
            shape = RoundedCornerShape(Radius.RadiusLg),
            colors = CardDefaults.cardColors(containerColor = colors.surface)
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
                    isClassic = true
                )

                Spacer(modifier = Modifier.height(Spacing.SpaceXs))

                EntryMediaRow(
                    thumbnails = entry.mediaThumbnails,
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

    val visibleTags = remember(entry.tags, isTopicsEnabled, isPeopleEnabled, isFolderEnabled) {
        entry.tags
            .filter { tag ->
                when (tag.type) {
                    TagType.TOPIC -> isTopicsEnabled
                    TagType.PERSON -> isPeopleEnabled
                    TagType.FOLDER -> isFolderEnabled
                    TagType.MOOD -> false
                }
            }
            .filter { it.name.trim().trimStart('#', '@').isNotBlank() }
            .distinctBy { "${it.type}_${it.name.trim().trimStart('#', '@').lowercase()}" }
    }

    val targetContainerColor = when {
        isSelected -> colors.primaryContainer.copy(alpha = 0.24f)
        isActiveEntry -> colors.primaryContainer.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    val rowBgColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(durationMillis = MotionSpecs.DurationFast),
        label = "EntryRowColor"
    )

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
                isClassic = false
            )

            if (entry.mediaThumbnails.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                EntryMediaRow(
                    thumbnails = entry.mediaThumbnails,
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

            if (visibleTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                val displayed = visibleTags.take(3)
                val remaining = visibleTags.size - displayed.size
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceX3s),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    displayed.forEachIndexed { idx, tag ->
                        if (idx > 0) {
                            Text(
                                text = "·",
                                color = colors.textSecondary.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        val cleanName = tag.name.trim().trimStart('#', '@').trim()
                        val displayLabel = when (tag.type) {
                            TagType.TOPIC -> "#$cleanName"
                            TagType.PERSON -> "@$cleanName"
                            TagType.FOLDER, TagType.MOOD -> cleanName
                        }
                        val isClickableTag = tag.type != TagType.FOLDER || isSelectionMode
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (tag.type == TagType.FOLDER) colors.textSecondary else colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(Radius.RadiusXs))
                                .then(
                                    if (isClickableTag) {
                                        Modifier.clickable { onTagClick(tag) }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    if (remaining > 0) {
                        Text(
                            text = "· +$remaining",
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryMetadataRow(
    isPinned: Boolean,
    formattedDateText: String,
    mood: String,
    isMoodEnabled: Boolean,
    isSelected: Boolean,
    isActiveEntry: Boolean,
    isClassic: Boolean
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
            if (isMoodEnabled) {
                Text(
                    text = mood,
                    style = if (isClassic) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
                )
            }
            if (isSelected) {
                if (isMoodEnabled) {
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
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (thumbnails.isEmpty()) return
    val context = LocalContext.current
    val colors = AppTheme.colors

    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
        modifier = modifier.fillMaxWidth()
    ) {
        thumbnails.take(4).forEach { imagePath ->
            val imageRequest = remember(imagePath, context) {
                val modelObj: Any = if (imagePath.startsWith("/")) File(imagePath) else imagePath
                ImageRequest.Builder(context)
                    .data(modelObj)
                    .size(160)
                    .crossfade(true)
                    .build()
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(Radius.RadiusSm))
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "Media Preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceVariant)
                        .clickable { onImageClick(imagePath) }
                )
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
                currentPositionMs = trackPos,
                durationMs = track.durationMs.coerceAtLeast(1000L),
                waveformAmplitudes = track.rawWaveformAmplitudes,
                onPlayPauseClick = { onPlayPauseTrackClick(track) },
                onSeekFraction = if (isTrackPlaying) { fraction -> onSeekTrackFraction(track, fraction) } else null
            )
        }
    }
}
