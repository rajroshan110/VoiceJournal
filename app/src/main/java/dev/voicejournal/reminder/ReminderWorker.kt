package dev.voicejournal.reminder

import android.content.Context
import android.util.Log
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

    companion object {
        private const val TAG = "ReminderWorker"
    }

    override suspend fun doWork(): Result {
        val config = userPreferencesManager.reminderConfig.first()
        if (!config.enabled) {
            Log.d(TAG, "Reminder disabled; skipping")
            return Result.success()
        }

        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val isAllowedDay = today in config.activeDays
        val shouldSkip = if (!isAllowedDay) {
            Log.d(TAG, "Today (dayOfWeek=$today) is not an active reminder day; skipping")
            true
        } else if (config.smartSkipIfJournaledToday) {
            val (startOfDay, endOfDay) = computeTodayBoundsMillis()
            val countToday = journalEntryDao.countEntriesCreatedBetween(startOfDay, endOfDay)
            if (countToday > 0) {
                Log.d(TAG, "Found $countToday published entry(s) today; smart-skipping reminder")
            }
            countToday > 0
        } else {
            false
        }

        if (!shouldSkip) {
            Log.d(TAG, "Posting daily reminder notification")
            reminderNotifier.showReminder(config.hour)
        }

        // Always chain the next matching day/time occurrence
        reminderScheduler.scheduleNext(config)
        return Result.success()
    }
}
