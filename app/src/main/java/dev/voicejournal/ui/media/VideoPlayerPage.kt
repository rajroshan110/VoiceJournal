package dev.voicejournal.ui.media

import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.voicejournal.data.media.VideoProcessor
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.ui.designsystem.components.buttons.AppCircleIconButton
import dev.voicejournal.ui.designsystem.motion.MotionSpecs
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

/**
 * Video page inside [MediaViewerDialog].
 * Uses a single shared [ExoPlayer] instance bound strictly to the active page,
 * rendered into a [TextureView] so HorizontalPager swiping and vertical dismiss
 * transforms stay smooth with zero SurfaceView black-frame flicker.
 */
@Composable
fun VideoPlayerPage(
    attachment: MediaAttachment,
    exoPlayer: ExoPlayer,
    isCurrentPage: Boolean,
    isPagerSettled: Boolean = isCurrentPage,
    showControls: Boolean,
    isMuted: Boolean,
    canEdit: Boolean,
    controlsBottomPadding: androidx.compose.ui.unit.Dp = 148.dp,
    onSingleTap: () -> Unit,
    onToggleMute: () -> Unit,
    onVerticalDismissDragStart: () -> Unit,
    onVerticalDismissDrag: (Float) -> Unit,
    onVerticalDismissDragEnd: (Float) -> Unit,
    onRemoveBrokenClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = AppTheme.colors

    val videoFile = remember(attachment.uri) {
        MediaStorageManager.resolveVideoFile(context, attachment.uri)
    }
    val hasValidSource = videoFile != null || attachment.uri.startsWith("content://")

    var isPlaying by remember(attachment.id) { mutableStateOf(false) }
    var isBuffering by remember(attachment.id) { mutableStateOf(false) }
    var hasRenderedFirstFrame by remember(attachment.id) { mutableStateOf(false) }
    var hasError by remember(attachment.id) { mutableStateOf(!hasValidSource) }
    var videoAspectRatio by remember(attachment.id) { mutableFloatStateOf(16f / 9f) }
    var currentPositionMs by remember(attachment.id) { mutableLongStateOf(0L) }
    var totalDurationMs by remember(attachment.id) { mutableLongStateOf(attachment.durationMs ?: 0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekPreviewFraction by remember { mutableFloatStateOf(0f) }

    var resolvedThumb by remember(attachment.uri, attachment.thumbnailUri) {
        mutableStateOf(attachment.thumbnailUri?.takeIf { it.isNotBlank() && File(it).exists() })
    }
    LaunchedEffect(attachment.uri, resolvedThumb) {
        if (resolvedThumb == null && videoFile != null) {
            resolvedThumb = VideoProcessor.ensureThumbnail(context, attachment.uri)
        }
    }

    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnDismissStart by rememberUpdatedState(onVerticalDismissDragStart)
    val currentOnDismissDrag by rememberUpdatedState(onVerticalDismissDrag)
    val currentOnDismissEnd by rememberUpdatedState(onVerticalDismissDragEnd)
    val touchSlop = remember(density) { with(density) { 8.dp.toPx() } }

    // Pre-reset playback state cleanly when swiping away; keep decoder warm on same URI to avoid re-init jitter
    LaunchedEffect(isCurrentPage, attachment.uri) {
        if (!isCurrentPage) {
            isPlaying = false
            isSeeking = false
            seekPreviewFraction = 0f
            currentPositionMs = 0L
            hasRenderedFirstFrame = false
            return@LaunchedEffect
        }
        if (!hasValidSource) {
            hasError = true
            return@LaunchedEffect
        }
        hasError = false
        currentPositionMs = 0L
        seekPreviewFraction = 0f
        isSeeking = false

        val uri = videoFile?.let { Uri.fromFile(it) } ?: Uri.parse(attachment.uri)
        val sameLoadedMedia = exoPlayer.currentMediaItem?.localConfiguration?.uri == uri &&
            exoPlayer.playbackState != Player.STATE_IDLE

        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
        exoPlayer.volume = if (isMuted) 0f else 1f
        if (sameLoadedMedia) {
            // Already decoded & rewound at frame 0 — zero codec teardown stutter
            hasRenderedFirstFrame = false
            exoPlayer.seekTo(0L)
        } else {
            hasRenderedFirstFrame = false
            exoPlayer.stop()
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
        }
    }

    // Start playback only once the pager has settled on this page so swipe animations stay silky smooth
    LaunchedEffect(isCurrentPage, isPagerSettled, hasValidSource) {
        if (isCurrentPage && hasValidSource) {
            if (isPagerSettled) {
                exoPlayer.playWhenReady = true
                if (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.isPlaying) {
                    hasRenderedFirstFrame = true
                }
            } else {
                exoPlayer.playWhenReady = false
            }
        }
    }

    // Fallback safeguard: if an OEM decoder resumes from warm cache without re-emitting onRenderedFirstFrame,
    // reveal the TextureView cleanly once playback advances.
    LaunchedEffect(isCurrentPage, isPagerSettled, isPlaying) {
        if (isCurrentPage && isPagerSettled && isPlaying && !hasRenderedFirstFrame) {
            delay(80L)
            hasRenderedFirstFrame = true
        }
    }

    LaunchedEffect(isMuted, isCurrentPage) {
        if (isCurrentPage) {
            exoPlayer.volume = if (isMuted) 0f else 1f
        }
    }

    DisposableEffect(exoPlayer, isCurrentPage) {
        if (!isCurrentPage) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY && exoPlayer.duration > 0L) {
                    totalDurationMs = exoPlayer.duration
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    videoAspectRatio = ((videoSize.width * par) / videoSize.height.toFloat()).coerceIn(0.3f, 3.5f)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                hasError = true
                isBuffering = false
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    // Smooth playback position polling while active and playing
    LaunchedEffect(isCurrentPage, isPlaying, isSeeking) {
        while (isCurrentPage && isPlaying && !isSeeking) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) {
                totalDurationMs = exoPlayer.duration
            }
            delay(150L)
        }
    }

    val thumbRequest = remember(resolvedThumb, context) {
        resolvedThumb?.let { path ->
            ImageRequest.Builder(context)
                .data(File(path))
                .memoryCacheKey(MediaStorageManager.mediaMemoryCacheKey(path))
                .size(1080)
                .crossfade(false)
                .build()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(attachment.id) {
                detectTapGestures(onTap = { currentOnSingleTap() })
            }
            .pointerInput(attachment.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var gestureMode = VideoGestureMode.UNDECIDED
                    var totalDragX = 0f
                    var totalDragY = 0f
                    var dragStartNotified = false
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    do {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) break
                        val change = pressedChanges.first()
                        val delta = change.position - change.previousPosition
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        totalDragX += delta.x
                        totalDragY += delta.y
                        if (gestureMode == VideoGestureMode.UNDECIDED) {
                            if (abs(totalDragX) > touchSlop || abs(totalDragY) > touchSlop) {
                                gestureMode = if (abs(totalDragY) > abs(totalDragX) * 1.15f) {
                                    VideoGestureMode.DISMISS
                                } else {
                                    VideoGestureMode.PAGER
                                }
                            }
                        }
                        if (gestureMode == VideoGestureMode.DISMISS) {
                            if (!dragStartNotified) {
                                dragStartNotified = true
                                currentOnDismissStart()
                            }
                            currentOnDismissDrag(delta.y)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })

                    if (gestureMode == VideoGestureMode.DISMISS) {
                        val velocityY = velocityTracker.calculateVelocity().y
                        currentOnDismissEnd(velocityY)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (hasError) {
            BrokenVideoFallback(
                canEdit = canEdit,
                onRemoveClick = onRemoveBrokenClick
            )
        } else {
            if (isCurrentPage) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            keepScreenOn = true
                        }
                    },
                    update = { textureView ->
                        exoPlayer.setVideoTextureView(textureView)
                    },
                    onRelease = { textureView ->
                        exoPlayer.clearVideoTextureView(textureView)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(videoAspectRatio, matchHeightConstraintsFirst = false)
                )
            }

            // Crossfade poster frame away smoothly once decoder renders frame 0 (no abrupt jump or black flash)
            val posterAlpha by animateFloatAsState(
                targetValue = if (isCurrentPage && isPagerSettled && hasRenderedFirstFrame) 0f else 1f,
                animationSpec = MotionSpecs.tweenFast(),
                label = "video_poster_alpha"
            )
            if (posterAlpha > 0.01f && thumbRequest != null) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = "Video poster frame",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = posterAlpha }
                )
            }

            if (isCurrentPage && isBuffering && !hasRenderedFirstFrame) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp
                )
            }

            // Playback controls overlay (synced with viewer chrome)
            AnimatedVisibility(
                visible = showControls && isCurrentPage,
                enter = fadeIn(MotionSpecs.viewerChromeToggle()),
                exit = fadeOut(MotionSpecs.viewerChromeToggle()),
                modifier = Modifier.align(Alignment.Center)
            ) {
                AppCircleIconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            exoPlayer.play()
                        }
                    },
                    visualSize = 64.dp,
                    containerColor = Color.Black.copy(alpha = 0.68f),
                    contentColor = Color.White,
                    contentDescription = if (isPlaying) "Pause video" else "Play video"
                ) {
                    Icon(
                        imageVector = if (isPlaying) MediaViewerIcons.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // Compact inline scrub bar + mute toggle pinned neatly above the bottom filmstrip/action bar
            AnimatedVisibility(
                visible = showControls && isCurrentPage,
                enter = fadeIn(MotionSpecs.viewerChromeToggle()),
                exit = fadeOut(MotionSpecs.viewerChromeToggle()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = controlsBottomPadding, start = Spacing.SpaceLg, end = Spacing.SpaceLg)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(Radius.RadiusPill)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.SpaceMd, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                    ) {
                        val safeDuration = totalDurationMs.coerceAtLeast(1L)
                        val displayPos = if (isSeeking) {
                            (seekPreviewFraction * safeDuration).toLong()
                        } else {
                            currentPositionMs
                        }

                        Text(
                            text = VideoProcessor.formatDurationShort(displayPos),
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = Color.White
                        )

                        Slider(
                            value = if (isSeeking) seekPreviewFraction else (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                isSeeking = true
                                seekPreviewFraction = fraction
                            },
                            onValueChangeFinished = {
                                val targetMs = (seekPreviewFraction * safeDuration).toLong()
                                exoPlayer.seekTo(targetMs)
                                currentPositionMs = targetMs
                                isSeeking = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = colors.primary,
                                activeTrackColor = colors.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Text(
                            text = VideoProcessor.formatDurationShort(totalDurationMs),
                            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                            color = Color.White.copy(alpha = 0.78f)
                        )

                        AppCircleIconButton(
                            onClick = onToggleMute,
                            visualSize = 36.dp,
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White,
                            contentDescription = if (isMuted) "Unmute video" else "Mute video"
                        ) {
                            Icon(
                                imageVector = if (isMuted) MediaViewerIcons.VolumeOff else MediaViewerIcons.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrokenVideoFallback(
    canEdit: Boolean,
    onRemoveClick: (() -> Unit)?
) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.SpaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = MediaViewerIcons.Videocam,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(Spacing.SpaceMd))
        Text(
            text = "Video unavailable",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
        Text(
            text = "This video file is missing or couldn't be played.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        if (canEdit && onRemoveClick != null) {
            Spacer(modifier = Modifier.height(Spacing.SpaceMd))
            TextButton(
                onClick = onRemoveClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AppTheme.colors.error
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.IconSm)
                )
                Spacer(modifier = Modifier.width(Spacing.SpaceX2s))
                Text(
                    text = "Remove from note",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private enum class VideoGestureMode {
    UNDECIDED,
    PAGER,
    DISMISS
}
