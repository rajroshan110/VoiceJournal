package dev.voicejournal.transcription.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HybridSpeechToTextEngine private constructor(
    private val context: Context,
    private val parakeetEngine: SherpaParakeetEngine,
    private val indicConformerEngine: SherpaIndicConformerEngine,
    private val hinglishEngine: SherpaHinglishEngine,
    private val senseVoiceEngine: SherpaSenseVoiceEngine,
    private val userPreferencesManager: UserPreferencesManager,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SpeechToTextEngine {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        parakeetEngine: SherpaParakeetEngine,
        indicConformerEngine: SherpaIndicConformerEngine,
        hinglishEngine: SherpaHinglishEngine,
        senseVoiceEngine: SherpaSenseVoiceEngine,
        userPreferencesManager: UserPreferencesManager
    ) : this(
        context = context,
        parakeetEngine = parakeetEngine,
        indicConformerEngine = indicConformerEngine,
        hinglishEngine = hinglishEngine,
        senseVoiceEngine = senseVoiceEngine,
        userPreferencesManager = userPreferencesManager,
        ioDispatcher = Dispatchers.IO
    )

    private val engineScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private fun computeDefaultModel(): SttModelSpec {
        if (parakeetEngine.isModelDownloadedSync(SttModelSpec.PARAKEET_ULTRA)) return SttModelSpec.PARAKEET_ULTRA
        if (indicConformerEngine.isModelDownloadedSync(SttModelSpec.INDIC_CONFORMER)) return SttModelSpec.INDIC_CONFORMER
        if (hinglishEngine.isModelDownloadedSync(SttModelSpec.HINGLISH_SWIFT)) return SttModelSpec.HINGLISH_SWIFT
        if (senseVoiceEngine.isModelDownloadedSync(SttModelSpec.SENSE_VOICE)) return SttModelSpec.SENSE_VOICE
        return SttModelSpec.PARAKEET_ULTRA
    }

    private val _selectedModel = MutableStateFlow(computeDefaultModel())
    override val selectedModel: StateFlow<SttModelSpec> = _selectedModel.asStateFlow()

    override val selectedIndicVariant: StateFlow<IndicConformerVariant>
        get() = indicConformerEngine.selectedIndicVariant

    override val downloadedIndicVariants: StateFlow<Set<IndicConformerVariant>>
        get() = indicConformerEngine.downloadedIndicVariants

    override val downloadingIndicVariant: StateFlow<IndicConformerVariant?>
        get() = indicConformerEngine.downloadingIndicVariant

    override val downloadedModels: StateFlow<Set<SttModelSpec>> = combine(
        parakeetEngine.downloadedModels,
        indicConformerEngine.downloadedModels,
        hinglishEngine.downloadedModels,
        senseVoiceEngine.downloadedModels
    ) { parakeetDownloaded, indicDownloaded, hinglishDownloaded, senseVoiceDownloaded ->
        parakeetDownloaded + indicDownloaded + hinglishDownloaded + senseVoiceDownloaded
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadedModels.value +
            indicConformerEngine.downloadedModels.value +
            hinglishEngine.downloadedModels.value +
            senseVoiceEngine.downloadedModels.value
    )

    override val downloadingModel: StateFlow<SttModelSpec?> = combine(
        parakeetEngine.downloadingModel,
        indicConformerEngine.downloadingModel,
        hinglishEngine.downloadingModel,
        senseVoiceEngine.downloadingModel
    ) { parakeetDownloading, indicDownloading, hinglishDownloading, senseVoiceDownloading ->
        parakeetDownloading ?: indicDownloading ?: hinglishDownloading ?: senseVoiceDownloading
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadingModel.value
            ?: indicConformerEngine.downloadingModel.value
            ?: hinglishEngine.downloadingModel.value
            ?: senseVoiceEngine.downloadingModel.value
    )

    override val downloadProgress: StateFlow<Float?> = combine(
        parakeetEngine.downloadProgress,
        indicConformerEngine.downloadProgress,
        hinglishEngine.downloadProgress,
        senseVoiceEngine.downloadProgress
    ) { parakeetProgress, indicProgress, hinglishProgress, senseVoiceProgress ->
        parakeetProgress ?: indicProgress ?: hinglishProgress ?: senseVoiceProgress
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadProgress.value
            ?: indicConformerEngine.downloadProgress.value
            ?: hinglishEngine.downloadProgress.value
            ?: senseVoiceEngine.downloadProgress.value
    )

    override val isModelDownloaded: StateFlow<Boolean> = combine(
        _selectedModel,
        downloadedModels,
        indicConformerEngine.selectedIndicVariant,
        indicConformerEngine.downloadedIndicVariants
    ) { selected, downloaded, selectedVariant, downloadedVariants ->
        if (selected == SttModelSpec.INDIC_CONFORMER) {
            selectedVariant in downloadedVariants
        } else {
            selected in downloaded
        }
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = computeInitialIsModelDownloaded()
    )

    private fun computeInitialIsModelDownloaded(): Boolean {
        val selected = _selectedModel.value
        return if (selected == SttModelSpec.INDIC_CONFORMER) {
            indicConformerEngine.selectedIndicVariant.value in indicConformerEngine.downloadedIndicVariants.value
        } else {
            selected in (
                parakeetEngine.downloadedModels.value +
                    indicConformerEngine.downloadedModels.value +
                    hinglishEngine.downloadedModels.value +
                    senseVoiceEngine.downloadedModels.value
                )
        }
    }

    init {
        engineScope.launch {
            userPreferencesManager.isInternetAccessEnabled.collect { allowed ->
                if (!allowed) {
                    cancelDownload()
                }
            }
        }
        engineScope.launch {
            userPreferencesManager.sttModel.collect { prefId ->
                val resolved = SttModelSpec.fromId(prefId) ?: computeDefaultModel()
                _selectedModel.value = resolved
            }
        }
        engineScope.launch {
            userPreferencesManager.indicVariantCode.collect { code ->
                indicConformerEngine.selectIndicVariant(IndicConformerVariant.fromCode(code))
            }
        }
    }

    private fun engineFor(spec: SttModelSpec): SpeechToTextEngine = when (spec) {
        SttModelSpec.PARAKEET_ULTRA -> parakeetEngine
        SttModelSpec.INDIC_CONFORMER -> indicConformerEngine
        SttModelSpec.HINGLISH_SWIFT -> hinglishEngine
        SttModelSpec.SENSE_VOICE -> senseVoiceEngine
    }

    override suspend fun selectModel(spec: SttModelSpec) {
        _selectedModel.value = spec
        userPreferencesManager.setSttModel(spec.id)
    }

    override suspend fun selectIndicVariant(variant: IndicConformerVariant) {
        indicConformerEngine.selectIndicVariant(variant)
        userPreferencesManager.setIndicVariantCode(variant.code)
    }

    override fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec =
        _selectedModel.value

    override fun isModelDownloadedSync(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).isModelDownloadedSync(targetSpec)
    }

    override fun isIndicVariantDownloadedSync(variant: IndicConformerVariant): Boolean =
        indicConformerEngine.isIndicVariantDownloadedSync(variant)

    override suspend fun ensureModelDownloaded(spec: SttModelSpec?): Boolean {
        if (!userPreferencesManager.isInternetAccessEnabled.first()) return false
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).ensureModelDownloaded(targetSpec)
    }

    override suspend fun ensureIndicVariantDownloaded(variant: IndicConformerVariant): Boolean {
        if (!userPreferencesManager.isInternetAccessEnabled.first()) return false
        return indicConformerEngine.ensureIndicVariantDownloaded(variant)
    }

    override fun cancelDownload() {
        parakeetEngine.cancelDownload()
        indicConformerEngine.cancelDownload()
        hinglishEngine.cancelDownload()
        senseVoiceEngine.cancelDownload()
    }

    override fun deleteModel(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).deleteModel(targetSpec)
    }

    override fun deleteIndicVariant(variant: IndicConformerVariant): Boolean =
        indicConformerEngine.deleteIndicVariant(variant)

    override fun releaseContext() {
        parakeetEngine.releaseContext()
        indicConformerEngine.releaseContext()
        hinglishEngine.releaseContext()
        senseVoiceEngine.releaseContext()
    }

    override suspend fun transcribe(
        audioFile: File,
        language: String?,
        onPartialResult: ((String) -> Unit)?
    ): Result<TranscriptResult> {
        val effectiveLang = language?.takeIf { it.isNotBlank() } ?: "auto"
        return engineFor(_selectedModel.value).transcribe(audioFile, effectiveLang, onPartialResult)
    }
}
