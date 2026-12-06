package dev.voicejournal.transcription.engine

import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.flow.StateFlow
import java.io.File

interface SpeechToTextEngine {
    val selectedModel: StateFlow<SttModelSpec>
    val downloadedModels: StateFlow<Set<SttModelSpec>>
    val downloadingModel: StateFlow<SttModelSpec?>
    val downloadProgress: StateFlow<Float?>
    val isModelDownloaded: StateFlow<Boolean>

    suspend fun selectModel(spec: SttModelSpec)
    fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec
    fun isModelDownloadedSync(spec: SttModelSpec? = null): Boolean
    suspend fun ensureModelDownloaded(spec: SttModelSpec? = null): Boolean
    fun cancelDownload()
    fun deleteModel(spec: SttModelSpec? = null): Boolean
    fun releaseContext() {}

    suspend fun transcribe(
        audioFile: File,
        language: String? = null,
        onPartialResult: ((String) -> Unit)? = null
    ): Result<TranscriptResult>
}
