package dev.voicejournal.data.backup.v1.dto

enum class BackupErrorType {
    NONE,
    PASSWORD_REQUIRED,
    WRONG_PASSWORD,
    UNSUPPORTED_ENCRYPTION,
    CORRUPTED,
    UNSUPPORTED_VERSION,
    INTEGRITY_FAILED,
    INSUFFICIENT_STORAGE,
    UNKNOWN
}

data class RestoreStats(
    val entriesRestored: Int,
    val tagsRestored: Int,
    val attachmentsRestored: Int,
    val mediaFilesRestored: Int
)

data class ImportResult(
    val success: Boolean,
    val validationErrors: List<String> = emptyList(),
    val stats: RestoreStats = RestoreStats(0, 0, 0, 0),
    val errorType: BackupErrorType = BackupErrorType.NONE
)
