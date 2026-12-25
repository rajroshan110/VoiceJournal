package dev.voicejournal.reminder

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.dao.JournalEntryDao
import kotlinx.coroutines.flow.first
import java.util.Calendar

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val userPreferencesManager: UserPreferencesManager,
    private val journalEntryDao: JournalEntryDao,
    private val reminderNotifier: ReminderNotifier,
    private val reminderScheduler: ReminderScheduler
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val config = userPreferencesManager.reminderConfig.first()
        if (!config.enabled) {
            return Result.success()
        }

        val shouldSkip = if (config.smartSkipIfJournaledToday) {
            val startOfDay = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val endOfDay = startOfDay + 24L * 60L * 60L * 1000L
            journalEntryDao.countEntriesCreatedBetween(startOfDay, endOfDay) > 0
        } else {
            false
        }

        if (!shouldSkip) {
            reminderNotifier.showReminder(config.hour)
        }

        // Always chain the next matching day/time occurrence
        reminderScheduler.scheduleNext(config)
        return Result.success()
    }
}
