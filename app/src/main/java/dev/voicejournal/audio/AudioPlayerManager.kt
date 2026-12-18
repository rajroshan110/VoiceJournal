package dev.voicejournal.audio

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

sealed class PlayerState {
    object Idle : PlayerState()
    data class Playing(val entryId: Long?, val currentPosition: Long, val totalDuration: Long, val audioPath: String? = null) : PlayerState()
    data class Paused(val entryId: Long?, val currentPosition: Long, val totalDuration: Long, val audioPath: String? = null) : PlayerState()
    object Ended : PlayerState()
    data class Error(val message: String, val timestamp: Long = System.currentTimeMillis()) : PlayerState()
}

@OptIn(UnstableApi::class)
class AudioPlayerManager(private val context: Context) {
    private var exoPlayer: ExoPlayer? = null
    private val _playbackState = MutableStateFlow<PlayerState>(PlayerState.Idle)
    val playbackState: StateFlow<PlayerState> = _playbackState

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed

    private var progressJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var currentTitle: String = "Voice Note Playback"
    var currentEntryId: Long? = null
        private set
    var currentAudioPath: String? = null
        private set

    @Volatile private var pendingSeekTargetMs: Long? = null
    @Volatile private var pendingSeekGuardUntilNs: Long = 0L

    private fun isSeekGuardActive(reportedPositionMs: Long, isReady: Boolean = true): Boolean {
        val target = pendingSeekTargetMs ?: return false
        if (System.nanoTime() > pendingSeekGuardUntilNs) {
            pendingSeekTargetMs = null
            return false
        }
        if (isReady && kotlin.math.abs(reportedPositionMs - target) <= 450L) {
            pendingSeekTargetMs = null
            return false
        }
        return true
    }

    private fun effectivePosition(player: Player): Long {
        val raw = player.currentPosition
        val isReady = player.playbackState == Player.STATE_READY
        return if (isSeekGuardActive(raw, isReady)) (pendingSeekTargetMs ?: raw) else raw
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            when (playbackState) {
                Player.STATE_ENDED -> {
                    _playbackState.value = PlayerState.Ended
                    progressJob?.cancel()
                    AudioPlaybackService.stop(context)
                }
                Player.STATE_READY -> {
                    if (!player.playWhenReady && !player.isPlaying && player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                        val dur = player.duration.coerceAtLeast(0)
                        _playbackState.value = PlayerState.Paused(currentEntryId, effectivePosition(player), dur, currentAudioPath)
                        progressJob?.cancel()
                        AudioPlaybackService.updateState(context, false, currentTitle, currentEntryId)
                    } else if (player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                        handlePlaybackSuppression(player.playbackSuppressionReason)
                    }
                }
                Player.STATE_IDLE -> {
                    val error = player.playerError
                    if (error != null) {
                        handlePlayerError(error)
                    }
                }
                Player.STATE_BUFFERING -> {
                    if (player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                        handlePlaybackSuppression(player.playbackSuppressionReason)
                    }
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val player = exoPlayer ?: return
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) return
            if (!playWhenReady && !player.isPlaying) {
                val dur = player.duration.coerceAtLeast(0)
                _playbackState.value = PlayerState.Paused(currentEntryId, effectivePosition(player), dur, currentAudioPath)
                progressJob?.cancel()
                AudioPlaybackService.updateState(context, false, currentTitle, currentEntryId)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val player = exoPlayer ?: return
            val dur = player.duration.coerceAtLeast(0)
            if (isPlaying) {
                _playbackState.value = PlayerState.Playing(currentEntryId, effectivePosition(player), dur, currentAudioPath)
                startProgressTracking()
                AudioPlaybackService.updateState(context, true, currentTitle, currentEntryId)
            } else {
                if (player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) return
                if (player.playWhenReady && player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    // Momentary seek/skip re-buffering while playing; keep Playing UI steady
                    return
                }
                _playbackState.value = PlayerState.Paused(currentEntryId, effectivePosition(player), dur, currentAudioPath)
                progressJob?.cancel()
                AudioPlaybackService.updateState(context, false, currentTitle, currentEntryId)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            // Media3 fires DISCONTINUITY_REASON_SEEK synchronously before async renderer flush;
            // keep pendingSeekTargetMs active until player.currentPosition converges or timeout expires.
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            handlePlaybackSuppression(playbackSuppressionReason)
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlayerError(error)
        }
    }

    private fun handlePlaybackSuppression(reason: Int) {
        if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
            exoPlayer?.let { player ->
                val dur = player.duration.coerceAtLeast(0)
                _playbackState.value = PlayerState.Paused(currentEntryId, effectivePosition(player), dur, currentAudioPath)
            }
            progressJob?.cancel()
            AudioPlaybackService.updateState(context, false, currentTitle, currentEntryId)
            return
        }
        if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            val errorMessage = when (reason) {
                Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT ->
                    "Audio output is currently unavailable."
                else ->
                    "Audio playback paused by system."
            }
            _playbackState.value = PlayerState.Error(errorMessage)
            progressJob?.cancel()
            AudioPlaybackService.stop(context)
            try {
                exoPlayer?.pause()
            } catch (ignored: Throwable) {}
        }
    }

