package dev.voicejournal.transcription.engine

import dev.voicejournal.transcription.model.TranscriptResult
import dev.voicejournal.transcription.model.WhisperModelSpec
import kotlinx.coroutines.flow.StateFlow
import java.io.File

interface SpeechToTextEngine {
    val selectedModel: StateFlow<WhisperModelSpec>
    val downloadedModels: StateFlow<Set<WhisperModelSpec>>
    val isModelDownloaded: StateFlow<Boolean>
    val downloadProgress: StateFlow<Float?>
    val downloadingModel: StateFlow<WhisperModelSpec?>

    suspend fun selectModel(spec: WhisperModelSpec)
    fun isModelDownloadedSync(spec: WhisperModelSpec? = null): Boolean
    suspend fun ensureModelDownloaded(spec: WhisperModelSpec? = null): Boolean
    fun cancelDownload()
    fun deleteModel(spec: WhisperModelSpec? = null): Boolean
    fun releaseContext() {}

    suspend fun transcribe(
        audioFile: File,
        language: String? = null,
        onPartialResult: ((String) -> Unit)? = null
    ): Result<TranscriptResult>
}
