package dev.voicejournal.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.voicejournal.MainActivity
import dev.voicejournal.R
import dev.voicejournal.domain.repository.JournalRepository
import kotlinx.coroutines.CoroutineScope
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground service keeping the process alive with a visible notification while a voice
 * note is actively recording, matching AudioPlaybackService's architecture.
 */
@AndroidEntryPoint
class AudioRecordingService : Service() {

    @Inject
    lateinit var audioRecorderManager: AudioRecorderManager

    @Inject
    lateinit var journalRepository: JournalRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeEntryId: Long = -1L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        if (intent.hasExtra(EXTRA_ENTRY_ID)) {
            val id = intent.getLongExtra(EXTRA_ENTRY_ID, -1L)
            if (id > 0L) activeEntryId = id
        }

        when (action) {
            ACTION_START, ACTION_RESUME -> {
                val notification = buildNotification(isPaused = false)
                startForegroundCompat(NOTIFICATION_ID, notification)
            }
            ACTION_PAUSE -> {
                updateNotification(isPaused = true)
            }
            ACTION_TOGGLE_PAUSE -> {
                if (audioRecorderManager.isPaused) {
                    audioRecorderManager.resumeRecording(entryId = activeEntryId)
                    updateNotification(isPaused = false)
                } else {
                    audioRecorderManager.pauseRecording(entryId = activeEntryId)
                    updateNotification(isPaused = true)
                }
            }
            ACTION_STOP_AND_SAVE -> {
                if (audioRecorderManager.hasExternalStopListener) {
                    // Live NoteDetailViewModel will stop, preserve live waveform, save & clear marker
                    audioRecorderManager.requestExternalStop()
                    stopForegroundAndSelf()
                } else {
                    // ViewModel was destroyed (e.g., AppLock unmount or app swiped): stop & persist here
                    serviceScope.launch {
                        try {
                            val marker = ActiveRecordingTracker.read(this@AudioRecordingService)
                            val finalFile = audioRecorderManager.stopRecording()
                            if (marker != null && finalFile != null && finalFile.exists()) {
                                ActiveRecordingTracker.save(
                                    this@AudioRecordingService,
                                    marker.copy(wavFilePath = finalFile.absolutePath)
                                )
                            }
                            journalRepository.refreshAndHealData()
                        } catch (_: Throwable) {
                        } finally {
                            stopForegroundAndSelf()
                        }
                    }
                }
            }
            ACTION_STOP -> {
                stopForegroundAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification(isPaused: Boolean) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, buildNotification(isPaused))
        } catch (_: Throwable) {}
    }

    private fun startForegroundCompat(id: Int, notification: Notification) {
        try {
            startForeground(
                id,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } catch (_: Throwable) {
            try {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(id, notification)
            } catch (_: Throwable) {}
        }
    }

    private fun stopForegroundAndSelf() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {}
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Voice Recording",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps active voice note recording safe in the background"
            setSound(null, null)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val resolvedEntryId = if (activeEntryId > 0L) {
            activeEntryId
        } else {
            ActiveRecordingTracker.read(this)?.entryId ?: -1L
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = "dev.voicejournal.action.OPEN_RECORDING_NOTE"
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("from_notification", true)
            if (resolvedEntryId > 0L) {
                putExtra("open_entry_id", resolvedEntryId)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, AudioRecordingService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            11,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AudioRecordingService::class.java).apply {
            action = ACTION_STOP_AND_SAVE
        }
        val stopPending = PendingIntent.getService(
            this,
            12,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val elapsedMs = (audioRecorderManager.state.value as? RecordingState.Recording)?.durationMs ?: 0L
        val statusText = if (isPaused) {
            val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
            val formatted = String.format(Locale.getDefault(), "%02d:%02d", totalSec / 60L, totalSec % 60L)
            "Recording paused · $formatted"
        } else {
            "Recording voice note…"
        }
        val toggleLabel = if (isPaused) "Resume" else "Pause"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Voice Journal")
            .setContentText(statusText)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setWhen(System.currentTimeMillis() - elapsedMs)
            .setShowWhen(!isPaused)
            .setUsesChronometer(!isPaused)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, "Stop & Keep", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "voice_journal_recording"
        const val NOTIFICATION_ID = 2002
        const val ACTION_START = "dev.voicejournal.action.START_RECORDING"
        const val ACTION_PAUSE = "dev.voicejournal.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "dev.voicejournal.action.RESUME_RECORDING"
        const val ACTION_TOGGLE_PAUSE = "dev.voicejournal.action.TOGGLE_PAUSE_RECORDING"
        const val ACTION_STOP_AND_SAVE = "dev.voicejournal.action.STOP_AND_SAVE_RECORDING"
        const val ACTION_STOP = "dev.voicejournal.action.STOP_RECORDING"
        const val EXTRA_ENTRY_ID = "extra_recording_entry_id"

        fun start(context: Context, entryId: Long) {
            val intent = Intent(context, AudioRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ENTRY_ID, entryId)
            }
            try {
                context.startForegroundService(intent)
            } catch (_: Throwable) {}
        }

        fun updatePaused(context: Context, isPaused: Boolean, entryId: Long) {
            val intent = Intent(context, AudioRecordingService::class.java).apply {
                action = if (isPaused) ACTION_PAUSE else ACTION_RESUME
                putExtra(EXTRA_ENTRY_ID, entryId)
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {}
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java)
            try {
                context.stopService(intent)
            } catch (_: Throwable) {}
        }
    }
}
