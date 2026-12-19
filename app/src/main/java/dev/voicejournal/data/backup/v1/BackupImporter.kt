package dev.voicejournal.data.backup.v1

import android.content.Context
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.BuildConfig
import dev.voicejournal.data.backup.crypto.BackupCrypto
import dev.voicejournal.data.backup.crypto.BackupEncryptionFormatException
import dev.voicejournal.data.backup.crypto.BackupWrongPasswordException
import dev.voicejournal.data.backup.v1.dto.BackupErrorType
import dev.voicejournal.data.backup.v1.dto.ImportResult
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val prefsManager: UserPreferencesManager
) {

    private companion object {
        const val MAX_ENCRYPTED_TRAILER_BYTES = 50L * 1024 * 1024 // 50 MB ZIP central directory safety cap
    }

    private val unpacker = BackupUnpacker(context)
    private val validator = BackupValidator()
    private val restorer = BackupRestorer(context, database, prefsManager)

    fun isEncryptedFile(file: File): Boolean = BackupCrypto.isEncryptedFile(file)

    fun isEncryptedUri(uri: Uri): Boolean = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BackupCrypto.isEncryptedStream(stream)
        } ?: false
    } catch (_: Exception) {
        false
    }

    /**
     * Imports journal data from an InputStream (e.g. from Storage Access Framework).
     * Automatically detects `VJBKENC1` encrypted envelopes vs plaintext v1 ZIP archives.
     */
    suspend fun importFromStream(
        inputStream: InputStream,
        onProgress: ((String) -> Unit)? = null,
        passphrase: CharArray? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        if (BuildConfig.DEBUG) Log.d("Backup", "Restore started")
        onProgress?.invoke("Validating backup…")

        var stagingDir: File? = null
        var decryptStream: BackupCrypto.DecryptingInputStream? = null
        try {
            val buffered = if (inputStream.markSupported()) inputStream else BufferedInputStream(inputStream)
            val isEncrypted = BackupCrypto.isEncryptedStream(buffered)

            if (isEncrypted) {
                if (passphrase == null || passphrase.isEmpty()) {
                    return@withContext ImportResult(
                        success = false,
                        validationErrors = listOf("This backup is encrypted. Enter its password to restore."),
                        errorType = BackupErrorType.PASSWORD_REQUIRED
                    )
                }
                onProgress?.invoke("Decrypting backup…")
                decryptStream = BackupCrypto.DecryptingInputStream(buffered, passphrase)
                // 1. Unpack decrypted Zip Archive safely (non-closing wrapper lets us drain & authenticate final chunk)
                stagingDir = unpacker.unpack(BackupCrypto.NonClosingInputStream(decryptStream))
                decryptStream.drainAndVerify(MAX_ENCRYPTED_TRAILER_BYTES)
            } else {
                // 1. Unpack plaintext Zip Archive safely
                stagingDir = unpacker.unpack(buffered)
            }

            // 2. Validate Archive against Format v1 Specification
            val report = validator.validate(stagingDir)
            if (!report.isValid) {
                unpacker.cleanup(stagingDir)
                if (BuildConfig.DEBUG) {
                    Log.d("Backup", "Validation failed")
                    report.errors.forEach { err -> Log.d("Backup", err) }
                    Log.d("Backup", "Restore aborted")
                }
                return@withContext ImportResult(
                    success = false,
                    validationErrors = report.errors,
                    errorType = classifyValidationErrors(report.errors)
                )
            }
            if (BuildConfig.DEBUG) Log.d("Backup", "Backup validated")

            // 3. Perform Atomic Restore
            onProgress?.invoke("Reading backup…")
            val stats = restorer.restore(
                stagingDir = stagingDir,
                entries = report.entries,
                tags = report.tags,
                attachments = report.attachments,
                preferences = report.preferences,
                onProgress = onProgress
            )

            // 4. Clean up staging directory
            onProgress?.invoke("Finalizing restore…")
            unpacker.cleanup(stagingDir)

            val elapsedSec = (System.currentTimeMillis() - startTime) / 1000.0
            if (BuildConfig.DEBUG) Log.d("Backup", "Restore completed in ${"%.1f".format(elapsedSec)} s")
            onProgress?.invoke("Restore completed.")

            ImportResult(
                success = true,
                stats = stats
            )
        } catch (e: BackupWrongPasswordException) {
            unpacker.cleanup(stagingDir)
            Log.w("Backup", "Restore failed: wrong password or authentication failure")
            ImportResult(
                success = false,
                validationErrors = listOf(e.message ?: "Incorrect backup password."),
                errorType = BackupErrorType.WRONG_PASSWORD
            )
        } catch (e: BackupEncryptionFormatException) {
            unpacker.cleanup(stagingDir)
            Log.e("Backup", "Restore failed: invalid encryption format (${e.message})")
            val type = if (e.message?.contains("Unsupported", ignoreCase = true) == true) {
                BackupErrorType.UNSUPPORTED_ENCRYPTION
            } else {
                BackupErrorType.CORRUPTED
            }
            ImportResult(
                success = false,
                validationErrors = listOf(e.message ?: "Encrypted backup is corrupted or unsupported."),
                errorType = type
            )
        } catch (e: Exception) {
            unpacker.cleanup(stagingDir)
            Log.e("Backup", "Restore failed: ${e.javaClass.simpleName}")
            ImportResult(
                success = false,
                validationErrors = listOf(e.localizedMessage ?: "Import failed due to an unexpected error."),
                errorType = BackupErrorType.UNKNOWN
            )
        } finally {
            decryptStream?.close()
            BackupCrypto.wipeCharArray(passphrase)
        }
    }

    /**
     * Imports journal data from a local [zipFile].
     */
    suspend fun importFromFile(
        zipFile: File,
        onProgress: ((String) -> Unit)? = null,
        passphrase: CharArray? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        if (!zipFile.exists() || !zipFile.isFile) {
            BackupCrypto.wipeCharArray(passphrase)
            return@withContext ImportResult(
                success = false,
                validationErrors = listOf("Source backup file does not exist: ${zipFile.absolutePath}"),
                errorType = BackupErrorType.CORRUPTED
            )
        }
        FileInputStream(zipFile).use { fis ->
            importFromStream(fis, onProgress, passphrase)
        }
    }

    /**
     * Imports journal data from a Storage Access Framework [uri].
     */
    suspend fun importFromUri(
        uri: Uri,
        onProgress: ((String) -> Unit)? = null,
        passphrase: CharArray? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { isStream ->
                importFromStream(isStream, onProgress, passphrase)
            } ?: run {
                BackupCrypto.wipeCharArray(passphrase)
                ImportResult(
                    success = false,
                    validationErrors = listOf("Could not open input stream for URI: $uri"),
                    errorType = BackupErrorType.CORRUPTED
                )
            }
        } catch (e: Exception) {
            BackupCrypto.wipeCharArray(passphrase)
            ImportResult(
                success = false,
                validationErrors = listOf(e.localizedMessage ?: "Failed to open backup document URI."),
                errorType = BackupErrorType.UNKNOWN
            )
        }
    }

    private fun classifyValidationErrors(errors: List<String>): BackupErrorType {
        val joined = errors.joinToString(" ").lowercase()
        return when {
            joined.contains("unsupported format_version") || joined.contains("min_reader_version") -> BackupErrorType.UNSUPPORTED_VERSION
            joined.contains("sha-256 mismatch") || joined.contains("size mismatch") || joined.contains("integrity") -> BackupErrorType.INTEGRITY_FAILED
            joined.contains("corrupted") || joined.contains("missing required file") || joined.contains("failed to parse") || joined.contains("invalid format_name") -> BackupErrorType.CORRUPTED
            else -> BackupErrorType.UNKNOWN
        }
    }
}
