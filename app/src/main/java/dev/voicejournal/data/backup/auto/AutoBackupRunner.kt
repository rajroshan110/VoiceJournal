package dev.voicejournal.data.backup.auto

import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import dev.voicejournal.data.backup.ExportManager
import dev.voicejournal.data.backup.crypto.BackupCrypto
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AutoBackupOutcome {
    data class Success(val fileName: String, val deletedCount: Int) : AutoBackupOutcome
    data object SkippedDisabled : AutoBackupOutcome
    data object SkippedRecent : AutoBackupOutcome
    data class Failure(
        val status: AutoBackupStatus,
        val userMessage: String,
        val isRetryable: Boolean
    ) : AutoBackupOutcome
}

@Singleton
class AutoBackupRunner @Inject constructor(
    private val userPreferencesManager: UserPreferencesManager,
    private val secretStore: AutoBackupSecretStore,
    private val folderStorage: AutoBackupFolderStorage,
    private val exportManager: ExportManager,
    private val notifier: AutoBackupNotifier
) {
    private val retentionPolicy = AutoBackupRetentionPolicy()
    private val runMutex = Mutex()

    suspend fun runOnce(
        notifyOnRetryableFailure: Boolean = true,
        isPeriodic: Boolean = false
    ): AutoBackupOutcome {
        return runMutex.withLock {
            runOnceLocked(notifyOnRetryableFailure, isPeriodic)
        }
    }

    private suspend fun runOnceLocked(
        notifyOnRetryableFailure: Boolean,
        isPeriodic: Boolean
    ): AutoBackupOutcome {
        val nowMs = System.currentTimeMillis()
        val config = userPreferencesManager.autoBackupConfig.first()
        if (!config.enabled) {
            return AutoBackupOutcome.SkippedDisabled
        }
        if (isPeriodic && config.lastSuccessAtMs > 0L && (nowMs - config.lastSuccessAtMs) < AutoBackupDefaults.MIN_PERIODIC_GAP_MS) {
            return AutoBackupOutcome.SkippedRecent
        }

        val folderUriStr = config.folderUriString
        if (folderUriStr.isNullOrBlank()) {
            val msg = "Choose a backup folder to continue."
            return fail(
                status = AutoBackupStatus.ERROR_NO_FOLDER,
                message = msg,
                timestampMs = nowMs,
                isRetryable = false,
                shouldNotify = true
            )
        }

        val treeUri = Uri.parse(folderUriStr)
        if (!folderStorage.hasPersistedReadWritePermission(treeUri)) {
            val msg = "Folder access lost. Reconnect your backup folder."
            return fail(
                status = AutoBackupStatus.ERROR_PERMISSION_REVOKED,
                message = msg,
                timestampMs = nowMs,
                isRetryable = false,
                shouldNotify = true
            )
        }

        val isEncrypted = userPreferencesManager.isEncryptBackupEnabled.first()
        var passphrase: CharArray? = null
        if (isEncrypted) {
            val encryptedPassphrase = userPreferencesManager.getAutoBackupPassphraseEncrypted()
            if (encryptedPassphrase.isNullOrBlank()) {
                val msg = "Set a password to resume backups."
                return fail(
                    status = AutoBackupStatus.ERROR_PASSWORD_REQUIRED,
                    message = msg,
                    timestampMs = nowMs,
                    isRetryable = false,
                    shouldNotify = true
                )
            }
            passphrase = try {
                secretStore.decrypt(encryptedPassphrase)
            } catch (_: AutoBackupKeyInvalidatedException) {
                userPreferencesManager.setAutoBackupPassphraseEncrypted(null)
                val msg = "Re-enter your password to resume backups."
                return fail(
                    status = AutoBackupStatus.ERROR_KEYSTORE_INVALIDATED,
                    message = msg,
                    timestampMs = nowMs,
                    isRetryable = false,
                    shouldNotify = true
                )
            }
        }

        val fileName = retentionPolicy.buildFileName(nowMs, encrypted = isEncrypted)
        val mimeType = if (isEncrypted) "application/octet-stream" else "application/zip"
        var createdUri: Uri? = null

        return try {
            createdUri = folderStorage.createBackupDocument(treeUri, fileName, mimeType)
            val exportResult = exportManager.exportToUri(createdUri, passphrase)
            if (exportResult.isFailure) {
                val err = exportResult.exceptionOrNull()
                folderStorage.deleteDocumentUri(createdUri)
                return handleExportException(err, nowMs, notifyOnRetryableFailure)
            }

            // Cleanup runs strictly AFTER the new export finishes successfully.
            val newDocId = try {
                DocumentsContract.getDocumentId(createdUri)
            } catch (_: Exception) {
                null
            }
            val deletedCount = pruneOldBackups(treeUri, newDocId, nowMs)

            userPreferencesManager.recordAutoBackupResult(
                status = AutoBackupStatus.SUCCESS,
                timestampMs = nowMs,
                errorMessage = null,
                fileName = fileName,
                deletedCount = deletedCount
            )
            notifier.clearFailureNotification()
            AutoBackupOutcome.Success(fileName = fileName, deletedCount = deletedCount)
        } catch (e: Exception) {
            if (createdUri != null) {
                folderStorage.deleteDocumentUri(createdUri)
            }
            handleExportException(e, nowMs, notifyOnRetryableFailure)
        } finally {
            BackupCrypto.wipeCharArray(passphrase)
        }
    }

    private suspend fun pruneOldBackups(
        treeUri: Uri,
        newlyCreatedDocumentId: String?,
        nowMs: Long
    ): Int {
        return try {
            val files = folderStorage.listChildFiles(treeUri)
            val toDelete = retentionPolicy.selectForDeletion(
                files = files,
                newlyCreatedDocumentId = newlyCreatedDocumentId,
                nowMs = nowMs,
                retentionMs = AutoBackupDefaults.RETENTION_MILLIS
            )
            var deleted = 0
            toDelete.forEach { file ->
                if (folderStorage.deleteDocument(treeUri, file.documentId)) {
                    deleted++
                }
            }
            deleted
        } catch (e: Exception) {
            Log.w("AutoBackup", "Retention cleanup skipped due to error: ${e.javaClass.simpleName}")
            0
        }
    }

    private suspend fun handleExportException(
        err: Throwable?,
        timestampMs: Long,
        notifyOnRetryableFailure: Boolean
    ): AutoBackupOutcome.Failure {
        val rawMsg = err?.localizedMessage?.lowercase().orEmpty()
        Log.e("AutoBackup", "Auto-backup export failed: ${err?.javaClass?.simpleName}")
        return when {
            err is SecurityException || rawMsg.contains("permission") -> fail(
                status = AutoBackupStatus.ERROR_PERMISSION_REVOKED,
                message = "Folder access lost. Reconnect your backup folder.",
                timestampMs = timestampMs,
                isRetryable = false,
                shouldNotify = true
            )
            rawMsg.contains("enospc") || rawMsg.contains("no space left") || rawMsg.contains("storage") -> fail(
                status = AutoBackupStatus.ERROR_STORAGE,
                message = "Not enough storage space to back up.",
                timestampMs = timestampMs,
                isRetryable = true,
                shouldNotify = notifyOnRetryableFailure
            )
            err is IOException -> fail(
                status = AutoBackupStatus.ERROR_FAILED,
                message = "Backup failed. Will retry automatically.",
                timestampMs = timestampMs,
                isRetryable = true,
                shouldNotify = notifyOnRetryableFailure
            )
            else -> fail(
                status = AutoBackupStatus.ERROR_FAILED,
                message = "Backup failed. Check your backup folder.",
                timestampMs = timestampMs,
                isRetryable = true,
                shouldNotify = notifyOnRetryableFailure
            )
        }
    }

    private suspend fun fail(
        status: AutoBackupStatus,
        message: String,
        timestampMs: Long,
        isRetryable: Boolean,
        shouldNotify: Boolean
    ): AutoBackupOutcome.Failure {
        userPreferencesManager.recordAutoBackupResult(
            status = status,
            timestampMs = timestampMs,
            errorMessage = message
        )
        if (shouldNotify) {
            notifier.notifyFailure(status, message)
        }
        return AutoBackupOutcome.Failure(
            status = status,
            userMessage = message,
            isRetryable = isRetryable
        )
    }
}
