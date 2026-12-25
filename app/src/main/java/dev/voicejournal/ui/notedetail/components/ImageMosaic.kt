package dev.voicejournal.ui.notedetail.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.voicejournal.data.media.VideoProcessor
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.domain.model.EntryImage
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.media.MediaViewerIcons
import java.io.File

@Composable
fun ImageMosaic(
    images: List<String>,
    mediaItems: List<EntryImage> = emptyList(),
    enabled: Boolean = true,
    onImageClick: (Int) -> Unit
) {
    if (images.isEmpty()) return

    val resolvedItems = remember(images, mediaItems) {
        if (mediaItems.size == images.size) {
            mediaItems
        } else {
            val byPath = mediaItems.associateBy { it.imagePath }
            images.mapIndexed { idx, path ->
                byPath[path] ?: EntryImage(
                    entryId = 0L,
                    imagePath = path,
                    displayOrder = idx,
                    mediaType = if (MediaStorageManager.isVideoPath(path)) EntryImage.MEDIA_TYPE_VIDEO else EntryImage.MEDIA_TYPE_IMAGE
                )
            }
        }
    }

    val windowInfo = AppTheme.windowInfo
    val mosaicHeight = if (windowInfo.isCompactLandscape) {
        (windowInfo.normalizedHeightDp * 0.42f).dp.coerceIn(140.dp, 200.dp)
    } else {
        (windowInfo.normalizedHeightDp * 0.28f).dp.coerceIn(170.dp, 260.dp)
    }
    val overflowCount = (resolvedItems.size - 4).coerceAtLeast(0)
    val tileGap = Spacing.SpaceXs

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(mosaicHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f }
            .clip(RoundedCornerShape(Radius.RadiusLg))
    ) {
        when (resolvedItems.size) {
            1 -> {
                MosaicMediaItem(
                    item = resolvedItems[0],
                    index = 0,
                    enabled = enabled,
                    onImageClick = onImageClick,
                    modifier = Modifier.fillMaxSize()
                )
            }
            2 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    MosaicMediaItem(
                        item = resolvedItems[0],
                        index = 0,
                        enabled = enabled,
                        onImageClick = onImageClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MosaicMediaItem(
                        item = resolvedItems[1],
                        index = 1,
                        enabled = enabled,
                        onImageClick = onImageClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
            3 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    MosaicMediaItem(
                        item = resolvedItems[0],
                        index = 0,
                        enabled = enabled,
                        onImageClick = onImageClick,
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight()
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(tileGap)
                    ) {
                        MosaicMediaItem(
                            item = resolvedItems[1],
                            index = 1,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                        MosaicMediaItem(
                            item = resolvedItems[2],
                            index = 2,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(tileGap)
                    ) {
                        MosaicMediaItem(
                            item = resolvedItems[0],
                            index = 0,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        MosaicMediaItem(
                            item = resolvedItems[1],
                            index = 1,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(tileGap)
                    ) {
                        MosaicMediaItem(
                            item = resolvedItems[2],
                            index = 2,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        MosaicMediaItem(
                            item = resolvedItems[3],
                            index = 3,
                            overflowCount = overflowCount,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MosaicMediaItem(
    item: EntryImage,
    index: Int,
    overflowCount: Int = 0,
    enabled: Boolean = true,
    onImageClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = MotionSpecs.tweenFast(),
        label = "mosaic_press_scale"
    )
    val isVideo = item.isVideo || MediaStorageManager.isVideoPath(item.imagePath)
    var resolvedThumbPath by remember(item.imagePath, item.thumbnailPath) {
        mutableStateOf(item.thumbnailPath?.takeIf { it.isNotBlank() && File(it).exists() })
    }
    var isError by remember(item.imagePath) { mutableStateOf(false) }

    // Lazily generate poster thumbnail if missing (e.g. after backup restore)
    LaunchedEffect(item.imagePath, isVideo) {
        if (isVideo && resolvedThumbPath == null) {
            resolvedThumbPath = VideoProcessor.ensureThumbnail(context, item.imagePath)
        }
    }

    val displayPath = if (isVideo) resolvedThumbPath else item.imagePath
    val cacheKey = remember(displayPath) {
        displayPath?.let { MediaStorageManager.mediaMemoryCacheKey(it) }
    }
    val imageRequest = remember(displayPath, cacheKey, context) {
        displayPath?.let { path ->
            val modelObj: Any = if (path.startsWith("/")) File(path) else path
            ImageRequest.Builder(context)
                .data(modelObj)
                .apply {
                    if (cacheKey != null) memoryCacheKey(cacheKey)
                }
                .size(800)
                .crossfade(true)
                .build()
        }
    }
    val shape = RoundedCornerShape(Radius.RadiusMd)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(if (isVideo) Color(0xFF141416) else colors.surfaceVariant)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = { onImageClick(index) }
            )
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = when {
                    overflowCount > 0 -> "Note media ${index + 1}, plus $overflowCount more items"
                    isVideo -> "Note video ${index + 1}"
                    else -> "Note image ${index + 1}"
                },
                contentScale = ContentScale.Crop,
                onState = { state ->
                    isError = state is AsyncImagePainter.State.Error
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isError || (isVideo && displayPath == null)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isVideo) Color(0xFF1A1A1E) else colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVideo) MediaViewerIcons.Videocam else MediaViewerIcons.BrokenImage,
                    contentDescription = if (isVideo) "Video preview" else "Missing photo",
                    tint = if (isVideo) Color.White.copy(alpha = 0.6f) else colors.textSecondary.copy(alpha = 0.65f),
                    modifier = Modifier.size(IconSize.IconLg)
                )
            }
        }

        if (isVideo && overflowCount == 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .background(Color.Black.copy(alpha = 0.62f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            item.durationMs?.takeIf { it > 0L }?.let { dur ->
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(Radius.RadiusSm),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(Spacing.SpaceX2s)
                ) {
                    Text(
                        text = VideoProcessor.formatDurationShort(dur),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (overflowCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(Radius.RadiusPill)
                ) {
                    Text(
                        text = "+$overflowCount",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceX2s)
                    )
                }
            }
        }
    }
}