    private fun handlePlayerError(error: PlaybackException) {
        val msg = when (error.errorCode) {
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ->
                "Audio output is in use by another app or phone call."
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ->
                "Audio output unavailable."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Audio file does not exist or was deleted."
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "Corrupt audio file or unsupported audio format."
            else ->
                "Playback error: ${error.message ?: "Audio playback failed"}"
        }
        _playbackState.value = PlayerState.Error(msg)
        progressJob?.cancel()
        AudioPlaybackService.stop(context)
    }


    val currentPosition: Long
        get() = exoPlayer?.currentPosition ?: 0L

    val duration: Long
        get() = exoPlayer?.duration?.coerceAtLeast(0) ?: -1L

    fun play(
        audioPath: String,
        title: String = "Voice Note Playback",
        entryId: Long? = null,
        initialSeekMs: Long = 0L,
        playbackSpeed: Float = 1.0f
    ) {
        if (audioPath.isEmpty()) {
            _playbackState.value = PlayerState.Error("Audio path is empty")
            return
        }

        val audioFile = if (audioPath.startsWith("/")) File(audioPath) else null
        if (audioFile != null && (!audioFile.exists() || audioFile.length() == 0L)) {
            _playbackState.value = PlayerState.Error("Audio file does not exist or is empty")
            return
        }

        // Cancel progress tracking and stop existing playback before switching audio paths
        progressJob?.cancel()
        try {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
        } catch (ignored: Exception) {}

        currentTitle = title.ifBlank { "Voice Note Playback" }
        currentEntryId = entryId
        currentAudioPath = audioPath

        val mediaUri: Uri = if (audioFile != null) {
            Uri.fromFile(audioFile)
        } else {
            Uri.parse(audioPath)
        }

        if (exoPlayer == null) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()

            val extractorsFactory = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)

