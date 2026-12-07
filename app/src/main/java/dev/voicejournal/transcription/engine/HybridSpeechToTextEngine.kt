package dev.voicejournal.transcription.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.local.datastore.UserPreferencesManager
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
    private val whisperEngine: WhisperEngine,
    private val userPreferencesManager: UserPreferencesManager,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SpeechToTextEngine {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        parakeetEngine: SherpaParakeetEngine,
        indicConformerEngine: SherpaIndicConformerEngine,
        whisperEngine: WhisperEngine,
        userPreferencesManager: UserPreferencesManager
    ) : this(context, parakeetEngine, indicConformerEngine, whisperEngine, userPreferencesManager, Dispatchers.IO)

    private val engineScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private fun computeDefaultModel(): SttModelSpec {
        val hasParakeet = parakeetEngine.isModelDownloadedSync(SttModelSpec.PARAKEET_ULTRA)
        if (hasParakeet) return SttModelSpec.PARAKEET_ULTRA
        val hasIndic = indicConformerEngine.isModelDownloadedSync(SttModelSpec.INDIC_CONFORMER_HI)
        if (hasIndic) return SttModelSpec.INDIC_CONFORMER_HI
        val hasWhisper = whisperEngine.isModelDownloadedSync(SttModelSpec.WHISPER_SMALL)
        if (hasWhisper) return SttModelSpec.WHISPER_SMALL
        return SttModelSpec.PARAKEET_ULTRA
    }

    private val _selectedModel = MutableStateFlow(computeDefaultModel())
    override val selectedModel: StateFlow<SttModelSpec> = _selectedModel.asStateFlow()

    override val downloadedModels: StateFlow<Set<SttModelSpec>> = combine(
        parakeetEngine.downloadedModels,
        indicConformerEngine.downloadedModels,
        whisperEngine.downloadedModels
    ) { parakeetDownloaded, indicDownloaded, whisperDownloaded ->
        parakeetDownloaded + indicDownloaded + whisperDownloaded
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadedModels.value +
            indicConformerEngine.downloadedModels.value +
            whisperEngine.downloadedModels.value
    )

    override val downloadingModel: StateFlow<SttModelSpec?> = combine(
        parakeetEngine.downloadingModel,
        indicConformerEngine.downloadingModel,
        whisperEngine.downloadingModel
    ) { parakeetDownloading, indicDownloading, whisperDownloading ->
        parakeetDownloading ?: indicDownloading ?: whisperDownloading
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadingModel.value
            ?: indicConformerEngine.downloadingModel.value
            ?: whisperEngine.downloadingModel.value
    )

    override val downloadProgress: StateFlow<Float?> = combine(
        parakeetEngine.downloadProgress,
        indicConformerEngine.downloadProgress,
        whisperEngine.downloadProgress
    ) { parakeetProgress, indicProgress, whisperProgress ->
        parakeetProgress ?: indicProgress ?: whisperProgress
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadProgress.value
            ?: indicConformerEngine.downloadProgress.value
            ?: whisperEngine.downloadProgress.value
    )

    override val isModelDownloaded: StateFlow<Boolean> = combine(
        _selectedModel,
        downloadedModels
    ) { selected, downloaded ->
        selected in downloaded
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = _selectedModel.value in (
            parakeetEngine.downloadedModels.value +
                indicConformerEngine.downloadedModels.value +
                whisperEngine.downloadedModels.value
        )
    )

    init {
        SttModelSpec.cleanupLegacyModels(File(context.filesDir, "models"))
        engineScope.launch {
            userPreferencesManager.whisperModel.collect { prefId ->
                val resolved = SttModelSpec.fromId(prefId) ?: computeDefaultModel()
                _selectedModel.value = resolved
            }
        }
    }

    private fun engineFor(spec: SttModelSpec): SpeechToTextEngine = when (spec) {
        SttModelSpec.PARAKEET_ULTRA -> parakeetEngine
        SttModelSpec.INDIC_CONFORMER_HI -> indicConformerEngine
        SttModelSpec.WHISPER_SMALL -> whisperEngine
    }

    override suspend fun selectModel(spec: SttModelSpec) {
        _selectedModel.value = spec
        userPreferencesManager.setWhisperModel(spec.id)
    }

    override fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec =
        _selectedModel.value

    override fun isModelDownloadedSync(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).isModelDownloadedSync(targetSpec)
    }

    override suspend fun ensureModelDownloaded(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).ensureModelDownloaded(targetSpec)
    }

    override fun cancelDownload() {
        parakeetEngine.cancelDownload()
        indicConformerEngine.cancelDownload()
        whisperEngine.cancelDownload()
    }

    override fun deleteModel(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).deleteModel(targetSpec)
    }

    override fun releaseContext() {
        parakeetEngine.releaseContext()
        indicConformerEngine.releaseContext()
        whisperEngine.releaseContext()
    }

    override suspend fun transcribe(
        audioFile: File,
        language: String?,
        onPartialResult: ((String) -> Unit)?
    ): Result<TranscriptResult> {
        val effectiveLang = language?.takeIf { it.isNotBlank() }
            ?: userPreferencesManager.transcriptionLanguage.first().takeIf { it.isNotBlank() }
            ?: "auto"

        return engineFor(_selectedModel.value).transcribe(audioFile, effectiveLang, onPartialResult)
    }
}
