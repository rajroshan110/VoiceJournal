package dev.voicejournal.transcription

import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.WhisperModelSpec
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WhisperManager @Inject constructor(
    private val speechToTextEngine: SpeechToTextEngine
) {
    val selectedModel: StateFlow<WhisperModelSpec> = speechToTextEngine.selectedModel
    val downloadedModels: StateFlow<Set<WhisperModelSpec>> = speechToTextEngine.downloadedModels
    val downloadingModel: StateFlow<WhisperModelSpec?> = speechToTextEngine.downloadingModel
    val downloadProgress: StateFlow<Float?> = speechToTextEngine.downloadProgress
    val isModelDownloaded: StateFlow<Boolean> = speechToTextEngine.isModelDownloaded

    suspend fun selectModel(spec: WhisperModelSpec) {
        speechToTextEngine.selectModel(spec)
    }

    fun isModelDownloadedSync(spec: WhisperModelSpec? = null): Boolean =
        speechToTextEngine.isModelDownloadedSync(spec)

    suspend fun ensureModelDownloaded(spec: WhisperModelSpec? = null): Boolean =
        speechToTextEngine.ensureModelDownloaded(spec)

    fun cancelDownload() {
        speechToTextEngine.cancelDownload()
    }

    fun deleteModel(spec: WhisperModelSpec? = null): Boolean =
        speechToTextEngine.deleteModel(spec)
}