            exoPlayer = ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(context, extractorsFactory))
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build().apply {
                    setSeekParameters(SeekParameters.EXACT)
                    addListener(playerListener)
                }
        }

        // Start the foreground service notification first
        AudioPlaybackService.start(context, currentTitle, currentEntryId)

        val clampedSpeed = playbackSpeed.coerceIn(0.5f, 3.0f)
        _playbackSpeed.value = clampedSpeed
        if (initialSeekMs > 0L) {
            pendingSeekTargetMs = initialSeekMs
            pendingSeekGuardUntilNs = System.nanoTime() + 1_200_000_000L
        } else {
            pendingSeekTargetMs = null
        }

        try {
            exoPlayer?.apply {
                setMediaItem(MediaItem.fromUri(mediaUri))
                setPlaybackSpeed(clampedSpeed)
                if (initialSeekMs > 0L) {
                    seekTo(initialSeekMs)
                }
                prepare()
                playWhenReady = true
            }
        } catch (e: Exception) {
            _playbackState.value = PlayerState.Error(e.message ?: "Failed to start audio playback")
            progressJob?.cancel()
            AudioPlaybackService.stop(context)
        }
    }

    private fun startProgressTracking() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                exoPlayer?.let { player ->
                    val duration = player.duration.coerceAtLeast(0)
                    val rawPos = player.currentPosition
                    val isReady = player.playbackState == Player.STATE_READY
                    if (player.isPlaying && !isSeekGuardActive(rawPos, isReady)) {
                        _playbackState.value = PlayerState.Playing(currentEntryId, rawPos, duration, currentAudioPath)
                    }
                }
                delay(60)
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _playbackSpeed.value = clamped
        try {
            exoPlayer?.setPlaybackSpeed(clamped)
        } catch (_: Exception) {}
    }

    fun cyclePlaybackSpeed(): Float {
        val next = when {
            _playbackSpeed.value < 1.1f -> 1.25f
            _playbackSpeed.value < 1.4f -> 1.5f
            _playbackSpeed.value < 1.65f -> 1.75f
            _playbackSpeed.value < 1.9f -> 2.0f
            else -> 1.0f
        }
        setPlaybackSpeed(next)
        return next
    }

    fun togglePlayPause() {
        exoPlayer?.let { player ->
            if (player.isPlaying) {
                pause()
            } else {
                resume()
            }
        }
    }

    fun skipForward(offsetMs: Long = 5000L, fallbackDurationMs: Long = 0L): Long? {
        val player = exoPlayer ?: return null
        val maxDur = player.duration.takeIf { it > 0L }
            ?: fallbackDurationMs.takeIf { it > 0L }
            ?: Long.MAX_VALUE
        val base = effectivePosition(player)
        val target = (base + offsetMs).coerceAtMost(maxDur)
        seekTo(target)
        return target
    }

    fun skipBackward(offsetMs: Long = 5000L): Long? {
        val player = exoPlayer ?: return null
        val base = effectivePosition(player)
        val target = (base - offsetMs).coerceAtLeast(0L)
        seekTo(target)
        return target
    }

    fun pause() {
        try {
            exoPlayer?.pause()
        } catch (ignored: Exception) {}
        exoPlayer?.let { player ->
            val dur = player.duration.coerceAtLeast(0)
            _playbackState.value = PlayerState.Paused(currentEntryId, effectivePosition(player), dur, currentAudioPath)
        }
        AudioPlaybackService.updateState(context, false, currentTitle, currentEntryId)
    }

    fun resume() {
        try {
            exoPlayer?.play()
        } catch (e: Exception) {
            _playbackState.value = PlayerState.Error(e.message ?: "Failed to resume audio playback")
            AudioPlaybackService.stop(context)
            return
        }

        exoPlayer?.let { player ->
            if (player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                handlePlaybackSuppression(player.playbackSuppressionReason)
            } else if (player.isPlaying) {
                val dur = player.duration.coerceAtLeast(0)
                _playbackState.value = PlayerState.Playing(currentEntryId, effectivePosition(player), dur, currentAudioPath)
                AudioPlaybackService.updateState(context, true, currentTitle, currentEntryId)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val duration = exoPlayer?.duration?.takeIf { it > 0 } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, duration)
        pendingSeekTargetMs = clamped
        pendingSeekGuardUntilNs = System.nanoTime() + 1_200_000_000L
        try {
            exoPlayer?.seekTo(clamped)
        } catch (ignored: Exception) {}
        exoPlayer?.let { player ->
            val safeDur = player.duration.coerceAtLeast(0)
            val keepPlaying = player.isPlaying || (player.playWhenReady && _playbackState.value is PlayerState.Playing)
            if (keepPlaying) {
                _playbackState.value = PlayerState.Playing(currentEntryId, clamped, safeDur, currentAudioPath)
            } else if (_playbackState.value !is PlayerState.Error) {
                _playbackState.value = PlayerState.Paused(currentEntryId, clamped, safeDur, currentAudioPath)
            }
        }
    }

    fun clearError() {
        if (_playbackState.value is PlayerState.Error) {
            _playbackState.value = PlayerState.Idle
        }
    }

    fun stop() {
        try {
            exoPlayer?.stop()
        } catch (ignored: Exception) {}
        pendingSeekTargetMs = null
        pendingSeekGuardUntilNs = 0L
        _playbackSpeed.value = 1.0f
        currentEntryId = null
        currentAudioPath = null
        _playbackState.value = PlayerState.Idle
        progressJob?.cancel()
        AudioPlaybackService.stop(context)
    }

    fun release() {
        try {
            exoPlayer?.release()
        } catch (ignored: Exception) {}
        exoPlayer = null
        pendingSeekTargetMs = null
        pendingSeekGuardUntilNs = 0L
        _playbackSpeed.value = 1.0f
        currentEntryId = null
        currentAudioPath = null
        _playbackState.value = PlayerState.Idle
        progressJob?.cancel()
        AudioPlaybackService.stop(context)
    }
}
