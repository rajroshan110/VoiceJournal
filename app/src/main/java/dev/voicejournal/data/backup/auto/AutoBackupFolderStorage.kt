package dev.voicejournal.data.backup.auto

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight SAF folder helper built directly on [DocumentsContract] to avoid
 * `DocumentFile`'s N+1 binder calls when listing and pruning backup files.
 */
@Singleton
class AutoBackupFolderStorage @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun hasPersistedReadWritePermission(treeUri: Uri): Boolean {
        val persisted = try {
            context.contentResolver.persistedUriPermissions
        } catch (_: Exception) {
            return false
        }
        return persisted.any { perm ->
            perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
        }
    }

    suspend fun resolveFolderDisplayName(treeUri: Uri): String = withContext(Dispatchers.IO) {
        val fallback = treeUri.lastPathSegment
            ?.substringAfterLast(':')
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "Selected folder"
        try {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return@withContext name
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("AutoBackup", "Could not resolve folder display name: ${e.javaClass.simpleName}")
        }
        fallback
    }

    suspend fun createBackupDocument(
        treeUri: Uri,
        fileName: String,
        mimeType: String
    ): Uri = withContext(Dispatchers.IO) {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, fileName)
            ?: throw IllegalStateException("Could not create backup file in selected folder.")
    }

    suspend fun listChildFiles(treeUri: Uri): List<RemoteBackupFile> = withContext(Dispatchers.IO) {
        val results = mutableListOf<RemoteBackupFile>()
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modifiedIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val modified = if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) cursor.getLong(modifiedIdx) else 0L
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                results.add(
                    RemoteBackupFile(
                        documentId = docId,
                        displayName = name,
                        mimeType = mime,
                        lastModifiedMs = modified,
                        sizeBytes = size
                    )
                )
            }
        }
        results
    }

    suspend fun deleteDocument(treeUri: Uri, documentId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
            DocumentsContract.deleteDocument(context.contentResolver, docUri)
        } catch (e: Exception) {
            Log.w("AutoBackup", "Failed to delete old backup file: ${e.javaClass.simpleName}")
            false
        }
    }

    suspend fun deleteDocumentUri(docUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, docUri)
        } catch (e: Exception) {
            Log.w("AutoBackup", "Failed to delete partial backup file: ${e.javaClass.simpleName}")
            false
        }
    }
}
