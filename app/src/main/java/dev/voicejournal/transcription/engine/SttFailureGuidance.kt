package dev.voicejournal.transcription.engine

import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.TranscriptResult
import kotlinx.coroutines.CancellationException

/**
 * Shared safety and user-guidance helper for all local Sherpa-ONNX STT engines.
 *
 * Ensures unsupported languages, corrupted/short audio frames, empty/symbol-only
 * decoder outputs, and unexpected native/runtime [Throwable]s fail gracefully
 * with actionable model recommendations instead of crashing the app.
 */
object SttFailureGuidance {

    private const val MIN_RECOGNIZER_SAMPLES = 8000 // 0.5 s at 16 kHz
    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

    class TranscriptionModelException(
        message: String,
        cause: Throwable? = null
    ) : Exception(message, cause)

    /**
     * Ensures audio passed to ONNX recognizers has at least [minSamples] frames
     * (0.5 s at 16 kHz) so temporal subsampling layers never encounter 0-frame inputs.
     */
    fun normalizeChunkForRecognizer(
        chunk: FloatArray,
        minSamples: Int = MIN_RECOGNIZER_SAMPLES
    ): FloatArray {
        if (chunk.size >= minSamples) return chunk
        val padded = FloatArray(minSamples)
        if (chunk.isNotEmpty()) {
            chunk.copyInto(padded, destinationOffset = 0)
        }
        return padded
    }

    /**
     * Strips invalid Unicode replacement characters and non-printable control characters
     * from native decoder output while collapsing excessive whitespace.
     */
    fun sanitizeRecognizedText(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch == '\uFFFD') continue
            if (Character.isISOControl(ch) && ch != '\n' && ch != '\t') continue
            sb.append(ch)
        }
        return sb.toString().replace(MULTI_WHITESPACE_REGEX, " ").trim()
    }

    /**
     * Returns true when [text] contains actual linguistic content rather than
     * whitespace or stray punctuation emitted on unsupported/silent speech.
     */
    fun isMeaningfulSpeechOutput(text: String): Boolean {
        val cleaned = sanitizeRecognizedText(text)
        if (cleaned.isEmpty()) return false
        var letterOrDigitCount = 0
        for (ch in cleaned) {
            if (Character.isLetterOrDigit(ch)) {
                letterOrDigitCount++
            }
        }
        return letterOrDigitCount > 0
    }

    fun buildFailureMessage(
        spec: SttModelSpec,
        indicVariant: IndicConformerVariant? = null,
        cause: Throwable? = null
    ): String {
        if (cause is TranscriptionModelException && !cause.message.isNullOrBlank()) {
            return cause.message!!
        }
        if (cause is OutOfMemoryError) {
            return "Insufficient memory to run ${spec.displayName}. Close other apps or long-press Aa to switch to a lighter downloaded model."
        }
        val rawMsg = cause?.message?.trim().orEmpty()
        if (rawMsg.contains("Audio file", ignoreCase = true) ||
            rawMsg.contains("Unsupported audio format", ignoreCase = true) ||
            rawMsg.contains("download failed", ignoreCase = true) ||
            rawMsg.contains("network", ignoreCase = true) ||
            rawMsg.contains("Insufficient memory", ignoreCase = true)
        ) {
            return rawMsg
        }

        return when (spec) {
            SttModelSpec.PARAKEET_ULTRA ->
                "Parakeet Ultra could not recognize speech in this audio. It only supports English and 24 European languages, so Hindi, Indian, or Asian speech will not work here.\n\n" +
                    "Suggestion: Long-press Aa or open Settings > Voice Transcription Models to switch to IndicConformer (Hindi & 22 Indian languages), Oriserve Hinglish (Hindi-English), or SenseVoiceSmall (Chinese/Japanese/Korean)."

            SttModelSpec.INDIC_CONFORMER -> {
                val langName = indicVariant?.displayName ?: "the selected Indian language"
                "IndicConformer ($langName) could not recognize clear $langName speech in this audio.\n\n" +
                    "Suggestion: Switch language in the IndicConformer picker for another Indian language, or long-press Aa to use Parakeet Ultra (English/EU), Oriserve Hinglish (Hindi-English), or SenseVoiceSmall (ZH/EN/JA/KO/YUE)."
            }

            SttModelSpec.HINGLISH_SWIFT ->
                "Oriserve Hinglish (Swift) could not recognize clear Hindi or English speech in this audio. Other languages are unsupported.\n\n" +
                    "Suggestion: Long-press Aa or open Settings > Voice Transcription Models to switch to IndicConformer (22 Indian languages), Parakeet Ultra (English & 24 EU languages), or SenseVoiceSmall (ZH/EN/JA/KO/YUE)."

            SttModelSpec.SENSE_VOICE ->
                "SenseVoiceSmall could not recognize clear speech in this audio. It supports Chinese (Mandarin/Cantonese), English, Japanese, and Korean only.\n\n" +
                    "Suggestion: Long-press Aa or open Settings > Voice Transcription Models to switch to IndicConformer (22 Indian languages), Parakeet Ultra (English & 24 EU languages), or Oriserve Hinglish (Hindi-English)."
        }
    }

    fun handleTranscribeThrowable(
        spec: SttModelSpec,
        throwable: Throwable,
        indicVariant: IndicConformerVariant? = null,
        releaseContext: () -> Unit
    ): Result<TranscriptResult> {
        if (throwable is CancellationException) throw throwable
        try {
            releaseContext()
        } catch (_: Throwable) {}
        return Result.failure(
            TranscriptionModelException(
                message = buildFailureMessage(spec, indicVariant, throwable),
                cause = throwable
            )
        )
    }
}
