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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dev.voicejournal.data.storage.MediaStorageManager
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
    enabled: Boolean = true,
    onImageClick: (Int) -> Unit
) {
    if (images.isEmpty()) return

    val windowInfo = AppTheme.windowInfo
    val mosaicHeight = if (windowInfo.isCompactLandscape) {
        (windowInfo.normalizedHeightDp * 0.42f).dp.coerceIn(140.dp, 200.dp)
    } else {
        (windowInfo.normalizedHeightDp * 0.28f).dp.coerceIn(170.dp, 260.dp)
    }
    val overflowCount = (images.size - 4).coerceAtLeast(0)
    val tileGap = Spacing.SpaceXs

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(mosaicHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f }
            .clip(RoundedCornerShape(Radius.RadiusLg))
    ) {
        when (images.size) {
            1 -> {
                MosaicImageItem(
                    imagePath = images[0],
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
                    MosaicImageItem(
                        imagePath = images[0],
                        index = 0,
                        enabled = enabled,
                        onImageClick = onImageClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    MosaicImageItem(
                        imagePath = images[1],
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
                    MosaicImageItem(
                        imagePath = images[0],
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
                        MosaicImageItem(
                            imagePath = images[1],
                            index = 1,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                        MosaicImageItem(
                            imagePath = images[2],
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
                        MosaicImageItem(
                            imagePath = images[0],
                            index = 0,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        MosaicImageItem(
                            imagePath = images[1],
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
                        MosaicImageItem(
                            imagePath = images[2],
                            index = 2,
                            enabled = enabled,
                            onImageClick = onImageClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        MosaicImageItem(
                            imagePath = images[3],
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
private fun MosaicImageItem(
    imagePath: String,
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
    var isError by remember(imagePath) { mutableStateOf(false) }

    val cacheKey = remember(imagePath) { MediaStorageManager.mediaMemoryCacheKey(imagePath) }
    val imageRequest = remember(imagePath, cacheKey, context) {
        val modelObj: Any = if (imagePath.startsWith("/")) File(imagePath) else imagePath
        ImageRequest.Builder(context)
            .data(modelObj)
            .memoryCacheKey(cacheKey)
            .size(800)
            .crossfade(true)
            .build()
    }
    val shape = RoundedCornerShape(Radius.RadiusMd)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(colors.surfaceVariant)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = { onImageClick(index) }
            )
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = if (overflowCount > 0) {
                "Note image ${index + 1}, plus $overflowCount more photos"
            } else {
                "Note image ${index + 1}"
            },
            contentScale = ContentScale.Crop,
            onState = { state ->
                isError = state is AsyncImagePainter.State.Error
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MediaViewerIcons.BrokenImage,
                    contentDescription = "Missing photo",
                    tint = colors.textSecondary.copy(alpha = 0.65f),
                    modifier = Modifier.size(IconSize.IconLg)
                )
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
