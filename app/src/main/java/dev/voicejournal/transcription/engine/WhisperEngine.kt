package dev.voicejournal.transcription.engine

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.BuildConfig
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.transcription.M4aDecoder
import dev.voicejournal.transcription.WavToFloatConverter
import dev.voicejournal.transcription.WhisperLib
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
class WhisperEngine private constructor(
    private val context: Context,
    private val userPreferencesManager: UserPreferencesManager?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SpeechToTextEngine {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        userPreferencesManager: UserPreferencesManager
    ) : this(context, userPreferencesManager, Dispatchers.IO)

    constructor(context: Context) : this(context, null, Dispatchers.IO)

    companion object {
        private const val TAG = "WhisperEngine"
        private const val PERF_TAG = "WhisperPerf"
        private const val SILERO_VAD_ASSET_NAME = "ggml-silero-v5.1.2.bin"
        private val CPU_DIR_REGEX = Regex("^cpu\\d+$")

        fun resolveRedirectUrl(currentUrl: String, redirectLocation: String): String {
            val resolvedUrl = URL(URL(currentUrl), redirectLocation)
            if (!resolvedUrl.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("Insecure redirect to non-HTTPS URL: $resolvedUrl")
            }
            return resolvedUrl.toString()
        }

        fun calculateNumThreads(availableProcessors: Int = Runtime.getRuntime().availableProcessors()): Int {
            val perfCores = countPerformanceAndMidCores()
            val rawThreads = perfCores ?: availableProcessors
            return rawThreads.coerceIn(2, 6)
        }

        private fun countPerformanceAndMidCores(): Int? {
            return try {
                val cpuRoot = File("/sys/devices/system/cpu")
                if (!cpuRoot.exists() || !cpuRoot.isDirectory) return null
                val freqs = cpuRoot.listFiles { file ->
                    file.isDirectory && CPU_DIR_REGEX.matches(file.name)
                }?.mapNotNull { cpuDir ->
                    val freqFile = File(cpuDir, "cpufreq/cpuinfo_max_freq")
                    if (freqFile.exists() && freqFile.canRead()) {
                        freqFile.readText().trim().toLongOrNull()
                    } else {
                        null
                    }
                } ?: return null

                if (freqs.size < 2) return null
                val minFreq = freqs.min()
                val maxFreq = freqs.max()
                if (maxFreq > minFreq) {
                    freqs.count { it > minFreq }
                } else {
                    freqs.size
                }
            } catch (_: Throwable) {
                null
            }
        }
    }

    private val modelsDir: File
        get() = File(context.filesDir, "models")

    private val mutex = Mutex()
    private val engineScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val downloadLock = Any()
    private var activeDownloadJob: Job? = null
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    private var cachedContextPtr: Long = 0L
    @Volatile
    private var loadedModelSpec: SttModelSpec? = null
    @Volatile
    private var pendingContextRelease = false

    internal var connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }

    private val _selectedModel = MutableStateFlow(SttModelSpec.WHISPER_SMALL)
    override val selectedModel: StateFlow<SttModelSpec> = _selectedModel.asStateFlow()

    private val _downloadedModels = MutableStateFlow<Set<SttModelSpec>>(emptySet())
    override val downloadedModels: StateFlow<Set<SttModelSpec>> = _downloadedModels.asStateFlow()

    private val _isModelDownloaded = MutableStateFlow(false)
    override val isModelDownloaded: StateFlow<Boolean> = _isModelDownloaded.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    override val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val _downloadingModel = MutableStateFlow<SttModelSpec?>(null)
    override val downloadingModel: StateFlow<SttModelSpec?> = _downloadingModel.asStateFlow()

    init {
        cleanupLegacyModels()
        refreshModelStates()
    }

    private fun cleanupLegacyModels() {
        try {
            SttModelSpec.cleanupLegacyModels(modelsDir)
        } catch (e: Exception) {
            logError("Failed cleaning legacy model files: ${e.javaClass.simpleName}")
        }
    }

    private fun modelFileFor(spec: SttModelSpec = SttModelSpec.WHISPER_SMALL): File =
        spec.fileFor(modelsDir)

    private fun isModelValid(file: File, spec: SttModelSpec = SttModelSpec.WHISPER_SMALL): Boolean {
        val valid = file.exists() && file.length() > spec.minValidSizeBytes
        logDebug("isModelValid(${spec.id}) for ${file.absolutePath}: $valid (size=${file.length()} bytes)")
        return valid
    }

    private fun refreshModelStates() {
        val downloaded = if (isModelValid(modelFileFor(SttModelSpec.WHISPER_SMALL), SttModelSpec.WHISPER_SMALL)) {
            setOf(SttModelSpec.WHISPER_SMALL)
        } else {
            emptySet()
        }
        _downloadedModels.value = downloaded
        _isModelDownloaded.value = SttModelSpec.WHISPER_SMALL in downloaded
    }

    override suspend fun selectModel(spec: SttModelSpec) {
        if (spec == SttModelSpec.WHISPER_SMALL) {
            _selectedModel.value = spec
            userPreferencesManager?.setWhisperModel(spec.id)
        }
    }

    override fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec =
        SttModelSpec.WHISPER_SMALL

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { fis ->
            val buffer = ByteArray(8192)
            var bytesRead = fis.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = fis.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    override fun isModelDownloadedSync(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.WHISPER_SMALL
        if (targetSpec != SttModelSpec.WHISPER_SMALL) return false
        val valid = isModelValid(modelFileFor(targetSpec), targetSpec)
        refreshModelStates()
        return valid
    }

    override fun deleteModel(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.WHISPER_SMALL
        if (targetSpec != SttModelSpec.WHISPER_SMALL) return false
        if (_downloadingModel.value == targetSpec) {
            cancelDownload()
        }
        if (!mutex.tryLock()) {
            pendingContextRelease = true
            if (!mutex.tryLock()) {
                return false
            }
        }
        return try {
            releaseContextLocked()
            val targetFile = modelFileFor(targetSpec)
            val tempFile = File(modelsDir, "${targetSpec.fileName}.tmp")
            if (tempFile.exists()) {
                tempFile.delete()
            }
            val deleted = if (targetFile.exists()) {
                targetFile.delete()
            } else {
                true
            }
            refreshModelStates()
            deleted
        } finally {
            mutex.unlock()
        }
    }

    override fun cancelDownload() {
        val jobToCancel: Job?
        val connToDisconnect: HttpURLConnection?
        synchronized(downloadLock) {
            jobToCancel = activeDownloadJob
            connToDisconnect = activeConnection
            activeDownloadJob = null
            activeConnection = null
        }
        jobToCancel?.cancel()
        try {
            connToDisconnect?.disconnect()
        } catch (_: Exception) {}
        _downloadProgress.value = null
        _downloadingModel.value = null
    }

    override suspend fun ensureModelDownloaded(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.WHISPER_SMALL
        if (targetSpec != SttModelSpec.WHISPER_SMALL) return false

        val targetFile = modelFileFor(targetSpec)
        if (isModelValid(targetFile, targetSpec)) {
            refreshModelStates()
            return true
        }

        return withContext(ioDispatcher) {
            val callerJob = coroutineContext[Job]
            val downloadJob = Job(callerJob)
            val previousJob: Job?
            val previousConn: HttpURLConnection?
            synchronized(downloadLock) {
                previousJob = activeDownloadJob
                previousConn = activeConnection
                activeDownloadJob = downloadJob
            }
            if (previousJob != null && previousJob.isActive) {
                previousJob.cancel()
                try {
                    previousConn?.disconnect()
                } catch (_: Exception) {}
                previousJob.join()
            }

            val tempFile = File(modelsDir, "${targetSpec.fileName}.tmp")
            try {
                withContext(ioDispatcher + downloadJob) {
                    if (isModelValid(targetFile, targetSpec)) {
                        refreshModelStates()
                        return@withContext true
                    }

                    modelsDir.mkdirs()
                    if (tempFile.exists()) tempFile.delete()

                    _downloadingModel.value = targetSpec
                    _downloadProgress.value = 0f

                    val fileSpec = targetSpec.files.first()
                    val urlStr = fileSpec.downloadUrl
                    logDebug("Attempting to download ${targetSpec.displayName} from: $urlStr")
                    try {
                        _downloadProgress.value = 0f
                        var currentUrl = urlStr
                        var connection: HttpURLConnection? = null
                        var redirects = 0
                        val maxRedirects = 5

                        try {
                            while (redirects < maxRedirects) {
                                ensureActive()
                                val url = URL(currentUrl)
                                if (!url.protocol.equals("https", ignoreCase = true)) {
                                    throw SecurityException("Non-HTTPS URL rejected: $currentUrl")
                                }
                                connection = connectionFactory(url)
                                activeConnection = connection
                                connection.connectTimeout = 15000
                                connection.readTimeout = 30000
                                connection.instanceFollowRedirects = false
                                connection.setRequestProperty(
                                    "User-Agent",
                                    "Mozilla/5.0 (Android; Mobile; rv:109.0) Gecko/109.0 Firefox/115.0"
                                )

                                val status = connection.responseCode
                                logDebug("HTTP status $status for $currentUrl")
                                if (status in 300..399) {
                                    val newUrl = connection.getHeaderField("Location")
                                    connection.disconnect()
                                    activeConnection = null
                                    if (!newUrl.isNullOrEmpty()) {
                                        val resolvedUrl = resolveRedirectUrl(currentUrl, newUrl)
                                        logDebug("Redirecting to: $resolvedUrl")
                                        currentUrl = resolvedUrl
                                        redirects++
                                        continue
                                    }
                                }
                                break
                            }

                            if (redirects >= maxRedirects) {
                                logError("Exceeded maximum redirect limit ($maxRedirects)")
                                return@withContext false
                            }

                            val finalConn = connection ?: return@withContext false
                            val responseCode = finalConn.responseCode
                            if (responseCode !in 200..299) {
                                logError("Failed HTTP download with code $responseCode")
                                return@withContext false
                            }

                            val fileLength = finalConn.contentLengthLong.takeIf { it > 0L }
                                ?: fileSpec.expectedSizeBytes
                            logDebug("Download started, expected size: $fileLength bytes")

                            finalConn.inputStream.use { input ->
                                FileOutputStream(tempFile).use { output ->
                                    val data = ByteArray(16384)
                                    var total: Long = 0
                                    var count: Int
                                    while (input.read(data).also { count = it } != -1) {
                                        ensureActive()
                                        total += count
                                        if (fileLength > 0) {
                                            _downloadProgress.value = (total.toFloat() / fileLength.toFloat()).coerceIn(0f, 1f)
                                        }
                                        output.write(data, 0, count)
                                    }
                                    output.flush()
                                }
                            }
                        } finally {
                            activeConnection = null
                            connection?.disconnect()
                        }

                        ensureActive()
                        logDebug("Finished downloading temp file size: ${tempFile.length()} bytes")

                        val minGuardBytes = minOf(fileSpec.expectedSizeBytes, SttModelSpec.MIN_VALID_MODEL_BYTES)
                        if (tempFile.exists() && tempFile.length() >= minGuardBytes && tempFile.length() == fileSpec.expectedSizeBytes) {
                            val expectedSha = fileSpec.sha256
                            if (!expectedSha.isNullOrBlank()) {
                                val actualSha = calculateSha256(tempFile)
                                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                                    throw SecurityException(
                                        "SHA-256 verification failed for ${fileSpec.fileName}! Expected $expectedSha, got $actualSha"
                                    )
                                }
                            }

                            if (targetFile.exists()) targetFile.delete()
                            val renamed = tempFile.renameTo(targetFile)
                            if (renamed) {
                                refreshModelStates()
                                logDebug("Successfully saved ${fileSpec.fileName} to ${targetFile.absolutePath}")
                                return@withContext true
                            } else {
                                throw IOException("Failed to rename temporary model file.")
                            }
                        } else {
                            throw IOException("Downloaded file size (${tempFile.length()}) does not match expected (${fileSpec.expectedSizeBytes}).")
                        }
                    } catch (e: CancellationException) {
                        if (tempFile.exists()) tempFile.delete()
                        throw e
                    } catch (e: Exception) {
                        logError("Error downloading model ${targetSpec.id} from $urlStr: ${e.message}", e)
                        if (tempFile.exists()) tempFile.delete()
                    }

                    false
                }
            } catch (_: CancellationException) {
                if (tempFile.exists()) tempFile.delete()
                callerJob?.ensureActive()
                false
            } finally {
                synchronized(downloadLock) {
                    if (activeDownloadJob === downloadJob) {
                        activeDownloadJob = null
                    }
                    activeConnection = null
                }
                if (!downloadJob.isCompleted) {
                    downloadJob.cancel()
                }
                _downloadProgress.value = null
                _downloadingModel.value = null
                refreshModelStates()
            }
        }
    }

    private fun ensureSileroVadModelPath(): String? {
        return try {
            val vadFile = File(modelsDir, SILERO_VAD_ASSET_NAME)
            if (vadFile.exists() && vadFile.length() > 0L) {
                return vadFile.absolutePath
            }
            modelsDir.mkdirs()
            val tempFile = File(modelsDir, "$SILERO_VAD_ASSET_NAME.tmp")
            context.assets.open(SILERO_VAD_ASSET_NAME).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            if (tempFile.exists() && tempFile.length() > 0L) {
                if (vadFile.exists()) vadFile.delete()
                if (tempFile.renameTo(vadFile)) {
                    return vadFile.absolutePath
                }
            }
            if (tempFile.exists()) tempFile.delete()
            null
        } catch (e: Exception) {
            logDebug("Silero VAD asset unavailable (${e.javaClass.simpleName}); proceeding without VAD")
            null
        }
    }

    private fun getOrInitContext(spec: SttModelSpec, modelFile: File): Long {
        if (cachedContextPtr != 0L && loadedModelSpec == spec) {
            logPerf("[Pipeline Profiler] Model Loading: 0ms (Reusing cached context ptr: $cachedContextPtr for ${spec.id})")
            return cachedContextPtr
        }
        if (cachedContextPtr != 0L) {
            releaseContextLocked()
        }

        val startLoad = System.currentTimeMillis()
        val nativeLibDir = try {
            context.applicationInfo?.nativeLibraryDir ?: ""
        } catch (_: Throwable) {
            ""
        }
        val ptr = WhisperLib.initContext(modelFile.absolutePath, nativeLibDir)
        val loadDuration = System.currentTimeMillis() - startLoad
        logPerf("[Pipeline Profiler] Model Loading: ${loadDuration}ms (Model file: ${modelFile.name}, ${modelFile.length()} bytes)")
        if (ptr != 0L) {
            cachedContextPtr = ptr
            loadedModelSpec = spec
        }
        return ptr
    }

    private fun releaseContextLocked() {
        pendingContextRelease = false
        if (cachedContextPtr != 0L) {
            logDebug("Releasing cached Whisper context ptr: $cachedContextPtr (${loadedModelSpec?.id})")
            WhisperLib.freeContext(cachedContextPtr)
            cachedContextPtr = 0L
        }
        loadedModelSpec = null
    }

    override fun releaseContext() {
        if (mutex.tryLock()) {
            try {
                releaseContextLocked()
            } finally {
                mutex.unlock()
            }
        } else {
            pendingContextRelease = true
            if (mutex.tryLock()) {
                try {
                    if (pendingContextRelease) {
                        releaseContextLocked()
                    }
                } finally {
                    mutex.unlock()
                }
            }
        }
    }

    override suspend fun transcribe(
        audioFile: File,
        language: String?,
        onPartialResult: ((String) -> Unit)?
    ): Result<TranscriptResult> = withContext(Dispatchers.Default) {
        mutex.withLock {
            val totalStart = System.currentTimeMillis()
            var accumulatedText = ""
            try {
                val activeSpec = SttModelSpec.WHISPER_SMALL
                val modelFile = modelFileFor(activeSpec)
                logDebug("transcribe requested for file: ${audioFile.absolutePath} (size: ${audioFile.length()} bytes), model=${activeSpec.id}")

                if (loadedModelSpec != null && loadedModelSpec != activeSpec) {
                    releaseContextLocked()
                }

                if (!isModelValid(modelFile, activeSpec)) {
                    logDebug("Model ${activeSpec.id} invalid/missing, downloading...")
                    val downloaded = ensureModelDownloaded(activeSpec)
                    if (!downloaded) {
                        return@withContext Result.failure(
                            Exception("${activeSpec.displayName} model download failed. Please check network connection.")
                        )
                    }
                }

                if (!audioFile.exists() || audioFile.length() == 0L) {
                    return@withContext Result.failure(Exception("Audio file does not exist or contains no data."))
                }

                val decodeStart = System.currentTimeMillis()
                val extension = audioFile.extension.lowercase()
                val floatArray = when (extension) {
                    "wav" -> WavToFloatConverter.convertWavToFloatArray(audioFile)
                    "m4a" -> M4aDecoder.decodeM4aToFloatArray(audioFile)
                    else -> return@withContext Result.failure(Exception("Unsupported audio format: .$extension"))
                }
                val decodeDuration = System.currentTimeMillis() - decodeStart
                logPerf("[Pipeline Profiler] Audio Decode & Resample Time: ${decodeDuration}ms (${floatArray.size} samples at 16kHz)")

                if (floatArray.isEmpty()) {
                    return@withContext Result.failure(Exception("Audio file contains no decodable frames."))
                }

                var contextPtr = getOrInitContext(activeSpec, modelFile)
                if (contextPtr == 0L) {
                    logError("Failed to initialize Whisper engine context for ${activeSpec.id}. Model may be corrupted. Attempting redownload...")
                    if (modelFile.exists()) modelFile.delete()
                    refreshModelStates()
                    val downloaded = ensureModelDownloaded(activeSpec)
                    if (downloaded) {
                        contextPtr = getOrInitContext(activeSpec, modelFile)
                    }
                    if (contextPtr == 0L) {
                        return@withContext Result.failure(Exception("Failed to initialize Whisper engine context even after redownload."))
                    }
                }

                val numThreads = calculateNumThreads()
                val targetLang = language?.takeIf { it.isNotBlank() }
                    ?: userPreferencesManager?.transcriptionLanguage?.first()?.takeIf { it.isNotBlank() }
                    ?: "auto"
                val vadModelPath = ensureSileroVadModelPath()

                val inferStart = System.currentTimeMillis()
                logPerf("[Pipeline Profiler] Starting Whisper inference (${activeSpec.id}) with $numThreads threads, lang='$targetLang', vad=${vadModelPath != null}...")
                val rawText = WhisperLib.fullTranscribe(
                    contextPtr = contextPtr,
                    audioSamples = floatArray,
                    numThreads = numThreads,
                    language = targetLang,
                    initialPrompt = null,
                    vadModelPath = vadModelPath,
                    callback = { segmentText ->
                        accumulatedText += segmentText
                        onPartialResult?.invoke(accumulatedText.trim())
                    }
                )
                val inferDuration = System.currentTimeMillis() - inferStart
                logPerf("[Pipeline Profiler] Whisper Inference Time: ${inferDuration}ms")

                val totalDuration = System.currentTimeMillis() - totalStart
                logPerf("[Pipeline Profiler] === TOTAL TRANSCRIPTION TIME: ${totalDuration}ms ===")

                if (rawText.startsWith("Error:") || rawText.startsWith("Unsupported language detected")) {
                    return@withContext Result.failure(Exception(rawText))
                }

                if (rawText.isBlank() || rawText == "Transcription failed") {
                    return@withContext Result.failure(Exception("No clear speech detected in audio."))
                }

                val detectedLang = try {
                    WhisperLib.getLastDetectedLanguage(contextPtr).takeIf { it.isNotBlank() } ?: targetLang
                } catch (_: Throwable) {
                    targetLang
                }

                val cleanText = rawText.trim()
                Result.success(
                    TranscriptResult(
                        text = cleanText,
                        createdAt = System.currentTimeMillis(),
                        model = activeSpec.displayName,
                        language = detectedLang,
                        version = activeSpec.version
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                logError("OutOfMemoryError during transcription")
                releaseContextLocked()
                Result.failure(Exception("Insufficient memory to run transcription."))
            } catch (e: Exception) {
                logError("Exception during transcription: ${e.javaClass.simpleName}")
                Result.failure(e)
            } finally {
                val transcribeCacheDir = MediaStorageManager.getTranscribeCacheDir(context)
                val isTempCopy = try {
                    audioFile.parentFile?.canonicalFile == transcribeCacheDir.canonicalFile
                } catch (_: Exception) {
                    audioFile.parentFile == transcribeCacheDir
                }
                if (isTempCopy && audioFile.exists()) {
                    try {
                        audioFile.delete()
                    } catch (_: Exception) {}
                }
                if (pendingContextRelease) {
                    releaseContextLocked()
                }
            }
        }
    }

    private fun logDebug(message: String) {
        if (!BuildConfig.DEBUG) return
        try {
            Log.d(TAG, message)
        } catch (_: Throwable) {}
    }

    private fun logPerf(message: String) {
        if (!BuildConfig.DEBUG) return
        try {
            Log.d(PERF_TAG, message)
        } catch (_: Throwable) {}
    }

    private fun logError(message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null && BuildConfig.DEBUG) {
                Log.e(TAG, message, throwable)
            } else {
                Log.e(TAG, message)
            }
        } catch (_: Throwable) {}
    }
}
