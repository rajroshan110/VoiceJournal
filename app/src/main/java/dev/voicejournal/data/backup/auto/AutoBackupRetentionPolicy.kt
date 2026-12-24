package dev.voicejournal.data.backup.auto

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RemoteBackupFile(
    val documentId: String,
    val displayName: String,
    val mimeType: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long
) {
    val isDirectory: Boolean
        get() = mimeType == MIME_TYPE_DIR

    companion object {
        const val MIME_TYPE_DIR = "vnd.android.document/directory"
    }
}

/**
 * Pure JVM retention policy for automatic backups.
 *
 * Guarantees:
 * - Only matches `VoiceJournal_AutoBackup_yyyyMMdd_HHmmss[ (n)].(vjbackup.zip|vjbackup.enc)`.
 * - Manual backups (`VoiceJournal_Backup_*`) and unrelated user files are never touched.
 * - Never deletes [newlyCreatedDocumentId].
 * - Always keeps at least the newest valid (non-empty) backup, even if older than [retentionMs].
 */
class AutoBackupRetentionPolicy {

    companion object {
        private val TIMESTAMP_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

        private val AUTO_BACKUP_REGEX = Regex(
            """^${AutoBackupDefaults.AUTO_BACKUP_PREFIX}(\d{8}_\d{6})(?: \(\d+\))?\.(vjbackup\.zip|vjbackup\.enc)$"""
        )
    }

    fun buildFileName(timestampMs: Long, encrypted: Boolean): String {
        val stamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestampMs), ZoneOffset.UTC)
            .format(TIMESTAMP_FORMATTER)
        val ext = if (encrypted) "vjbackup.enc" else "vjbackup.zip"
        return "${AutoBackupDefaults.AUTO_BACKUP_PREFIX}$stamp.$ext"
    }

    fun isAutoBackupFileName(displayName: String): Boolean =
        AUTO_BACKUP_REGEX.matches(displayName)

    fun resolveTimestampMs(file: RemoteBackupFile): Long {
        val match = AUTO_BACKUP_REGEX.matchEntire(file.displayName)
        if (match != null) {
            val stampStr = match.groupValues[1]
            try {
                return LocalDateTime.parse(stampStr, TIMESTAMP_FORMATTER)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            } catch (_: Exception) {
                // Fall back to provider timestamp below.
            }
        }
        return file.lastModifiedMs
    }

    fun selectForDeletion(
        files: List<RemoteBackupFile>,
        newlyCreatedDocumentId: String?,
        nowMs: Long,
        retentionMs: Long = AutoBackupDefaults.RETENTION_MILLIS
    ): List<RemoteBackupFile> {
        val candidates = files.filter { !it.isDirectory && isAutoBackupFileName(it.displayName) }
        if (candidates.isEmpty()) return emptyList()

        val sortedNewestFirst = candidates.sortedByDescending { resolveTimestampMs(it) }

        val protectedIds = mutableSetOf<String>()
        if (!newlyCreatedDocumentId.isNullOrBlank()) {
            protectedIds.add(newlyCreatedDocumentId)
        }

        // Always keep at least the newest valid (non-empty) backup.
        val newestValid = sortedNewestFirst.firstOrNull {
            it.sizeBytes > 0L || it.documentId == newlyCreatedDocumentId
        }
        if (newestValid != null) {
            protectedIds.add(newestValid.documentId)
        }

        return sortedNewestFirst.filter { file ->
            if (file.documentId in protectedIds) return@filter false
            val fileTime = resolveTimestampMs(file)
            if (fileTime <= 0L) return@filter false
            (nowMs - fileTime) >= retentionMs
        }
    }
}
