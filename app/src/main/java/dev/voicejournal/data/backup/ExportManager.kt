package dev.voicejournal.data.backup

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.backup.crypto.BackupCrypto
import dev.voicejournal.data.backup.v1.BackupExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupExporter: BackupExporter
) {

    suspend fun exportData(
        outputZipFile: File,
        passphrase: CharArray? = null,
        onProgress: ((String) -> Unit)? = null
    ): Result<File> {
        return try {
            backupExporter.exportToFile(outputZipFile, onProgress, passphrase)
        } finally {
            BackupCrypto.wipeCharArray(passphrase)
        }
    }

    suspend fun exportToUri(
        targetUri: Uri,
        passphrase: CharArray? = null,
        onProgress: ((String) -> Unit)? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            runCatching {
                context.contentResolver.openOutputStream(targetUri)?.use { os ->
                    val result = backupExporter.exportToStream(os, onProgress, passphrase)
                    if (result.isFailure) {
                        throw result.exceptionOrNull() ?: Exception("Export failed")
                    }
                } ?: throw IllegalStateException("Could not open output stream for URI: $targetUri")
            }
        } finally {
            BackupCrypto.wipeCharArray(passphrase)
        }
    }
}
