package dev.voicejournal.data.backup.auto

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutoBackupScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        const val UNIQUE_PERIODIC_WORK = "voicejournal_auto_backup_periodic"
        const val UNIQUE_IMMEDIATE_WORK = "voicejournal_auto_backup_immediate"
    }

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    fun scheduleDaily(replaceExisting: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
            AutoBackupDefaults.INTERVAL_HOURS,
            TimeUnit.HOURS
        )
            .setInitialDelay(AutoBackupDefaults.INTERVAL_HOURS, TimeUnit.HOURS)
            .setInputData(workDataOf(AutoBackupWorker.KEY_IS_PERIODIC to true))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()

        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        workManager.enqueueUniquePeriodicWork(UNIQUE_PERIODIC_WORK, policy, request)
    }

    fun triggerImmediateBackup() {
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniqueWork(UNIQUE_IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll() {
        workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
        workManager.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK)
    }

    fun observeIsRunning(): Flow<Boolean> {
        val periodic = workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_PERIODIC_WORK)
            .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }
        val immediate = workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_IMMEDIATE_WORK)
            .map { infos ->
                infos.any {
                    it.state == WorkInfo.State.RUNNING ||
                        (it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 0)
                }
            }
        return combine(periodic, immediate) { p, i -> p || i }.distinctUntilChanged()
    }
}
