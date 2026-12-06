package dev.voicejournal.transcription.model

data class TranscriptResult(
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val model: String = WhisperModelSpec.SMALL_Q5_1.displayName,
    val language: String = "auto",
    val version: String = "1.0"
)
