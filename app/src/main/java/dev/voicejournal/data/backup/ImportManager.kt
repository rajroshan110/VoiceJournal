package dev.voicejournal.data.backup

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.backup.v1.BackupImporter
import dev.voicejournal.data.backup.v1.dto.ImportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupImporter: BackupImporter
) {

    suspend fun isEncryptedUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        backupImporter.isEncryptedUri(uri)
    }

    suspend fun isEncryptedFile(file: File): Boolean = withContext(Dispatchers.IO) {
        backupImporter.isEncryptedFile(file)
    }

    suspend fun importData(
        sourceFile: File,
        passphrase: CharArray? = null,
        onProgress: ((String) -> Unit)? = null
    ): Result<Int> {
        val importResult = backupImporter.importFromFile(sourceFile, onProgress, passphrase)
        return if (importResult.success) {
            Result.success(importResult.stats.entriesRestored)
        } else {
            Result.failure(Exception(importResult.validationErrors.joinToString("; ")))
        }
    }

    suspend fun importFromUri(
        uri: Uri,
        passphrase: CharArray? = null,
        onProgress: ((String) -> Unit)? = null
    ): ImportResult {
        return backupImporter.importFromUri(uri, onProgress, passphrase)
    }
}
