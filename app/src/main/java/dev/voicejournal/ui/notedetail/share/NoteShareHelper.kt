package dev.voicejournal.ui.notedetail.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.ui.notedetail.NoteDetailUiState
import dev.voicejournal.ui.util.AppLockStateManager
import dev.voicejournal.util.TimeFormatter
import java.io.File

object NoteShareHelper {

    private const val STALE_CACHE_MAX_AGE_MS = 24 * 60 * 60 * 1000L

    fun shareNote(
        context: Context,
        state: NoteDetailUiState,
        options: ShareNoteOptions
    ): Boolean {
        val authority = "${context.packageName}.fileprovider"
        val formattedDate = if (state.createdAt > 0L) {
            TimeFormatter.formatHeaderDateTime(state.createdAt, state.timeFormat, context)
        } else null
        val targetModifiedAt = if (state.updatedAt > 0L) state.updatedAt else state.createdAt
        val formattedModifiedDate = if (targetModifiedAt > 0L) {
            TimeFormatter.formatHeaderDateTime(targetModifiedAt, state.timeFormat, context)
        } else null

        val moodForShare = if (state.isMoodEnabled) state.selectedMood else null
        val formattedText = NoteShareFormatter.formatNoteText(
            title = state.titleText,
            formattedDate = formattedDate,
            formattedModifiedDate = formattedModifiedDate,
            mood = moodForShare,
            tags = state.tags,
            userHtml = state.userText,
            audioTracks = state.audioTracks,
            options = options
        )
        val subject = if (options.includeMetadata) {
            NoteShareFormatter.buildSubject(state.titleText, formattedDate)
        } else {
            ""
        }

        val attachments = mutableListOf<Pair<Uri, String>>()

        if (options.deliveryMode == ShareDeliveryMode.TEXT_FILE && formattedText.isNotBlank()) {
            val txtFile = writeShareTextFile(
                context = context,
                fileName = NoteShareFormatter.buildTextFileName(state.titleText, state.createdAt),
                content = formattedText
            )
            if (txtFile != null) {
                getUriForFileOrNull(context, authority, txtFile)?.let { uri ->
                    attachments += uri to "text/plain"
                }
            }
        }

        if (options.includeImages) {
            state.attachedImages.forEach { imagePath ->
                val file = resolveImageFile(context, imagePath)
                if (file != null) {
                    getUriForFileOrNull(context, authority, file)?.let { uri ->
                        attachments += uri to resolveImageMimeType(file)
                    }
                }
            }
        }

        if (options.includeAudio) {
            state.audioTracks.forEach { track ->
                val file = MediaStorageManager.getAudioFile(context, track.path)
                if (file.exists() && file.length() > 0L) {
                    getUriForFileOrNull(context, authority, file)?.let { uri ->
                        attachments += uri to resolveAudioMimeType(file)
                    }
                }
            }
        }

        val inlineText = if (options.deliveryMode == ShareDeliveryMode.MESSAGE_TEXT) {
            formattedText
        } else {
            ""
        }

        if (attachments.isEmpty() && inlineText.isBlank()) {
            Toast.makeText(context, "Nothing selected to share", Toast.LENGTH_SHORT).show()
            return false
        }

        val shareIntent = buildShareIntent(
            context = context,
            subject = subject,
            inlineText = inlineText,
            attachments = attachments
        )

        return try {
            AppLockStateManager.notifySystemPickerLaunched()
            context.startActivity(Intent.createChooser(shareIntent, "Share Note"))
            true
        } catch (e: Exception) {
            AppLockStateManager.clearTransientPicker()
            Toast.makeText(context, "Unable to open share menu", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun buildShareIntent(
        context: Context,
        subject: String,
        inlineText: String,
        attachments: List<Pair<Uri, String>>
    ): Intent {
        return when {
            attachments.isEmpty() -> {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, inlineText)
                }
            }
            attachments.size == 1 -> {
                val (uri, mime) = attachments.first()
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    if (inlineText.isNotBlank()) {
                        putExtra(Intent.EXTRA_TEXT, inlineText)
                    }
                    clipData = ClipData.newUri(context.contentResolver, subject.ifBlank { "Shared file" }, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            else -> {
                val uris = ArrayList(attachments.map { it.first })
                val commonMime = resolveCommonMimeType(attachments.map { it.second })
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = commonMime
                    if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    if (inlineText.isNotBlank()) {
                        putExtra(Intent.EXTRA_TEXT, inlineText)
                    }
                    val clip = ClipData.newUri(context.contentResolver, subject.ifBlank { "Shared files" }, uris.first())
                    for (i in 1 until uris.size) {
                        clip.addItem(context.contentResolver, ClipData.Item(uris[i]))
                    }
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
    }

    private fun getUriForFileOrNull(context: Context, authority: String, file: File): Uri? {
        return try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun writeShareTextFile(context: Context, fileName: String, content: String): File? {
        return try {
            val cacheDir = MediaStorageManager.getSharedNotesCacheDir(context)
            val now = System.currentTimeMillis()
            cacheDir.listFiles()?.forEach { existing ->
                if (now - existing.lastModified() > STALE_CACHE_MAX_AGE_MS) {
                    existing.delete()
                }
            }
            val file = File(cacheDir, fileName)
            file.writeText(content, Charsets.UTF_8)
            file
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveImageFile(context: Context, imagePath: String): File? {
        val direct = File(imagePath)
        if (direct.exists() && direct.length() > 0L) return direct
        val fallback = MediaStorageManager.getImageFile(context, imagePath)
        return fallback.takeIf { it.exists() && it.length() > 0L }
    }

    private fun resolveImageMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    private fun resolveAudioMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "m4a", "mp4", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            else -> "audio/*"
        }
    }

    private fun resolveCommonMimeType(mimes: List<String>): String {
        if (mimes.isEmpty()) return "*/*"
        val firstPrefix = mimes.first().substringBefore("/")
        return if (mimes.all { it.substringBefore("/") == firstPrefix }) {
            "$firstPrefix/*"
        } else {
            "*/*"
        }
    }
}
