package dev.voicejournal.data.backup.v1

import android.content.Context
import dev.voicejournal.data.backup.v1.dto.AudioMetadata
import dev.voicejournal.data.backup.v1.dto.BackupAttachment
import dev.voicejournal.data.backup.v1.dto.ImageMetadata
import dev.voicejournal.data.backup.v1.dto.TranscriptDto
import dev.voicejournal.data.backup.v1.dto.VideoMetadata
import dev.voicejournal.data.local.db.relation.EntryWithTagsAndImages
import dev.voicejournal.data.mapper.toAudioTracks
import dev.voicejournal.data.storage.MediaStorageManager
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class CollectedMedia(
    val attachment: BackupAttachment,
    val sourceFile: File
)

class BackupMediaCollector(
    private val context: Context
) {

    fun collectMediaForEntries(entries: List<EntryWithTagsAndImages>): List<CollectedMedia> {
        val collected = mutableListOf<CollectedMedia>()

        entries.forEach { entryRel ->
            val entryEntity = entryRel.entry
            val entryUuid = entryEntity.uuid
            var displayOrder = 0

            // 1. Audio tracks from multi-track JSON
            val tracks = entryEntity.audioTracksJson.toAudioTracks()
            if (tracks.isNotEmpty()) {
                tracks.forEach { track ->
                    val file = resolveFile(track.path, isImage = false)
                    if (file != null && file.exists() && file.isFile) {
                        val extension = file.extension.lowercase(Locale.ROOT).ifBlank { "wav" }
                        val mimeType = getMimeType(extension)
                        val trackUuid = if (isValidUuid(track.id)) track.id else UUID.randomUUID().toString()
                        val sha256 = file.computeSha256()

                        val transcriptDto = track.transcript?.let { text ->
                            TranscriptDto(
                                text = text,
                                language = track.transcriptLanguage,
                                model = track.transcriptModel,
                                modelVersion = track.transcriptVersion,
                                createdAt = track.transcriptCreatedAt
                            )
                        }

                        val audioMetadata = AudioMetadata(
                            durationMs = track.durationMs,
                            sampleRateHz = if (extension == "wav") 16000 else 44100,
                            transcript = transcriptDto,
                            waveformAmplitudes = null
                        )

                        val attachment = BackupAttachment(
                            uuid = trackUuid,
                            entryUuid = entryUuid,
                            type = "audio",
                            mimeType = mimeType,
                            archivePath = "media/$trackUuid.$extension",
                            sha256 = sha256,
                            fileSizeBytes = file.length(),
                            displayOrder = displayOrder++,
                            createdAt = entryEntity.createdAt,
                            originalUri = file.name,
                            metadataVersion = 1,
                            metadata = audioMetadata.toJson()
                        )

                        collected.add(CollectedMedia(attachment, file))
                    }
                }
            } else if (entryEntity.audioPath.isNotBlank()) {
                // Fallback: Legacy single audio path
                val file = resolveFile(entryEntity.audioPath, isImage = false)
                if (file != null && file.exists() && file.isFile) {
                    val extension = file.extension.lowercase(Locale.ROOT).ifBlank { "wav" }
                    val mimeType = getMimeType(extension)
                    val trackUuid = UUID.randomUUID().toString()
                    val sha256 = file.computeSha256()

                    val transcriptDto = entryEntity.transcript?.let { text ->
                        TranscriptDto(
                            text = text,
                            language = entryEntity.transcriptLanguage,
                            model = entryEntity.transcriptModel,
                            modelVersion = entryEntity.transcriptVersion,
                            createdAt = entryEntity.transcriptCreatedAt
                        )
                    }

                    val audioMetadata = AudioMetadata(
                        durationMs = entryEntity.duration,
                        sampleRateHz = if (extension == "wav") 16000 else 44100,
                        transcript = transcriptDto,
                        waveformAmplitudes = null
                    )

                    val attachment = BackupAttachment(
                        uuid = trackUuid,
                        entryUuid = entryUuid,
                        type = "audio",
                        mimeType = mimeType,
                        archivePath = "media/$trackUuid.$extension",
                        sha256 = sha256,
                        fileSizeBytes = file.length(),
                        displayOrder = displayOrder++,
                        createdAt = entryEntity.createdAt,
                        originalUri = file.name,
                        metadataVersion = 1,
                        metadata = audioMetadata.toJson()
                    )

                    collected.add(CollectedMedia(attachment, file))
                }
            }

            // 2. Images & Videos from entry_images table (cached thumbnails are intentionally excluded from backups)
            entryRel.images.forEach { imgEntity ->
                val isVideo = imgEntity.mediaType == "video" || MediaStorageManager.isVideoPath(imgEntity.imagePath)
                val file = resolveFile(imgEntity.imagePath, isImage = !isVideo, isVideo = isVideo)
                if (file != null && file.exists() && file.isFile) {
                    val defaultExt = if (isVideo) "mp4" else "jpg"
                    val extension = file.extension.lowercase(Locale.ROOT).ifBlank { defaultExt }
                    val mimeType = getMimeType(extension)
                    val attUuid = if (isValidUuid(imgEntity.uuid)) imgEntity.uuid else UUID.randomUUID().toString()
                    val sha256 = file.computeSha256()

                    val metadataJson = if (isVideo) {
                        VideoMetadata(
                            durationMs = imgEntity.durationMs ?: 0L,
                            originalFilename = file.name
                        ).toJson()
                    } else {
                        ImageMetadata(
                            originalFilename = file.name
                        ).toJson()
                    }

                    val attachment = BackupAttachment(
                        uuid = attUuid,
                        entryUuid = entryUuid,
                        type = if (isVideo) "video" else "image",
                        mimeType = mimeType,
                        archivePath = "media/$attUuid.$extension",
                        sha256 = sha256,
                        fileSizeBytes = file.length(),
                        displayOrder = displayOrder++,
                        createdAt = entryEntity.createdAt,
                        originalUri = file.name,
                        metadataVersion = 1,
                        metadata = metadataJson
                    )

                    collected.add(CollectedMedia(attachment, file))
                }
            }
        }

        return collected
    }

    private fun resolveFile(path: String, isImage: Boolean = false, isVideo: Boolean = false): File? {
        if (path.isBlank()) return null
        val f = File(path)
        if (f.isAbsolute && f.exists() && f.isFile) return f
        // Try relative to filesDir
        val inFilesDir = File(context.filesDir, path)
        if (inFilesDir.exists() && inFilesDir.isFile) return inFilesDir
        // Fallback to canonical MediaStorageManager directories by filename
        val resolved = when {
            isVideo -> MediaStorageManager.getVideoFile(context, path)
            isImage -> MediaStorageManager.getImageFile(context, path)
            else -> MediaStorageManager.getAudioFile(context, path)
        }
        if (resolved.exists() && resolved.isFile) return resolved
        return null
    }

    private fun getMimeType(extension: String): String = when (extension) {
        "wav" -> "audio/wav"
        "m4a", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "heic" -> "image/heic"
        "avif" -> "image/avif"
        "webp" -> "image/webp"
        "mp4", "m4v" -> "video/mp4"
        "mov", "qt" -> "video/quicktime"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "3gp" -> "video/3gpp"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    private fun isValidUuid(str: String): Boolean {
        return try {
            UUID.fromString(str)
            true
        } catch (e: Exception) {
            false
        }
    }
}

fun File.computeSha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { isStream ->
        val buffer = ByteArray(8192)
        var bytesRead: Int
        while (isStream.read(buffer).also { bytesRead = it } != -1) {
            digest.update(buffer, 0, bytesRead)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
