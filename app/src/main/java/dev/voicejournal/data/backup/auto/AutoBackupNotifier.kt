package dev.voicejournal.data.backup.auto

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.MainActivity
import dev.voicejournal.R
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutoBackupNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(AutoBackupDefaults.NOTIFICATION_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            AutoBackupDefaults.NOTIFICATION_CHANNEL_ID,
            "Automatic Backup Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when a scheduled automatic backup needs attention."
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyFailure(status: AutoBackupStatus, detailMessage: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel()

        val title = when (status) {
            AutoBackupStatus.ERROR_NO_FOLDER,
            AutoBackupStatus.ERROR_PERMISSION_REVOKED -> "Automatic Backup Needs Folder Access"
            AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
            AutoBackupStatus.ERROR_KEYSTORE_INVALIDATED -> "Automatic Backup Needs Password"
            AutoBackupStatus.ERROR_STORAGE -> "Automatic Backup Failed (Storage)"
            else -> "Automatic Backup Failed"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, AutoBackupDefaults.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detailMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detailMessage))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(AutoBackupDefaults.NOTIFICATION_ID, notification)
    }

    fun clearFailureNotification() {
        NotificationManagerCompat.from(context).cancel(AutoBackupDefaults.NOTIFICATION_ID)
    }
}
