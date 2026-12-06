package dev.voicejournal.transcription

import android.util.Log

object WhisperLib {
    private const val TAG = "WhisperLib"

    init {
        try {
            System.loadLibrary("ggml-base")
            System.loadLibrary("ggml")
            System.loadLibrary("whisper_jni")
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to load whisper_jni native library: ${e.javaClass.simpleName}")
        }
    }

    fun interface SegmentCallback {
        fun onNewSegment(segmentText: String)
    }

    external fun initContext(modelPath: String, nativeLibDir: String = ""): Long
    external fun fullTranscribe(
        contextPtr: Long,
        audioSamples: FloatArray,
        numThreads: Int,
        language: String = "auto",
        initialPrompt: String? = null,
        vadModelPath: String? = null,
        callback: SegmentCallback? = null
    ): String
    external fun getLastDetectedLanguage(contextPtr: Long): String
    external fun freeContext(contextPtr: Long)
}
