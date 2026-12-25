package dev.voicejournal.audio

import android.content.Context
import android.media.AudioFormat as AndroidAudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import dev.voicejournal.data.storage.MediaStorageManager
import dev.voicejournal.domain.model.AudioFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

sealed class RecordingState {
    object Idle : RecordingState()
    data class Recording(
        val durationMs: Long,
        val amplitude: Float,
        val isPaused: Boolean = false
    ) : RecordingState()
    data class Stopped(val file: File, val durationMs: Long, val format: AudioFormat) : RecordingState()
    data class Error(val msg: String) : RecordingState()
}

class AudioRecorderManager(private val context: Context) {
    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state

    private val _externalStopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val externalStopRequests: SharedFlow<Unit> = _externalStopRequests.asSharedFlow()
    val hasExternalStopListener: Boolean
        get() = _externalStopRequests.subscriptionCount.value > 0

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var outputFile: File? = null
    private var activeFormat: AudioFormat = AudioFormat.M4A_AAC_128KBPS

    val currentOutputFile: File? get() = outputFile
    val currentFormat: AudioFormat get() = activeFormat

    private var totalActiveDurationMs: Long = 0L
    private var segmentStartTimeMs: Long = 0L
    private val isStopRequested = AtomicBoolean(false)
    @Volatile var isPaused: Boolean = false
        private set

    private val recordedAmplitudeLock = Any()
    private val recordedAmplitudes = ArrayList<Float>(256)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun requestExternalStop() {
        _externalStopRequests.tryEmit(Unit)
    }

    fun startRecording(format: AudioFormat, entryId: Long = -1L): File {
        synchronized(recordedAmplitudeLock) {
            recordedAmplitudes.clear()
        }
        activeFormat = format
        totalActiveDurationMs = 0L
        isPaused = false
        isStopRequested.set(false)
        // Always capture raw PCM WAV while active so a crash, RAM kill, or power-off
        // leaves a repairable file on disk (converted atomically to M4A on stop if selected).
        val wavFile = MediaStorageManager.generateRecordingFile(context, ".wav")
        outputFile = wavFile
        ActiveRecordingTracker.markActiveInProcess(wavFile.absolutePath)

        val minBufferSize = AudioRecord.getMinBufferSize(
            16000,
            AndroidAudioFormat.CHANNEL_IN_MONO,
            AndroidAudioFormat.ENCODING_PCM_16BIT
        )

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                16000,
                AndroidAudioFormat.CHANNEL_IN_MONO,
                AndroidAudioFormat.ENCODING_PCM_16BIT,
                minBufferSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                releaseAudioRecordSafely()
                ActiveRecordingTracker.markActiveInProcess(null)
                _state.value = RecordingState.Error("Failed to initialize AudioRecord")
                return wavFile
            }

            audioRecord?.startRecording()
            segmentStartTimeMs = System.currentTimeMillis()
            AudioRecordingService.start(context, entryId)

