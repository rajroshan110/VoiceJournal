package dev.voicejournal.domain.usecase

import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.TranscriptResult
import dev.voicejournal.transcription.model.WhisperModelSpec
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import javax.inject.Inject

class GenerateTranscriptUseCase @Inject constructor(
    private val speechToTextEngine: SpeechToTextEngine
) {
    val selectedModel: StateFlow<WhisperModelSpec>
        get() = speechToTextEngine.selectedModel

    suspend operator fun invoke(
        audioFile: File,
        language: String? = null,
        onPartialResult: ((String) -> Unit)? = null
    ): Result<TranscriptResult> {
        return speechToTextEngine.transcribe(audioFile, language, onPartialResult)
    }

    fun isModelDownloadedSync(spec: WhisperModelSpec? = null): Boolean {
        return speechToTextEngine.isModelDownloadedSync(spec)
    }

    suspend fun ensureModelDownloaded(spec: WhisperModelSpec? = null): Boolean {
        return speechToTextEngine.ensureModelDownloaded(spec)
    }
}
