package dev.voicejournal.data.backup.auto

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val runner: AutoBackupRunner
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_IS_PERIODIC = "is_periodic"
    }

    override suspend fun doWork(): Result {
        val isPeriodic = inputData.getBoolean(KEY_IS_PERIODIC, false)
        val isFinalAttempt = (runAttemptCount + 1) >= AutoBackupDefaults.MAX_RETRY_ATTEMPTS
        return when (
            val outcome = runner.runOnce(
                notifyOnRetryableFailure = isFinalAttempt,
                isPeriodic = isPeriodic
            )
        ) {
            is AutoBackupOutcome.Success,
            AutoBackupOutcome.SkippedDisabled,
            AutoBackupOutcome.SkippedRecent -> Result.success()
            is AutoBackupOutcome.Failure -> {
                if (outcome.isRetryable && !isFinalAttempt) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        }
    }
}
