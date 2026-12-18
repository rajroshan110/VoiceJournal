package dev.voicejournal.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Extracts normalized amplitude contours (64 bars, values 10..100) from audio files
 * and downsamples live recording RMS samples. Uses an in-memory LRU cache and
 * deduplicates concurrent extractions per file+timestamp.
 */
object AudioWaveformExtractor {
    const val DEFAULT_BAR_COUNT = 64
    private const val MAX_CACHE_ENTRIES = 256
    private const val MIN_AMPLITUDE = 10
    private const val MAX_AMPLITUDE = 100

    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, List<Byte>>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Byte>>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<List<Byte>>>()

    fun needsDynamicReextract(amplitudes: List<Byte>): Boolean {
        if (amplitudes.isEmpty()) return true
        if (amplitudes.size >= 32) {
            val minAmp = amplitudes.minOrNull()?.toInt() ?: 0
            if (minAmp >= 65) return true
        }
        return false
    }

    fun getCached(path: String): List<Byte>? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val key = cacheKey(file)
        return synchronized(cacheLock) { cache[key] }
    }

    suspend fun extract(path: String, targetCount: Int = DEFAULT_BAR_COUNT): List<Byte> {
        if (path.isBlank() || targetCount <= 0) return emptyList()
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return emptyList()

        val key = "${cacheKey(file)}:$targetCount"
        synchronized(cacheLock) { cache[key] }?.let { return it }

        val existing = inFlight[key]
        if (existing != null) {
            return existing.await()
        }

        val deferred = CompletableDeferred<List<Byte>>()
        val prior = inFlight.putIfAbsent(key, deferred)
        if (prior != null) {
            return prior.await()
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                if (file.extension.equals("wav", ignoreCase = true)) {
                    extractWav(file, targetCount)
                } else {
                    extractWithMediaCodec(file, targetCount)
                }
            }
            if (result.isNotEmpty()) {
                synchronized(cacheLock) { cache[key] = result }
            }
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            deferred.complete(emptyList())
            emptyList()
        } finally {
            inFlight.remove(key, deferred)
        }
    }

    fun downsampleLiveSamples(samples: List<Float>, targetCount: Int = DEFAULT_BAR_COUNT): List<Byte> {
        if (samples.isEmpty() || targetCount <= 0) return emptyList()
        val bucketRms = FloatArray(targetCount)
        val n = samples.size
        for (b in 0 until targetCount) {
            val start = (b * n) / targetCount
            val end = (((b + 1) * n) / targetCount).coerceAtLeast(start + 1).coerceAtMost(n)
            var sumSq = 0.0
            var peak = 0f
            var count = 0
            for (i in start until end) {
                val v = samples[i].coerceIn(0f, 1f)
                sumSq += v * v
                if (v > peak) peak = v
                count++
            }
            val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            bucketRms[b] = (rms * 0.65f + peak * 0.35f)
        }
        return normalizePcmRmsToBytes(bucketRms)
    }

    internal fun extractWav(file: File, targetCount: Int = DEFAULT_BAR_COUNT): List<Byte> {
        if (!file.exists() || file.length() < 44L) return emptyList()
        return RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            if (raf.read(header) < 12) return@use emptyList()
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val wave = String(header, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || wave != "WAVE") return@use emptyList()

            var dataOffset = -1L
            var dataSize = 0L
            val chunkHeader = ByteArray(8)
            var guard = 0
            while (raf.filePointer + 8 <= raf.length() && guard++ < 64) {
                if (raf.read(chunkHeader) < 8) break
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = (chunkHeader[4].toInt() and 0xFF) or
                    ((chunkHeader[5].toInt() and 0xFF) shl 8) or
                    ((chunkHeader[6].toInt() and 0xFF) shl 16) or
                    ((chunkHeader[7].toInt() and 0xFF) shl 24)
                val unsignedSize = size.toLong() and 0xFFFFFFFFL
                if (id == "data") {
                    dataOffset = raf.filePointer
                    dataSize = minOf(unsignedSize, raf.length() - dataOffset)
                    break
                }
                val skip = unsignedSize + (unsignedSize and 1L)
                if (skip <= 0L || raf.filePointer + skip > raf.length()) break
                raf.seek(raf.filePointer + skip)
            }

            if (dataOffset < 0L || dataSize < 2L) return@use emptyList()

            val totalSamples = dataSize / 2L
            if (totalSamples <= 0L) return@use emptyList()

            val bucketRms = FloatArray(targetCount)
            val sampleBuf = ByteArray(2)
            val maxSamplesPerBucket = 96

            for (b in 0 until targetCount) {
                val startSample = (b * totalSamples) / targetCount
                val endSample = max(startSample + 1L, ((b + 1L) * totalSamples) / targetCount)
                val bucketSamples = endSample - startSample
                val step = max(1L, bucketSamples / maxSamplesPerBucket)
                var sumSq = 0.0
                var count = 0
                var s = startSample
                while (s < endSample && count < maxSamplesPerBucket) {
                    val bytePos = dataOffset + s * 2L
                    if (bytePos + 2L > raf.length()) break
                    raf.seek(bytePos)
                    if (raf.read(sampleBuf) < 2) break
                    val sample = ((sampleBuf[0].toInt() and 0xFF) or (sampleBuf[1].toInt() shl 8)).toShort()
                    val norm = sample.toFloat() / Short.MAX_VALUE.toFloat()
                    sumSq += norm * norm
                    count++
                    s += step
                }
                bucketRms[b] = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            }

            normalizePcmRmsToBytes(bucketRms)
        }
    }

    private fun extractWithMediaCodec(file: File, targetCount: Int): List<Byte> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return emptyList()
            extractor.selectTrack(audioTrackIndex)

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                0L
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val sumSqBuckets = DoubleArray(targetCount)
            val countBuckets = LongArray(targetCount)
            val fallbackSamples = if (durationUs <= 0L) ArrayList<Float>(512) else null

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val timeoutUs = 5_000L

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val remaining = shortBuf.remaining()
                        if (remaining > 0) {
                            // Stride every 4th sample for fast decoding without sacrificing envelope accuracy
                            val stride = if (remaining > 256) 4 else 1
                            var chunkSumSq = 0.0
                            var chunkCount = 0
                            var i = 0
                            while (i < remaining) {
                                val s = shortBuf.get(i).toFloat() / Short.MAX_VALUE.toFloat()
                                chunkSumSq += s * s
                                chunkCount++
                                i += stride
                            }
                            if (chunkCount > 0) {
                                if (durationUs > 0L) {
                                    val bucket = ((bufferInfo.presentationTimeUs.coerceAtLeast(0L) * targetCount) / durationUs)
                                        .toInt()
                                        .coerceIn(0, targetCount - 1)
                                    sumSqBuckets[bucket] += chunkSumSq
                                    countBuckets[bucket] += chunkCount.toLong()
                                } else {
                                    fallbackSamples?.add(sqrt(chunkSumSq / chunkCount).toFloat())
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            return if (durationUs > 0L) {
                val rawRms = FloatArray(targetCount) { idx ->
                    val cnt = countBuckets[idx]
                    if (cnt > 0L) sqrt(sumSqBuckets[idx] / cnt).toFloat() else 0f
                }
                val filledRms = fillEmptyBuckets(rawRms, countBuckets)
                normalizePcmRmsToBytes(filledRms)
            } else {
                downsampleLiveSamples(fallbackSamples ?: emptyList(), targetCount)
            }
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    internal fun fillEmptyBuckets(rms: FloatArray, counts: LongArray): FloatArray {
        if (rms.isEmpty() || counts.size != rms.size) return rms
        if (counts.none { it == 0L } || counts.none { it > 0L }) return rms

        val filled = rms.copyOf()
        for (i in filled.indices) {
            if (counts[i] > 0L) continue
            var left = i - 1
            while (left >= 0 && counts[left] == 0L) left--
            var right = i + 1
            while (right < filled.size && counts[right] == 0L) right++

            filled[i] = when {
                left >= 0 && right < filled.size -> {
                    val ratio = (i - left).toFloat() / (right - left).toFloat()
                    rms[left] + (rms[right] - rms[left]) * ratio
                }
                left >= 0 -> rms[left]
                right < filled.size -> rms[right]
                else -> 0f
            }
        }
        return filled
    }

    internal fun normalizePcmRmsToBytes(bucketRms: FloatArray): List<Byte> {
        if (bucketRms.isEmpty()) return emptyList()
        val sorted = bucketRms.sorted()
        val floorIdx = (sorted.size * 0.05).toInt().coerceIn(0, sorted.lastIndex)
        val floor = sorted[floorIdx]
        val peak = sorted.last()
        // Subtract ambient/compression floor while keeping true silence quiet
        val span = maxOf(peak - floor, 0.08f)
        return bucketRms.map { rms ->
            val norm = ((rms - floor) / span).coerceIn(0f, 1f)
            val curved = norm.toDouble().pow(0.85).toFloat()
            val scaled = MIN_AMPLITUDE + (curved * (MAX_AMPLITUDE - MIN_AMPLITUDE))
            scaled.toInt().coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE).toByte()
        }
    }

    private fun cacheKey(file: File): String = "v3:${file.absolutePath}:${file.lastModified()}"
}