            recordingJob = scope.launch {
                val buffer = ByteArray(minBufferSize)
                var wavWriter: WavFileWriter? = null

                try {
                    wavWriter = WavFileWriter().apply { start(wavFile) }

                    while (!isStopRequested.get()) {
                        val read = audioRecord?.read(buffer, 0, minBufferSize) ?: 0
                        if (read > 0) {
                            if (!isPaused) {
                                wavWriter.writePcmChunk(buffer, read)

                                val activeSegment = if (segmentStartTimeMs > 0L) {
                                    (System.currentTimeMillis() - segmentStartTimeMs).coerceAtLeast(0L)
                                } else 0L
                                val liveDur = totalActiveDurationMs + activeSegment
                                val amplitude = calculateRms(buffer, read)
                                recordAmplitudeSample(amplitude)
                                _state.value = RecordingState.Recording(liveDur, amplitude, isPaused = false)
                            } else {
                                _state.value = RecordingState.Recording(totalActiveDurationMs, 0f, isPaused = true)
                            }
                        }
                    }
                } catch (e: Exception) {
                    _state.value = RecordingState.Error(e.message ?: "Recording failed")
                    releaseAudioRecordSafely()
                } finally {
                    withContext(NonCancellable) {
                        try { wavWriter?.finish() } catch (_: Exception) {}
                    }
                }
            }
        } catch (e: SecurityException) {
            releaseAudioRecordSafely()
            ActiveRecordingTracker.markActiveInProcess(null)
            AudioRecordingService.stop(context)
            _state.value = RecordingState.Error("Permission denied: ${e.message}")
        } catch (e: Exception) {
            releaseAudioRecordSafely()
            ActiveRecordingTracker.markActiveInProcess(null)
            AudioRecordingService.stop(context)
            _state.value = RecordingState.Error(e.message ?: "Unknown error")
        }

        return wavFile
    }

    private fun releaseAudioRecordSafely() {
        val record = audioRecord
        audioRecord = null
        if (record != null) {
            try {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop()
                }
            } catch (_: Exception) {}
            try {
                record.release()
            } catch (_: Exception) {}
        }
    }

    fun pauseRecording(entryId: Long = -1L) {
        if (!isPaused && segmentStartTimeMs > 0L) {
            totalActiveDurationMs += (System.currentTimeMillis() - segmentStartTimeMs).coerceAtLeast(0L)
            segmentStartTimeMs = 0L
            isPaused = true
            _state.value = RecordingState.Recording(totalActiveDurationMs, 0f, isPaused = true)
            AudioRecordingService.updatePaused(context, isPaused = true, entryId = entryId)
        }
    }

    fun resumeRecording(entryId: Long = -1L) {
        if (isPaused) {
            segmentStartTimeMs = System.currentTimeMillis()
            isPaused = false
            _state.value = RecordingState.Recording(totalActiveDurationMs, 0f, isPaused = false)
            AudioRecordingService.updatePaused(context, isPaused = false, entryId = entryId)
        }
    }

    suspend fun stopRecording(): File? {
        if (!isPaused && segmentStartTimeMs > 0L) {
            totalActiveDurationMs += (System.currentTimeMillis() - segmentStartTimeMs).coerceAtLeast(0L)
            segmentStartTimeMs = 0L
        }
        isPaused = false

        isStopRequested.set(true)
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        recordingJob?.join()
        releaseAudioRecordSafely()
        AudioRecordingService.stop(context)

        val wavFile = outputFile
        outputFile = null
        ActiveRecordingTracker.markActiveInProcess(null)
        val finalFile = if (wavFile != null && wavFile.exists() && wavFile.length() > 44L) {
            if (activeFormat == AudioFormat.M4A_AAC_128KBPS) {
                withContext(Dispatchers.IO) {
                    val m4aFile = File(wavFile.parentFile, "${wavFile.nameWithoutExtension}.m4a")
                    val converted = WavToM4aConverter.convert(wavFile, m4aFile)
                    if (converted) {
                        try { wavFile.delete() } catch (_: Exception) {}
                        m4aFile
                    } else {
                        // Keep intact WAV as crash-safe fallback if M4A encoding fails
                        AudioFileRepair.repairWavFile(wavFile)
                        wavFile
                    }
                }
            } else {
                wavFile
            }
        } else {
            wavFile
        }

        if (finalFile != null) {
            val actualFormat = if (finalFile.extension.equals("m4a", ignoreCase = true)) {
                AudioFormat.M4A_AAC_128KBPS
            } else {
                AudioFormat.WAV_16KHZ
            }
            _state.value = RecordingState.Stopped(finalFile, totalActiveDurationMs, actualFormat)
        } else {
            _state.value = RecordingState.Idle
        }
        return finalFile
    }

    suspend fun cancelRecording() {
        isPaused = false
        isStopRequested.set(true)
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        recordingJob?.join()
        releaseAudioRecordSafely()
        AudioRecordingService.stop(context)
        outputFile?.delete()
        outputFile = null
        ActiveRecordingTracker.markActiveInProcess(null)
        synchronized(recordedAmplitudeLock) {
            recordedAmplitudes.clear()
        }
        _state.value = RecordingState.Idle
    }

    fun consumeRecordedWaveform(targetCount: Int = AudioWaveformExtractor.DEFAULT_BAR_COUNT): List<Byte> {
        val snapshot = synchronized(recordedAmplitudeLock) {
            val copy = recordedAmplitudes.toList()
            recordedAmplitudes.clear()
            copy
        }
        return AudioWaveformExtractor.downsampleLiveSamples(snapshot, targetCount)
    }

    private fun recordAmplitudeSample(amplitude: Float) {
        synchronized(recordedAmplitudeLock) {
            // Bound memory for very long recordings by coalescing adjacent pairs once above 1024 samples
            if (recordedAmplitudes.size >= 1024) {
                val compacted = ArrayList<Float>(512)
                var i = 0
                while (i < recordedAmplitudes.size) {
                    val a = recordedAmplitudes[i]
                    val b = if (i + 1 < recordedAmplitudes.size) recordedAmplitudes[i + 1] else a
                    compacted.add(maxOf(a, b))
                    i += 2
                }
                recordedAmplitudes.clear()
                recordedAmplitudes.addAll(compacted)
            }
            recordedAmplitudes.add(amplitude)
        }
    }

    private fun calculateRms(buffer: ByteArray, read: Int): Float {
        var sum = 0.0
        for (i in 0 until read step 2) {
            val sample = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            val shortSample = sample.toShort()
            sum += shortSample * shortSample
        }
        val rms = sqrt(sum / (read / 2))
        return (rms / Short.MAX_VALUE).toFloat().coerceIn(0f, 1f)
    }
}
