package dev.voicejournal.transcription.engine

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.voicejournal.BuildConfig
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.transcription.M4aDecoder
import dev.voicejournal.transcription.WavToFloatConverter
import dev.voicejournal.transcription.model.IndicConformerVariant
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
import kotlin.math.sqrt

@Singleton
class SherpaIndicConformerEngine private constructor(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SpeechToTextEngine {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, Dispatchers.IO)

    companion object {
        private const val TAG = "SherpaIndicConformerEngine"
        private const val PERF_TAG = "IndicConformerPerf"
        private const val LEGACY_MODEL_DIR_NAME = "indicconformer-hi-int8"
        private const val LEGACY_HI_MODEL_FILE_NAME = "model.int8-matmul.onnx"
        private const val SAMPLE_RATE = 16000
        private const val FRAME_MS = 20
        private const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000
        private const val SILENCE_RMS_THRESHOLD = 0.01f
        private const val MIN_SILENCE_FRAMES = 18 // 360 ms (>= 350 ms pause)
        private const val MIN_CHUNK_SAMPLES = SAMPLE_RATE * 3 // 3 s min chunk
        private const val HARD_MAX_CHUNK_SAMPLES = SAMPLE_RATE * 22 // 22 s max chunk

        private val TERMINAL_PUNCTUATION = setOf('।', '॥', '.', '?', '!', '؟')

        private val DEVANAGARI_INTERROGATIVE_WORDS = setOf(
            "क्या", "क्यों", "कब", "कहाँ", "कहां", "कैसे", "कौन",
            "किसने", "किसको", "किसका", "किसकी", "कितना", "कितनी", "कितने",
            "किधर", "किसलिए"
        )

        private val PERSO_ARABIC_INTERROGATIVE_WORDS = setOf(
            "کیا", "کیوں", "کب", "کہاں", "کیسے", "کون",
            "کتنا", "کتنی", "کتنے", "کدھر"
        )

        private val PERSO_ARABIC_VARIANT_CODES = setOf("ur", "ks")

        fun resolveRedirectUrl(currentUrl: String, redirectLocation: String): String {
            val resolvedUrl = URL(URL(currentUrl), redirectLocation)
            if (!resolvedUrl.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("Insecure redirect to non-HTTPS URL: $resolvedUrl")
            }
            return resolvedUrl.toString()
        }

        internal fun segmentAudioByPauses(samples: FloatArray): List<IntRange> {
            if (samples.isEmpty()) return emptyList()
            if (samples.size <= MIN_CHUNK_SAMPLES) return listOf(0 until samples.size)

            val segments = mutableListOf<IntRange>()
            var chunkStart = 0
            var consecutiveSilenceFrames = 0
            var frameStart = 0

            while (frameStart < samples.size) {
                val frameEnd = minOf(frameStart + FRAME_SAMPLES, samples.size)
                var sumSquares = 0.0
                for (i in frameStart until frameEnd) {
                    val v = samples[i].toDouble()
                    sumSquares += v * v
                }
                val rms = sqrt(sumSquares / (frameEnd - frameStart)).toFloat()
                if (rms < SILENCE_RMS_THRESHOLD) {
                    consecutiveSilenceFrames++
                } else {
                    consecutiveSilenceFrames = 0
                }

                val chunkSamples = frameEnd - chunkStart
                if (chunkSamples >= HARD_MAX_CHUNK_SAMPLES) {
                    val splitPoint = minOf(chunkStart + HARD_MAX_CHUNK_SAMPLES, samples.size)
                    segments.add(chunkStart until splitPoint)
                    chunkStart = splitPoint
                    consecutiveSilenceFrames = 0
                } else if (chunkSamples >= MIN_CHUNK_SAMPLES && consecutiveSilenceFrames >= MIN_SILENCE_FRAMES) {
                    val silenceHalfSamples = (consecutiveSilenceFrames * FRAME_SAMPLES) / 2
                    val splitPoint = (frameEnd - silenceHalfSamples)
                        .coerceAtLeast(chunkStart + MIN_CHUNK_SAMPLES)
                        .coerceAtMost(frameEnd)
                    if (splitPoint > chunkStart) {
                        segments.add(chunkStart until splitPoint)
                        chunkStart = splitPoint
                    }
                    consecutiveSilenceFrames = 0
                }

                frameStart = frameEnd
            }

            if (chunkStart < samples.size) {
                segments.add(chunkStart until samples.size)
            }
            return segments
        }

        internal fun formatIndicUtterance(rawText: String, variantCode: String): String {
            val trimmed = rawText.trim()
            if (trimmed.isEmpty()) return ""

            val lastChar = trimmed.last()
            if (lastChar in TERMINAL_PUNCTUATION) {
                return trimmed
            }

            val normalizedCode = variantCode.trim().lowercase()
            val words = trimmed.split(Regex("\\s+"))
                .map { it.trim(',', '।', '॥', '.', '?', '!', '؟', '"', '\'') }
                .filter { it.isNotEmpty() }

            if (normalizedCode in PERSO_ARABIC_VARIANT_CODES) {
                val isQuestion = words.any { it in PERSO_ARABIC_INTERROGATIVE_WORDS }
                return if (isQuestion) "$trimmed؟" else "$trimmed."
            }

            val hasInterrogativeWord = words.any { it in DEVANAGARI_INTERROGATIVE_WORDS }
            val hasTagQuestion = trimmed.endsWith(" है न") ||
                trimmed.endsWith(" है ना") ||
                trimmed.endsWith(" हैं न") ||
                trimmed.endsWith(" हैं ना") ||
                trimmed.endsWith(" ना") ||
                trimmed == "है न" ||
                trimmed == "है ना" ||
                trimmed == "ना"

            return if (hasInterrogativeWord || hasTagQuestion) {
                "$trimmed?"
            } else {
                "$trimmed।"
            }
        }

        internal fun joinUtterances(segments: List<String>, variantCode: String): String {
            return segments
                .map { formatIndicUtterance(it, variantCode) }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        }
    }

    private val modelsRootDir: File
        get() = File(context.filesDir, "models")

    private val modelDir: File
        get() = SttModelSpec.INDIC_CONFORMER.targetDir(modelsRootDir)

    private val mutex = Mutex()
    private val downloadLock = Any()
    private var activeDownloadJob: Job? = null

    @Volatile
    private var activeConnection: HttpURLConnection? = null

    private var cachedRecognizer: OfflineRecognizer? = null
    private var cachedVariantCode: String? = null

    @Volatile
    private var pendingContextRelease = false

    internal var connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }

    private val _selectedModel = MutableStateFlow(SttModelSpec.INDIC_CONFORMER)
    override val selectedModel: StateFlow<SttModelSpec> = _selectedModel.asStateFlow()

    private val _selectedIndicVariant = MutableStateFlow(IndicConformerVariant.HI)
    override val selectedIndicVariant: StateFlow<IndicConformerVariant> = _selectedIndicVariant.asStateFlow()

    private val _downloadedIndicVariants = MutableStateFlow<Set<IndicConformerVariant>>(emptySet())
    override val downloadedIndicVariants: StateFlow<Set<IndicConformerVariant>> = _downloadedIndicVariants.asStateFlow()

    private val _downloadingIndicVariant = MutableStateFlow<IndicConformerVariant?>(null)
    override val downloadingIndicVariant: StateFlow<IndicConformerVariant?> = _downloadingIndicVariant.asStateFlow()

    private val _downloadedModels = MutableStateFlow<Set<SttModelSpec>>(emptySet())
    override val downloadedModels: StateFlow<Set<SttModelSpec>> = _downloadedModels.asStateFlow()

    private val _isModelDownloaded = MutableStateFlow(false)
    override val isModelDownloaded: StateFlow<Boolean> = _isModelDownloaded.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    override val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    private val _downloadingModel = MutableStateFlow<SttModelSpec?>(null)
    override val downloadingModel: StateFlow<SttModelSpec?> = _downloadingModel.asStateFlow()

    init {
        migrateLegacyHindiModelIfNeeded()
        refreshModelStates()
    }

    private fun migrateLegacyHindiModelIfNeeded() {
        val legacyDir = File(modelsRootDir, LEGACY_MODEL_DIR_NAME)
        if (!legacyDir.exists() || !legacyDir.isDirectory) return

        val legacyModelFile = File(legacyDir, LEGACY_HI_MODEL_FILE_NAME)
        val legacyTokensFile = File(legacyDir, IndicConformerVariant.TOKENS_FILE_SPEC.fileName)

        val targetModelFile = IndicConformerVariant.HI.modelFile(modelDir)
        val targetTokensFile = IndicConformerVariant.HI.tokensFile(modelDir)

        try {
            if (legacyModelFile.exists() && !isFileValid(targetModelFile, IndicConformerVariant.HI.modelFileSpec)) {
                targetModelFile.parentFile?.mkdirs()
                if (!legacyModelFile.renameTo(targetModelFile)) {
                    legacyModelFile.copyTo(targetModelFile, overwrite = true)
                    legacyModelFile.delete()
                }
            }
            if (legacyTokensFile.exists() && !isFileValid(targetTokensFile, IndicConformerVariant.TOKENS_FILE_SPEC)) {
                modelDir.mkdirs()
                if (!legacyTokensFile.renameTo(targetTokensFile)) {
                    legacyTokensFile.copyTo(targetTokensFile, overwrite = true)
                    legacyTokensFile.delete()
                }
            }
            if (legacyDir.listFiles()?.isEmpty() == true) {
                legacyDir.delete()
            }
        } catch (e: Exception) {
            logError("Legacy Hindi model migration failed: ${e.message}", e)
        }
    }

    private fun isFileValid(file: File, fileSpec: ModelFileSpec): Boolean {
        if (!file.exists()) return false
        return if (fileSpec.sha256 != null) {
            file.length() == fileSpec.expectedSizeBytes
        } else {
            file.length() > 0L
        }
    }

    private fun isVariantFilesValid(variant: IndicConformerVariant): Boolean {
        val tokensValid = isFileValid(variant.tokensFile(modelDir), IndicConformerVariant.TOKENS_FILE_SPEC)
        val modelValid = isFileValid(variant.modelFile(modelDir), variant.modelFileSpec)
        return tokensValid && modelValid
    }

    private fun refreshModelStates() {
        val downloadedVariants = IndicConformerVariant.entries
            .filter { isVariantFilesValid(it) }
            .toSet()
        _downloadedIndicVariants.value = downloadedVariants
        _downloadedModels.value = if (downloadedVariants.isNotEmpty()) {
            setOf(SttModelSpec.INDIC_CONFORMER)
        } else {
            emptySet()
        }
        _isModelDownloaded.value = _selectedIndicVariant.value in downloadedVariants
    }

    override suspend fun selectModel(spec: SttModelSpec) {
        if (spec == SttModelSpec.INDIC_CONFORMER) {
            _selectedModel.value = spec
        }
    }

    override suspend fun selectIndicVariant(variant: IndicConformerVariant) {
        _selectedIndicVariant.value = variant
        refreshModelStates()
    }

    override fun resolveEffectiveModelForLanguage(languageCode: String?): SttModelSpec =
        SttModelSpec.INDIC_CONFORMER

    override fun isModelDownloadedSync(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.INDIC_CONFORMER
        if (targetSpec != SttModelSpec.INDIC_CONFORMER) return false
        return isIndicVariantDownloadedSync(_selectedIndicVariant.value)
    }

    override fun isIndicVariantDownloadedSync(variant: IndicConformerVariant): Boolean {
        val valid = isVariantFilesValid(variant)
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
        _downloadingIndicVariant.value = null
    }

    override fun deleteModel(spec: SttModelSpec?): Boolean {
        val targetSpec = spec ?: SttModelSpec.INDIC_CONFORMER
        if (targetSpec != SttModelSpec.INDIC_CONFORMER) return false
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

    override fun deleteIndicVariant(variant: IndicConformerVariant): Boolean {
        if (_downloadingIndicVariant.value == variant) {
            cancelDownload()
        }
        if (!mutex.tryLock()) {
            pendingContextRelease = true
            if (!mutex.tryLock()) {
                return false
            }
        }
        return try {
            if (cachedVariantCode == variant.code) {
                releaseContextLocked()
            }
            val modelFile = variant.modelFile(modelDir)
            val deleted = if (modelFile.exists()) {
                modelFile.delete()
            } else {
                true
            }
            val langsDir = File(modelDir, IndicConformerVariant.LANGS_SUBDIR)
            val remainingLangs = langsDir.listFiles { file -> file.extension == "onnx" }.orEmpty()
            if (remainingLangs.isEmpty() && modelDir.exists()) {
                modelDir.deleteRecursively()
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
        val targetSpec = spec ?: SttModelSpec.INDIC_CONFORMER
        if (targetSpec != SttModelSpec.INDIC_CONFORMER) return false
        return ensureIndicVariantDownloaded(_selectedIndicVariant.value)
    }

    override suspend fun ensureIndicVariantDownloaded(variant: IndicConformerVariant): Boolean {
        if (isVariantFilesValid(variant)) {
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
                    if (isVariantFilesValid(variant)) {
                        refreshModelStates()
                        return@withContext true
                    }

                    val langsDir = File(modelDir, IndicConformerVariant.LANGS_SUBDIR)
                    langsDir.mkdirs()

                    _downloadingModel.value = SttModelSpec.INDIC_CONFORMER
                    _downloadingIndicVariant.value = variant
                    _downloadProgress.value = 0f

                    val fileTargets = listOf(
                        variant.modelFileSpec to variant.modelFile(modelDir),
                        IndicConformerVariant.TOKENS_FILE_SPEC to variant.tokensFile(modelDir)
                    )
                    val totalExpectedBytes = variant.totalSizeBytes.coerceAtLeast(1L)
                    var completedBytes = 0L

                    for ((fileSpec, targetFile) in fileTargets) {
                        ensureActive()
                        if (isFileValid(targetFile, fileSpec)) {
                            completedBytes += fileSpec.expectedSizeBytes
                            _downloadProgress.value =
                                (completedBytes.toFloat() / totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
                            continue
                        }

                        val tempDir = targetFile.parentFile ?: modelDir
                        val tempFile = File(tempDir, "${fileSpec.fileName}.tmp")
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
                    isVariantFilesValid(variant)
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
                _downloadingIndicVariant.value = null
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

    private fun getOrInitRecognizer(variant: IndicConformerVariant): OfflineRecognizer {
        val current = cachedRecognizer
        if (current != null && cachedVariantCode == variant.code) {
            return current
        }

        releaseContextLocked()

        val modelFile = variant.modelFile(modelDir)
        val tokensFile = variant.tokensFile(modelDir)
        val numThreads = SttThreadConfig.calculateNumThreads()

        val startLoad = System.currentTimeMillis()
        val recognizerConfig = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                nemo = OfflineNemoEncDecCtcModelConfig(model = modelFile.absolutePath),
                tokens = tokensFile.absolutePath,
                numThreads = numThreads,
                provider = "cpu"
            ),
            decodingMethod = "greedy_search"
        )

        val recognizer = OfflineRecognizer(assetManager = null, config = recognizerConfig)
        val loadDuration = System.currentTimeMillis() - startLoad
        logPerf("[Pipeline Profiler] IndicConformer (${variant.code}) Model Loading: ${loadDuration}ms ($numThreads threads)")
        cachedRecognizer = recognizer
        cachedVariantCode = variant.code
        return recognizer
    }

    private fun releaseContextLocked() {
        pendingContextRelease = false
        cachedRecognizer?.let { recognizer ->
            logDebug("Releasing cached IndicConformer OfflineRecognizer ($cachedVariantCode)")
            try {
                recognizer.release()
            } catch (_: Throwable) {}
            cachedRecognizer = null
        }
        cachedVariantCode = null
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
            val variant = IndicConformerVariant.findByCode(language) ?: _selectedIndicVariant.value
            try {
                val spec = SttModelSpec.INDIC_CONFORMER

                if (!isVariantFilesValid(variant)) {
                    logDebug("IndicConformer (${variant.code}) model missing/incomplete, downloading...")
                    val downloaded = ensureIndicVariantDownloaded(variant)
                    if (!downloaded) {
                        return@withContext Result.failure(
                            Exception("${spec.displayName} (${variant.displayName}) model download failed. Please check network connection.")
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

                val recognizer = getOrInitRecognizer(variant)
                val inferStart = System.currentTimeMillis()

                val segments = segmentAudioByPauses(floatArray)
                val formattedSegments = mutableListOf<String>()

                for (range in segments) {
                    coroutineContext.ensureActive()
                    val chunk = if (range.first == 0 && range.last + 1 == floatArray.size) {
                        floatArray
                    } else {
                        floatArray.copyOfRange(range.first, range.last + 1)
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
                        formattedSegments.add(chunkText)
                        val partial = joinUtterances(formattedSegments, variant.code)
                        if (partial.isNotEmpty()) {
                            onPartialResult?.invoke(partial)
                        }
                    }
                }

                val inferDuration = System.currentTimeMillis() - inferStart
                logPerf("[Pipeline Profiler] IndicConformer (${variant.code}) Inference Time: ${inferDuration}ms")

                val totalDuration = System.currentTimeMillis() - totalStart
                logPerf("[Pipeline Profiler] === TOTAL INDICCONFORMER TRANSCRIPTION TIME: ${totalDuration}ms ===")

                val cleanText = SttFailureGuidance.sanitizeRecognizedText(
                    joinUtterances(formattedSegments, variant.code)
                )
                if (!SttFailureGuidance.isMeaningfulSpeechOutput(cleanText)) {
                    return@withContext Result.failure(
                        SttFailureGuidance.TranscriptionModelException(
                            SttFailureGuidance.buildFailureMessage(spec, variant)
                        )
                    )
                }

                Result.success(
                    TranscriptResult(
                        text = cleanText,
                        createdAt = System.currentTimeMillis(),
                        model = "${spec.displayName} (${variant.displayName})",
                        language = variant.code,
                        version = spec.version
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                logError("${t.javaClass.simpleName} during IndicConformer transcription", t)
                SttFailureGuidance.handleTranscribeThrowable(
                    spec = SttModelSpec.INDIC_CONFORMER,
                    throwable = t,
                    indicVariant = variant
                ) {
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
