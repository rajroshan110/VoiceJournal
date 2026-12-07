package dev.voicejournal.transcription

import dev.voicejournal.transcription.engine.SpeechToTextEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpeechModelManager @Inject constructor(
    private val speechToTextEngine: SpeechToTextEngine
) {
    val selectedModel: StateFlow<SttModelSpec> = speechToTextEngine.selectedModel
    val downloadedModels: StateFlow<Set<SttModelSpec>> = speechToTextEngine.downloadedModels
    val downloadingModel: StateFlow<SttModelSpec?> = speechToTextEngine.downloadingModel
    val downloadProgress: StateFlow<Float?> = speechToTextEngine.downloadProgress
    val isModelDownloaded: StateFlow<Boolean> = speechToTextEngine.isModelDownloaded

    val selectedIndicVariant: StateFlow<IndicConformerVariant>
        get() = speechToTextEngine.selectedIndicVariant
    val downloadedIndicVariants: StateFlow<Set<IndicConformerVariant>>
        get() = speechToTextEngine.downloadedIndicVariants
    val downloadingIndicVariant: StateFlow<IndicConformerVariant?>
        get() = speechToTextEngine.downloadingIndicVariant

    suspend fun selectModel(spec: SttModelSpec) {
        speechToTextEngine.selectModel(spec)
    }

    fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec =
        speechToTextEngine.resolveEffectiveModelForLanguage(languageCode)

    fun isModelDownloadedSync(spec: SttModelSpec? = null): Boolean =
        speechToTextEngine.isModelDownloadedSync(spec)

    suspend fun ensureModelDownloaded(spec: SttModelSpec? = null): Boolean =
        speechToTextEngine.ensureModelDownloaded(spec)

    fun cancelDownload() {
        speechToTextEngine.cancelDownload()
    }

    fun deleteModel(spec: SttModelSpec? = null): Boolean =
        speechToTextEngine.deleteModel(spec)

    suspend fun selectIndicVariant(variant: IndicConformerVariant) {
        speechToTextEngine.selectIndicVariant(variant)
    }

    fun isIndicVariantDownloadedSync(variant: IndicConformerVariant = selectedIndicVariant.value): Boolean =
        speechToTextEngine.isIndicVariantDownloadedSync(variant)

    suspend fun ensureIndicVariantDownloaded(variant: IndicConformerVariant = selectedIndicVariant.value): Boolean =
        speechToTextEngine.ensureIndicVariantDownloaded(variant)

    fun deleteIndicVariant(variant: IndicConformerVariant): Boolean =
        speechToTextEngine.deleteIndicVariant(variant)
}
