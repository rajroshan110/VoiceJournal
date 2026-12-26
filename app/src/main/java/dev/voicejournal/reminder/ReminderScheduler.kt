package dev.voicejournal.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val UNIQUE_REMINDER_WORK = "voicejournal_daily_reminder"
    }

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    fun scheduleNext(config: ReminderConfig, replaceExisting: Boolean = true) {
        val delayMs = computeNextReminderDelayMs(config)
        if (delayMs == null) {
            cancel()
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        workManager.enqueueUniqueWork(UNIQUE_REMINDER_WORK, policy, request)
    }

    fun cancel() {
        workManager.cancelUniqueWork(UNIQUE_REMINDER_WORK)
    }
}
