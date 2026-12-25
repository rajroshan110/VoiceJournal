package dev.voicejournal.data.storage

import android.content.Context
import java.io.File

/**
 * Single centralized storage utility for all media types.
 * Standardizes storage on:
 * - filesDir/recordings/
 * - filesDir/images/
 */
object MediaStorageManager {

    const val DIR_RECORDINGS = "recordings"
    const val DIR_IMAGES = "images"
    const val DIR_VIDEOS = "videos"
    const val DIR_MEDIA_THUMBS = "media_thumbs"
    private const val DIR_LEGACY_AUDIO = "audio"
    
    // For transcription temp files
    private const val DIR_TRANSCRIBE_CACHE = "audio_transcribe_cache"
    private const val DIR_SHARED_NOTES = "shared_notes"

    fun getRecordingsDir(context: Context): File {
        return File(context.filesDir, DIR_RECORDINGS).apply { if (!exists()) mkdirs() }
    }

    fun getImagesDir(context: Context): File {
        return File(context.filesDir, DIR_IMAGES).apply { if (!exists()) mkdirs() }
    }

    fun getVideosDir(context: Context): File {
        return File(context.filesDir, DIR_VIDEOS).apply { if (!exists()) mkdirs() }
    }

    fun getMediaThumbsDir(context: Context): File {
        return File(context.filesDir, DIR_MEDIA_THUMBS).apply { if (!exists()) mkdirs() }
    }
    
    private fun getLegacyAudioDir(context: Context): File {
        return File(context.filesDir, DIR_LEGACY_AUDIO)
    }

    fun getAllAudioDirs(context: Context): List<File> {
        return listOf(getLegacyAudioDir(context), getRecordingsDir(context))
    }

    fun generateRecordingFile(context: Context, extension: String = "m4a"): File {
        val dir = getRecordingsDir(context)
        val ext = if (extension.startsWith(".")) extension else ".$extension"
        return File(dir, "record_${System.currentTimeMillis()}$ext")
    }
    
    fun generateImageFile(context: Context, extension: String = "jpg"): File {
        val dir = getImagesDir(context)
        return File(dir, "image_${System.currentTimeMillis()}_${(100..999).random()}.$extension")
    }

    fun generateVideoFile(context: Context, extension: String = "mp4"): File {
        val dir = getVideosDir(context)
        val ext = extension.trimStart('.').ifBlank { "mp4" }
        return File(dir, "video_${System.currentTimeMillis()}_${(100..999).random()}.$ext")
    }

    fun generateThumbnailFile(context: Context, baseName: String = "thumb_${System.currentTimeMillis()}_${(100..999).random()}"): File {
        val dir = getMediaThumbsDir(context)
        val safeBase = baseName.substringBeforeLast('.').ifBlank { "thumb_${System.currentTimeMillis()}" }
        return File(dir, "${safeBase}_thumb.jpg")
    }

    fun getAudioFile(context: Context, fileNameOrPath: String): File {
        if (fileNameOrPath.isBlank()) return File("")
        val directFile = File(fileNameOrPath)
        if (directFile.exists() && directFile.length() > 0L) {
            return directFile
        }

        val fileName = if (fileNameOrPath.contains("/")) directFile.name else fileNameOrPath
        // 1. Check legacy audio dir
        val legacyFile = File(getLegacyAudioDir(context), fileName)
        if (legacyFile.exists() && legacyFile.length() > 0L) {
            return legacyFile
        }

        // 2. Check current recordings dir
        val recordingsFile = File(getRecordingsDir(context), fileName)
        if (recordingsFile.exists() && recordingsFile.length() > 0L) {
            return recordingsFile
        }

        // 3. Check app internal files dir root
        val filesDirFile = File(context.filesDir, fileName)
        if (filesDirFile.exists() && filesDirFile.length() > 0L) {
            return filesDirFile
        }

        // 4. Check transcribe cache or cache dir
        val cacheFile = File(getTranscribeCacheDir(context), fileName)
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            return cacheFile
        }

