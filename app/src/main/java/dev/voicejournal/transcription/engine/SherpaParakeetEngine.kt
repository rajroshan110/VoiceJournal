package dev.voicejournal.transcription.engine

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.BuildConfig
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.transcription.M4aDecoder
import dev.voicejournal.transcription.WavToFloatConverter
import dev.voicejournal.transcription.model.ModelFileSpec
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
class SherpaParakeetEngine private constructor(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SpeechToTextEngine {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, Dispatchers.IO)

    companion object {
        private const val TAG = "SherpaParakeetEngine"
        private const val PERF_TAG = "ParakeetPerf"
        private const val SAMPLE_RATE = 16000
        private const val CHUNK_SECONDS = 50
        private const val CHUNK_SAMPLES = SAMPLE_RATE * CHUNK_SECONDS

        fun resolveRedirectUrl(currentUrl: String, redirectLocation: String): String {
            val resolvedUrl = URL(URL(currentUrl), redirectLocation)
            if (!resolvedUrl.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("Insecure redirect to non-HTTPS URL: $resolvedUrl")
            }
            return resolvedUrl.toString()
        }
    }

    private val modelsRootDir: File
        get() = File(context.filesDir, "models")

    private val modelDir: File
        get() = SttModelSpec.PARAKEET_ULTRA.targetDir(modelsRootDir)

    private val mutex = Mutex()
    private val downloadLock = Any()
    private var activeDownloadJob: Job? = null
    @Volatile
    private var activeConnection: HttpURLConnection? = null

    private var cachedRecognizer: OfflineRecognizer? = null
    @Volatile
    private var pendingContextRelease = false

    internal var connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }

    private val _selectedModel = MutableStateFlow(SttModelSpec.PARAKEET_ULTRA)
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
        refreshModelStates()
    }

    private fun isFileValid(file: File, fileSpec: ModelFileSpec): Boolean {
        if (!file.exists()) return false
        return if (fileSpec.sha256 != null) {
            file.length() == fileSpec.expectedSizeBytes
        } else {
            file.length() > 0L
        }
    }

    private fun isAllFilesValid(): Boolean {
        val spec = SttModelSpec.PARAKEET_ULTRA
        return spec.files.all { fileSpec ->
            isFileValid(spec.fileFor(modelsRootDir, fileSpec), fileSpec)
        }
    }

    private fun refreshModelStates() {
        val downloaded = if (isAllFilesValid()) {
            setOf(SttModelSpec.PARAKEET_ULTRA)
        } else {
            emptySet()
        }
        _downloadedModels.value = downloaded
        _isModelDownloaded.value = SttModelSpec.PARAKEET_ULTRA in downloaded
    }

    override suspend fun selectModel(spec: SttModelSpec) {
        if (spec == SttModelSpec.PARAKEET_ULTRA) {
            _selectedModel.value = spec
        }
    }

    override fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec =
        SttModelSpec.PARAKEET_ULTRA

    override fun isModelDownloadedSync(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.PARAKEET_ULTRA
        if (targetSpec != SttModelSpec.PARAKEET_ULTRA) return false
        val valid = isAllFilesValid()
        refreshModelStates()
        return valid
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

    override fun deleteModel(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.PARAKEET_ULTRA
        if (targetSpec != SttModelSpec.PARAKEET_ULTRA) return false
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
            val dir = modelDir
            val deleted = if (dir.exists()) {
                dir.deleteRecursively()
            } else {
                true
            }
            refreshModelStates()
            deleted
        } finally {
            mutex.unlock()
        }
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

    override suspend fun ensureModelDownloaded(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.PARAKEET_ULTRA
        if (targetSpec != SttModelSpec.PARAKEET_ULTRA) return false

        if (isAllFilesValid()) {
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

            try {
                withContext(ioDispatcher + downloadJob) {
                    if (isAllFilesValid()) {
                        refreshModelStates()
                        return@withContext true
                    }

                    modelDir.mkdirs()
                    _downloadingModel.value = targetSpec
                    _downloadProgress.value = 0f

                    val totalExpectedBytes = targetSpec.sizeBytes.coerceAtLeast(1L)
                    var completedBytes = 0L

                    for (fileSpec in targetSpec.files) {
                        ensureActive()
                        val targetFile = targetSpec.fileFor(modelsRootDir, fileSpec)
                        if (isFileValid(targetFile, fileSpec)) {
                            completedBytes += fileSpec.expectedSizeBytes
                            _downloadProgress.value =
                                (completedBytes.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
                            continue
                        }

                        val tempFile = File(modelDir, "${fileSpec.fileName}.tmp")
                        if (tempFile.exists()) tempFile.delete()

                        try {
                            downloadSingleFile(
                                fileSpec = fileSpec,
                                tempFile = tempFile,
                                targetFile = targetFile,
                                completedBytesBefore = completedBytes,
                                totalExpectedBytes = totalExpectedBytes
                            )
                            completedBytes += fileSpec.expectedSizeBytes
                            _downloadProgress.value =
                                (completedBytes.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
                        } catch (e: CancellationException) {
                            if (tempFile.exists()) tempFile.delete()
                            throw e
                        } catch (e: Exception) {
                            logError("Error downloading ${fileSpec.fileName}: ${e.message}", e)
                            if (tempFile.exists()) tempFile.delete()
                            return@withContext false
                        }
                    }

                    refreshModelStates()
                    isAllFilesValid()
                }
            } catch (_: CancellationException) {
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

    private suspend fun downloadSingleFile(
        fileSpec: ModelFileSpec,
        tempFile: File,
        targetFile: File,
        completedBytesBefore: Long,
        totalExpectedBytes: Long
    ) {
        var currentUrl = fileSpec.downloadUrl
        var connection: HttpURLConnection? = null
        var redirects = 0
        val maxRedirects = 5

        try {
            while (redirects < maxRedirects) {
                coroutineContext.ensureActive()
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
                if (status in 300..399) {
                    val newUrl = connection.getHeaderField("Location")
                    connection.disconnect()
                    activeConnection = null
                    if (!newUrl.isNullOrEmpty()) {
                        currentUrl = resolveRedirectUrl(currentUrl, newUrl)
                        redirects++
                        continue
                    }
                }
                break
            }

            if (redirects >= maxRedirects) {
                throw IOException("Exceeded maximum redirect limit ($maxRedirects)")
            }

            val finalConn = connection ?: throw IOException("No HTTP connection established")
            val responseCode = finalConn.responseCode
            if (responseCode !in 200..299) {
                throw IOException("Failed HTTP download for ${fileSpec.fileName} with code $responseCode")
            }

            finalConn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val data = ByteArray(16384)
                    var fileBytes: Long = 0
                    var count: Int
                    while (input.read(data).also { count = it } != -1) {
                        coroutineContext.ensureActive()
                        fileBytes += count
                        val aggregate = completedBytesBefore + fileBytes
                        _downloadProgress.value =
                            (aggregate.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
                        output.write(data, 0, count)
                    }
                    output.flush()
                }
            }
        } finally {
            activeConnection = null
            connection?.disconnect()
        }

        coroutineContext.ensureActive()

        val expectedSha = fileSpec.sha256
        if (expectedSha != null) {
            if (!tempFile.exists() || tempFile.length() != fileSpec.expectedSizeBytes) {
                throw IOException(
                    "Downloaded ${fileSpec.fileName} size (${tempFile.length()}) does not match expected (${fileSpec.expectedSizeBytes})."
                )
            }
            val actualSha = calculateSha256(tempFile)
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                throw SecurityException(
                    "SHA-256 verification failed for ${fileSpec.fileName}! Expected $expectedSha, got $actualSha"
                )
            }
        } else {
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                throw IOException("Downloaded ${fileSpec.fileName} is empty.")
            }
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            throw IOException("Failed to rename temporary file for ${fileSpec.fileName}.")
        }
    }

    private fun getOrInitRecognizer(): OfflineRecognizer {
        cachedRecognizer?.let { return it }

        val spec = SttModelSpec.PARAKEET_ULTRA
        val encoderPath = spec.fileFor(modelsRootDir, spec.files[0]).absolutePath
        val decoderPath = spec.fileFor(modelsRootDir, spec.files[1]).absolutePath
        val joinerPath = spec.fileFor(modelsRootDir, spec.files[2]).absolutePath
        val tokensPath = spec.fileFor(modelsRootDir, spec.files[3]).absolutePath
        val numThreads = SttThreadConfig.calculateNumThreads()

        val startLoad = System.currentTimeMillis()
        val featConfig = FeatureConfig(
            sampleRate = SAMPLE_RATE,
            featureDim = 80
        )
        val transducerConfig = OfflineTransducerModelConfig(
            encoder = encoderPath,
            decoder = decoderPath,
            joiner = joinerPath
        )
        val modelConfig = OfflineModelConfig(
            transducer = transducerConfig,
            tokens = tokensPath,
            numThreads = numThreads,
            provider = "cpu",
            modelType = "nemo_transducer"
        )
        val recognizerConfig = OfflineRecognizerConfig(
            featConfig = featConfig,
            modelConfig = modelConfig,
            decodingMethod = "greedy_search"
        )

        val recognizer = OfflineRecognizer(assetManager = null, config = recognizerConfig)
        val loadDuration = System.currentTimeMillis() - startLoad
        logPerf("[Pipeline Profiler] Parakeet Model Loading: ${loadDuration}ms ($numThreads threads)")
        cachedRecognizer = recognizer
        return recognizer
    }

    private fun releaseContextLocked() {
        pendingContextRelease = false
        cachedRecognizer?.let { recognizer ->
            logDebug("Releasing cached Parakeet OfflineRecognizer")
            try {
                recognizer.release()
            } catch (_: Throwable) {}
            cachedRecognizer = null
        }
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
            try {
                val spec = SttModelSpec.PARAKEET_ULTRA
                if (!isAllFilesValid()) {
                    logDebug("Parakeet model missing/incomplete, downloading...")
                    val downloaded = ensureModelDownloaded(spec)
                    if (!downloaded) {
                        return@withContext Result.failure(
                            Exception("${spec.displayName} model download failed. Please check network connection.")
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

                val recognizer = getOrInitRecognizer()
                val inferStart = System.currentTimeMillis()

                val textBuilder = StringBuilder()
                var offset = 0
                while (offset < floatArray.size) {
                    coroutineContext.ensureActive()
                    val end = minOf(offset + CHUNK_SAMPLES, floatArray.size)
                    val chunk = if (offset == 0 && end == floatArray.size) {
                        floatArray
                    } else {
                        floatArray.copyOfRange(offset, end)
                    }

                    val safeChunk = SttFailureGuidance.normalizeChunkForRecognizer(chunk)
                    val stream = recognizer.createStream()
                    val chunkText = try {
                        stream.acceptWaveform(safeChunk, SAMPLE_RATE)
                        recognizer.decode(stream)
                        SttFailureGuidance.sanitizeRecognizedText(recognizer.getResult(stream).text)
                    } finally {
                        stream.release()
                    }

                    if (chunkText.isNotEmpty()) {
                        if (textBuilder.isNotEmpty()) {
                            textBuilder.append(' ')
                        }
                        textBuilder.append(chunkText)
                        onPartialResult?.invoke(textBuilder.toString())
                    }
                    offset = end
                }

                val inferDuration = System.currentTimeMillis() - inferStart
                logPerf("[Pipeline Profiler] Parakeet Inference Time: ${inferDuration}ms")

                val totalDuration = System.currentTimeMillis() - totalStart
                logPerf("[Pipeline Profiler] === TOTAL PARAKEET TRANSCRIPTION TIME: ${totalDuration}ms ===")

                val cleanText = SttFailureGuidance.sanitizeRecognizedText(textBuilder.toString())
                if (!SttFailureGuidance.isMeaningfulSpeechOutput(cleanText)) {
                    return@withContext Result.failure(
                        SttFailureGuidance.TranscriptionModelException(
                            SttFailureGuidance.buildFailureMessage(spec)
                        )
                    )
                }

                val resolvedLang = language?.takeIf { it.isNotBlank() } ?: "auto"
                Result.success(
                    TranscriptResult(
                        text = cleanText,
                        createdAt = System.currentTimeMillis(),
                        model = spec.displayName,
                        language = resolvedLang,
                        version = spec.version
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                logError("${t.javaClass.simpleName} during Parakeet transcription", t)
                SttFailureGuidance.handleTranscribeThrowable(SttModelSpec.PARAKEET_ULTRA, t) {
                    releaseContextLocked()
                }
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
