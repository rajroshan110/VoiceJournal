package dev.voicejournal.transcription.engine

import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

interface SpeechToTextEngine {
    val selectedModel: StateFlow<SttModelSpec>
    val downloadedModels: StateFlow<Set<SttModelSpec>>
    val downloadingModel: StateFlow<SttModelSpec?>
    val downloadProgress: StateFlow<Float?>
    val isModelDownloaded: StateFlow<Boolean>

    val selectedIndicVariant: StateFlow<IndicConformerVariant>
        get() = DEFAULT_INDIC_VARIANT
    val downloadedIndicVariants: StateFlow<Set<IndicConformerVariant>>
        get() = DEFAULT_DOWNLOADED_INDIC_VARIANTS
    val downloadingIndicVariant: StateFlow<IndicConformerVariant?>
        get() = DEFAULT_DOWNLOADING_INDIC_VARIANT

    suspend fun selectModel(spec: SttModelSpec)
    fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec
    fun isModelDownloadedSync(spec: SttModelSpec? = null): Boolean
    suspend fun ensureModelDownloaded(spec: SttModelSpec? = null): Boolean
    fun cancelDownload()
    fun deleteModel(spec: SttModelSpec? = null): Boolean
    fun releaseContext() {}

    suspend fun selectIndicVariant(variant: IndicConformerVariant) {}
    fun isIndicVariantDownloadedSync(variant: IndicConformerVariant = selectedIndicVariant.value): Boolean = false
    suspend fun ensureIndicVariantDownloaded(variant: IndicConformerVariant = selectedIndicVariant.value): Boolean = false
    fun deleteIndicVariant(variant: IndicConformerVariant): Boolean = false

    suspend fun transcribe(
        audioFile: File,
        language: String? = null,
        onPartialResult: ((String) -> Unit)? = null
    ): Result<TranscriptResult>

    private companion object {
        val DEFAULT_INDIC_VARIANT: StateFlow<IndicConformerVariant> =
            MutableStateFlow(IndicConformerVariant.HI).asStateFlow()
        val DEFAULT_DOWNLOADED_INDIC_VARIANTS: StateFlow<Set<IndicConformerVariant>> =
            MutableStateFlow(emptySet<IndicConformerVariant>()).asStateFlow()
        val DEFAULT_DOWNLOADING_INDIC_VARIANT: StateFlow<IndicConformerVariant?> =
            MutableStateFlow<IndicConformerVariant?>(null).asStateFlow()
    }
}
