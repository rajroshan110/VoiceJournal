package dev.voicejournal.transcription.model

data class TranscriptResult(
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val model: String = SttModelSpec.PARAKEET_ULTRA.displayName,
    val language: String = "auto",
    val version: String = "1.0"
)
