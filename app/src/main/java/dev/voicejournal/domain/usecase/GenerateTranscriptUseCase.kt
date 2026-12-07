package dev.voicejournal.domain.usecase

import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import javax.inject.Inject

class GenerateTranscriptUseCase @Inject constructor(
    private val speechToTextEngine: SpeechToTextEngine
) {
    val selectedModel: StateFlow<SttModelSpec>
        get() = speechToTextEngine.selectedModel

    val downloadedModels: StateFlow<Set<SttModelSpec>>
        get() = speechToTextEngine.downloadedModels

    val selectedIndicVariant: StateFlow<IndicConformerVariant>
        get() = speechToTextEngine.selectedIndicVariant

    val downloadedIndicVariants: StateFlow<Set<IndicConformerVariant>>
        get() = speechToTextEngine.downloadedIndicVariants

    val downloadingIndicVariant: StateFlow<IndicConformerVariant?>
        get() = speechToTextEngine.downloadingIndicVariant

    suspend operator fun invoke(
        audioFile: File,
        language: String? = null,
        onPartialResult: ((String) -> Unit)? = null
    ): Result<TranscriptResult> {
        return speechToTextEngine.transcribe(audioFile, language, onPartialResult)
    }

    fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec {
        return speechToTextEngine.resolveEffectiveModelForLanguage(languageCode)
    }

    fun isModelDownloadedSync(spec: SttModelSpec? = null): Boolean {
        return speechToTextEngine.isModelDownloadedSync(spec)
    }

    suspend fun ensureModelDownloaded(spec: SttModelSpec? = null): Boolean {
        return speechToTextEngine.ensureModelDownloaded(spec)
    }

    suspend fun selectModel(spec: SttModelSpec) {
        speechToTextEngine.selectModel(spec)
    }

    suspend fun selectIndicVariant(variant: IndicConformerVariant) {
        speechToTextEngine.selectIndicVariant(variant)
    }

    fun isIndicVariantDownloadedSync(variant: IndicConformerVariant = selectedIndicVariant.value): Boolean {
        return speechToTextEngine.isIndicVariantDownloadedSync(variant)
    }

    suspend fun ensureIndicVariantDownloaded(variant: IndicConformerVariant = selectedIndicVariant.value): Boolean {
        return speechToTextEngine.ensureIndicVariantDownloaded(variant)
    }

    fun deleteIndicVariant(variant: IndicConformerVariant): Boolean {
        return speechToTextEngine.deleteIndicVariant(variant)
    }
}
