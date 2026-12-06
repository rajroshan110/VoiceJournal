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
import dev.voicejournal.transcription.model.DeviceCapabilityAdvisor
import dev.voicejournal.transcription.model.TranscriptResult
import dev.voicejournal.transcription.model.WhisperModelSpec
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
import kotlinx.coroutines.launch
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
        private val LEGACY_MODEL_FILES = listOf(
            "ggml-base-q5_1.bin",
            "ggml-base-q5_1.bin.tmp"
        )

        fun resolveRedirectUrl(currentUrl: String, redirectLocation: String): String {
            val resolvedUrl = URL(URL(currentUrl), redirectLocation)
            if (!resolvedUrl.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("Insecure redirect to non-HTTPS URL: $resolvedUrl")
            }
            return resolvedUrl.toString()
        }

        fun calculateNumThreads(availableProcessors: Int = Runtime.getRuntime().availableProcessors()): Int =
            availableProcessors.coerceIn(2, 4)
    }

    private val modelsDir: File
        get() = File(context.filesDir, "models")

    private val mutex = Mutex()
    private val engineScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val downloadLock = Any()
    private var activeDownloadJob: Job? = null
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    // Model Context Cache (guarded by mutex)
    private var cachedContextPtr: Long = 0L
    @Volatile
    private var loadedModelSpec: WhisperModelSpec? = null
    @Volatile
    private var pendingContextRelease = false

    internal var connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }

    private val initialSpec: WhisperModelSpec = DeviceCapabilityAdvisor.recommendedModel(context)

    private val _selectedModel = MutableStateFlow(initialSpec)
    override val selectedModel: StateFlow<WhisperModelSpec> = _selectedModel.asStateFlow()

    private val _downloadedModels = MutableStateFlow<Set<WhisperModelSpec>>(emptySet())
    override val downloadedModels: StateFlow<Set<WhisperModelSpec>> = _downloadedModels.asStateFlow()

    private val _isModelDownloaded = MutableStateFlow(false)
    override val isModelDownloaded: StateFlow<Boolean> = _isModelDownloaded.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    override val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val _downloadingModel = MutableStateFlow<WhisperModelSpec?>(null)
    override val downloadingModel: StateFlow<WhisperModelSpec?> = _downloadingModel.asStateFlow()

    init {
        cleanupLegacyModels()
        refreshModelStates(initialSpec)

        if (userPreferencesManager != null) {
            engineScope.launch {
                userPreferencesManager.whisperModel.collect { prefId ->
                    val resolved = WhisperModelSpec.fromId(prefId)
                        ?: DeviceCapabilityAdvisor.recommendedModel(context)
                    applySelectedModel(resolved)
                }
            }
        }
    }

    private fun cleanupLegacyModels() {
        try {
            val dir = modelsDir
            if (!dir.exists()) return
            for (legacyName in LEGACY_MODEL_FILES) {
                val legacyFile = File(dir, legacyName)
                if (legacyFile.exists()) {
                    val deleted = legacyFile.delete()
                    logDebug("Removed legacy model artifact ${legacyFile.name}: $deleted")
                }
            }
        } catch (e: Exception) {
            logError("Failed cleaning legacy model files: ${e.javaClass.simpleName}")
        }
    }

    private fun modelFileFor(spec: WhisperModelSpec): File = File(modelsDir, spec.fileName)

    private fun isModelValid(file: File, spec: WhisperModelSpec): Boolean {
        val valid = file.exists() && file.length() > spec.minValidSizeBytes
        logDebug("isModelValid(${spec.id}) for ${file.absolutePath}: $valid (size=${file.length()} bytes)")
        return valid
    }

    private fun scanDownloadedModels(): Set<WhisperModelSpec> {
        return WhisperModelSpec.entries.filterTo(linkedSetOf()) { spec ->
            isModelValid(modelFileFor(spec), spec)
        }
    }

    private fun refreshModelStates(activeSpec: WhisperModelSpec = _selectedModel.value) {
        val downloaded = scanDownloadedModels()
        _downloadedModels.value = downloaded
        _isModelDownloaded.value = activeSpec in downloaded
    }

    private fun applySelectedModel(spec: WhisperModelSpec) {
        val previous = _selectedModel.value
        _selectedModel.value = spec
        refreshModelStates(spec)
        if (previous != spec && loadedModelSpec != null && loadedModelSpec != spec) {
            releaseContext()
        }
    }

    override suspend fun selectModel(spec: WhisperModelSpec) {
        applySelectedModel(spec)
        userPreferencesManager?.setWhisperModel(spec.id)
    }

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

    override fun isModelDownloadedSync(spec: WhisperModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        val valid = isModelValid(modelFileFor(targetSpec), targetSpec)
        refreshModelStates()
        return valid
    }

    override fun deleteModel(spec: WhisperModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
        if (_downloadingModel.value == targetSpec) {
            cancelDownload()
        }
        if (loadedModelSpec == targetSpec || spec == null) {
            releaseContext()
        }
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
        return deleted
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

    override suspend fun ensureModelDownloaded(spec: WhisperModelSpec?): Boolean {
        val targetSpec = spec ?: _selectedModel.value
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

                    for (urlStr in targetSpec.downloadUrls) {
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
                                    continue
                                }

                                val finalConn = connection ?: continue
                                val responseCode = finalConn.responseCode
                                if (responseCode !in 200..299) {
                                    logError("Failed HTTP download with code $responseCode")
                                    continue
                                }

                                val fileLength = finalConn.contentLengthLong.takeIf { it > 0L }
                                    ?: targetSpec.expectedSizeBytes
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

                            val minGuardBytes = minOf(targetSpec.expectedSizeBytes, WhisperModelSpec.MIN_VALID_MODEL_BYTES)
                            if (tempFile.exists() && tempFile.length() >= minGuardBytes && tempFile.length() == targetSpec.expectedSizeBytes) {
                                val actualSha = calculateSha256(tempFile)
                                if (!actualSha.equals(targetSpec.sha256, ignoreCase = true)) {
                                    throw SecurityException(
                                        "SHA-256 verification failed for ${targetSpec.fileName}! Expected ${targetSpec.sha256}, got $actualSha"
                                    )
                                }

                                if (targetFile.exists()) targetFile.delete()
                                val renamed = tempFile.renameTo(targetFile)
                                if (renamed) {
                                    refreshModelStates()
                                    logDebug("Successfully saved ${targetSpec.fileName} to ${targetFile.absolutePath}")
                                    return@withContext true
                                } else {
                                    throw IOException("Failed to rename temporary model file.")
                                }
                            } else {
                                throw IOException("Downloaded file size (${tempFile.length()}) does not match expected (${targetSpec.expectedSizeBytes}).")
                            }
                        } catch (e: CancellationException) {
                            if (tempFile.exists()) tempFile.delete()
                            throw e
                        } catch (e: Exception) {
                            logError("Error downloading model ${targetSpec.id} from $urlStr: ${e.message}", e)
                            if (tempFile.exists()) tempFile.delete()
                        }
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

    private fun getOrInitContext(spec: WhisperModelSpec, modelFile: File): Long {
        if (cachedContextPtr != 0L && loadedModelSpec == spec) {
            logPerf("[Pipeline Profiler] Model Loading: 0ms (Reusing cached context ptr: $cachedContextPtr for ${spec.id})")
            return cachedContextPtr
        }
        if (cachedContextPtr != 0L) {
            releaseContextLocked()
        }

        val startLoad = System.currentTimeMillis()
        val ptr = WhisperLib.initContext(modelFile.absolutePath)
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
            // Avoid freeing cachedContextPtr while transcribe() holds the mutex; defer to finally.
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
                val activeSpec = _selectedModel.value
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

                // 1. Audio Decoding & Resampling Timing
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

                // 2. Model Context Retrieval
                var contextPtr = getOrInitContext(activeSpec, modelFile)
                if (contextPtr == 0L) {
                    logError("Failed to initialize Whisper engine context for ${activeSpec.id}. Model may be corrupted. Attempting redownload...")
                    if (modelFile.exists()) modelFile.delete()
                    refreshModelStates(activeSpec)
                    val downloaded = ensureModelDownloaded(activeSpec)
                    if (downloaded) {
                        contextPtr = getOrInitContext(activeSpec, modelFile)
                    }
                    if (contextPtr == 0L) {
                        return@withContext Result.failure(Exception("Failed to initialize Whisper engine context even after redownload."))
                    }
                }

                // 3. Optimal Thread Scheduling & Language Setting (Default: preference or "auto")
                val numThreads = calculateNumThreads()
                val targetLang = language?.takeIf { it.isNotBlank() }
                    ?: userPreferencesManager?.transcriptionLanguage?.first()?.takeIf { it.isNotBlank() }
                    ?: "auto"

                // 4. Native Whisper Inference & Real-Time Partial Callback
                val inferStart = System.currentTimeMillis()
                logPerf("[Pipeline Profiler] Starting Whisper inference (${activeSpec.id}) with $numThreads threads, lang='$targetLang'...")
                val rawText = WhisperLib.fullTranscribe(
                    contextPtr = contextPtr,
                    audioSamples = floatArray,
                    numThreads = numThreads,
                    language = targetLang,
                    initialPrompt = null,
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
