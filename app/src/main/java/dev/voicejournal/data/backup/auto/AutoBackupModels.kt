package dev.voicejournal.data.backup.auto

enum class AutoBackupStatus {
    IDLE,
    SUCCESS,
    ERROR_NO_FOLDER,
    ERROR_PERMISSION_REVOKED,
    ERROR_PASSWORD_REQUIRED,
    ERROR_KEYSTORE_INVALIDATED,
    ERROR_STORAGE,
    ERROR_FAILED
}

data class AutoBackupConfig(
    val enabled: Boolean = false,
    val folderUriString: String? = null,
    val folderDisplayName: String? = null,
    val hasSavedPassphrase: Boolean = false,
    val lastRunAtMs: Long = 0L,
    val lastSuccessAtMs: Long = 0L,
    val lastStatus: AutoBackupStatus = AutoBackupStatus.IDLE,
    val lastErrorMessage: String? = null,
    val lastFileName: String? = null,
    val lastDeletedCount: Int = 0
)

object AutoBackupDefaults {
    const val AUTO_BACKUP_PREFIX = "VoiceJournal_AutoBackup_"
    const val RETENTION_DAYS = 3L
    const val RETENTION_MILLIS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    const val INTERVAL_HOURS = 24L
    const val MIN_PERIODIC_GAP_MS = 60L * 60L * 1000L // 1 hour guard against duplicate scheduled runs
    const val MAX_RETRY_ATTEMPTS = 3
    const val NOTIFICATION_CHANNEL_ID = "auto_backup_alerts"
    const val NOTIFICATION_ID = 4201
}
