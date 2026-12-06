package dev.voicejournal.transcription.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import dev.voicejournal.transcription.model.WhisperLanguage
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
    private val whisperEngine: WhisperEngine,
    private val userPreferencesManager: UserPreferencesManager,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SpeechToTextEngine {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        parakeetEngine: SherpaParakeetEngine,
        whisperEngine: WhisperEngine,
        userPreferencesManager: UserPreferencesManager
    ) : this(context, parakeetEngine, whisperEngine, userPreferencesManager, Dispatchers.IO)

    private val engineScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private fun computeDefaultModel(): SttModelSpec {
        val hasParakeet = parakeetEngine.isModelDownloadedSync(SttModelSpec.PARAKEET_ULTRA)
        val hasWhisper = whisperEngine.isModelDownloadedSync(SttModelSpec.WHISPER_SMALL)
        return if (!hasParakeet && hasWhisper) {
            SttModelSpec.WHISPER_SMALL
        } else {
            SttModelSpec.PARAKEET_ULTRA
        }
    }

    private val _selectedModel = MutableStateFlow(computeDefaultModel())
    override val selectedModel: StateFlow<SttModelSpec> = _selectedModel.asStateFlow()

    override val downloadedModels: StateFlow<Set<SttModelSpec>> = combine(
        parakeetEngine.downloadedModels,
        whisperEngine.downloadedModels
    ) { parakeetDownloaded, whisperDownloaded ->
        parakeetDownloaded + whisperDownloaded
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadedModels.value + whisperEngine.downloadedModels.value
    )

    override val downloadingModel: StateFlow<SttModelSpec?> = combine(
        parakeetEngine.downloadingModel,
        whisperEngine.downloadingModel
    ) { parakeetDownloading, whisperDownloading ->
        parakeetDownloading ?: whisperDownloading
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadingModel.value ?: whisperEngine.downloadingModel.value
    )

    override val downloadProgress: StateFlow<Float?> = combine(
        parakeetEngine.downloadProgress,
        whisperEngine.downloadProgress
    ) { parakeetProgress, whisperProgress ->
        parakeetProgress ?: whisperProgress
    }.stateIn(
        scope = engineScope,
        started = SharingStarted.Eagerly,
        initialValue = parakeetEngine.downloadProgress.value ?: whisperEngine.downloadProgress.value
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
            parakeetEngine.downloadedModels.value + whisperEngine.downloadedModels.value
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
        SttModelSpec.WHISPER_SMALL -> whisperEngine
    }

    override suspend fun selectModel(spec: SttModelSpec) {
        _selectedModel.value = spec
        userPreferencesManager.setWhisperModel(spec.id)
    }

    override fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec {
        return if (!WhisperLanguage.isParakeetSupported(languageCode)) {
            SttModelSpec.WHISPER_SMALL
        } else {
            _selectedModel.value
        }
    }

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
        whisperEngine.cancelDownload()
    }

    override fun deleteModel(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        return engineFor(targetSpec).deleteModel(targetSpec)
    }

    override fun releaseContext() {
        parakeetEngine.releaseContext()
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

        if (!WhisperLanguage.isParakeetSupported(effectiveLang)) {
            if (!whisperEngine.isModelDownloadedSync(SttModelSpec.WHISPER_SMALL)) {
                val langName = WhisperLanguage.fromCode(effectiveLang).displayName
                return Result.failure(
                    Exception(
                        "Whisper Small (Hindi & Global) model is required for $langName. Please download it in Settings."
                    )
                )
            }
            return whisperEngine.transcribe(audioFile, effectiveLang, onPartialResult)
        }

        return engineFor(_selectedModel.value).transcribe(audioFile, effectiveLang, onPartialResult)
    }
}