        // 5. If fileName has no extension or different extension, check variants in all audio dirs
        val nameWithoutExt = if (fileName.contains(".")) fileName.substringBeforeLast(".") else fileName
        for (dir in getAllAudioDirs(context)) {
            if (dir.exists()) {
                val match = dir.listFiles { f ->
                    f.name == fileName || f.nameWithoutExtension == nameWithoutExt
                }?.firstOrNull { it.length() > 0L }
                if (match != null) return match
            }
        }

        // Fallbacks if not found yet
        if (recordingsFile.exists()) return recordingsFile
        if (legacyFile.exists()) return legacyFile
        if (directFile.exists()) return directFile
        return recordingsFile
    }

    fun getImageFile(context: Context, fileNameOrPath: String): File {
        val fileName = if (fileNameOrPath.contains("/")) File(fileNameOrPath).name else fileNameOrPath
        return File(getImagesDir(context), fileName)
    }

    /**
     * Resolves an image attachment path to an existing, non-empty File if available.
     * Checks direct path first, then falls back to the centralized images directory.
     */
    fun resolveImageFile(context: Context, imagePath: String): File? {
        if (imagePath.isBlank()) return null
        val direct = File(imagePath)
        if (direct.exists() && direct.length() > 0L) return direct
        val fallback = getImageFile(context, imagePath)
        return fallback.takeIf { it.exists() && it.length() > 0L }
    }

    fun resolveImageMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }
    }

    fun getVideoFile(context: Context, fileNameOrPath: String): File {
        val fileName = if (fileNameOrPath.contains("/")) File(fileNameOrPath).name else fileNameOrPath
        return File(getVideosDir(context), fileName)
    }

    fun resolveVideoFile(context: Context, videoPath: String): File? {
        if (videoPath.isBlank()) return null
        val direct = File(videoPath)
        if (direct.exists() && direct.length() > 0L) return direct
        val fallback = getVideoFile(context, videoPath)
        return fallback.takeIf { it.exists() && it.length() > 0L }
    }

    fun resolveVideoMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "mov", "qt" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "3gp" -> "video/3gpp"
            else -> "video/mp4"
        }
    }

    fun isVideoPath(path: String): Boolean {
        val ext = path.substringBefore('?').substringAfterLast('.', "").lowercase()
        return ext in VIDEO_EXTENSIONS
    }

    private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "qt", "webm", "mkv", "3gp", "m4v")

    fun mediaMemoryCacheKey(imagePath: String): String = "note_media_$imagePath"
    
    fun getTranscribeCacheDir(context: Context): File {
        return File(context.cacheDir, DIR_TRANSCRIBE_CACHE).apply { if (!exists()) mkdirs() }
    }

    fun getSharedNotesCacheDir(context: Context): File {
        return File(context.cacheDir, DIR_SHARED_NOTES).apply { if (!exists()) mkdirs() }
    }
    
    // Check if path is internal and strictly within app storage
    fun isInternalMedia(context: Context, path: String): Boolean {
        if (path.isBlank()) return false
        return try {
            val file = File(path)
            val canonicalPath = file.canonicalPath
            val filesPrefix = context.filesDir.canonicalPath.let {
                if (it.endsWith(File.separator)) it else it + File.separator
            }
            val cachePrefix = context.cacheDir.canonicalPath.let {
                if (it.endsWith(File.separator)) it else it + File.separator
            }
            canonicalPath.startsWith(filesPrefix) || canonicalPath.startsWith(cachePrefix)
        } catch (e: Exception) {
            false
        }
    }

    // Completely clear all generated media
    fun clearAllMedia(context: Context) {
        val dirsToClear = listOf(
            getRecordingsDir(context),
            getImagesDir(context),
            getVideosDir(context),
            getMediaThumbsDir(context),
            getLegacyAudioDir(context),
            getTranscribeCacheDir(context),
            getSharedNotesCacheDir(context)
        )
        dirsToClear.forEach { dir ->
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }
}
