package dev.voicejournal.transcription.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import dev.voicejournal.transcription.model.IndicConformerVariant
import kotlinx.coroutines.CancellationException
import java.io.File
import java.nio.LongBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Restores punctuation on raw ASR transcripts using the INT8 `punct-mmbert-small` ONNX model
 * and its SentencePiece BPE vocabulary.
 */
@Singleton
class NeuralPunctuationRestorer @Inject constructor() {

    private val lock = Any()
    private var cachedDirPath: String? = null
    private var cachedSession: OrtSession? = null
    private var cachedTokenizer: SentencePieceBpeTokenizer? = null

    fun isModelReady(punctDir: File): Boolean {
        if (!punctDir.isDirectory) return false
        return IndicConformerVariant.PUNCT_FILE_SPECS.all { spec ->
            val file = File(punctDir, spec.fileName)
            file.exists() && file.length() == spec.expectedSizeBytes
        }
    }

    fun release() {
        synchronized(lock) {
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        try {
            cachedSession?.close()
        } catch (_: Throwable) {}
        cachedSession = null
        cachedTokenizer = null
        cachedDirPath = null
    }

    fun restorePunctuation(rawText: String, punctDir: File): String {
        val clean = stripMarksForTest(rawText)
        if (clean.isEmpty()) return ""
        if (!isModelReady(punctDir)) return clean

        return try {
            synchronized(lock) {
                val (session, tokenizer) = getOrLoadLocked(punctDir)
                val tokenization = tokenizer.tokenize(clean)
                if (tokenization.ids.isEmpty()) {
                    return clean
                }
                val labels = inferWindowedLabels(
                    session = session,
                    ids = tokenization.ids,
                    bosId = tokenizer.bosId,
                    eosId = tokenizer.eosId
                )
                applyLabelsToText(
                    cleanText = clean,
                    endOffsets = tokenization.endOffsets,
                    labels = labels
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logWarn("Neural punctuation restoration failed, falling back to cleaned text: ${t.message}")
            clean
        }
    }

    private fun getOrLoadLocked(punctDir: File): Pair<OrtSession, SentencePieceBpeTokenizer> {
        val dirPath = punctDir.absolutePath
        val existingSession = cachedSession
        val existingTokenizer = cachedTokenizer
        if (existingSession != null && existingTokenizer != null && cachedDirPath == dirPath) {
            return existingSession to existingTokenizer
        }

        releaseLocked()

        val env = OrtEnvironment.getEnvironment()
        val modelFile = File(punctDir, MODEL_FILE_NAME)
        val spModelFile = File(punctDir, TOKENIZER_FILE_NAME)

        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(SttThreadConfig.calculateNumThreads())
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val session = try {
            env.createSession(modelFile.absolutePath, options)
        } finally {
            try {
                options.close()
            } catch (_: Throwable) {}
        }

        val tokenizer = try {
            SentencePieceBpeTokenizer(spModelFile)
        } catch (t: Throwable) {
            try {
                session.close()
            } catch (_: Throwable) {}
            throw t
        }

        cachedDirPath = dirPath
        cachedSession = session
        cachedTokenizer = tokenizer
        return session to tokenizer
    }

    private fun inferWindowedLabels(
        session: OrtSession,
        ids: IntArray,
        bosId: Int,
        eosId: Int
    ): IntArray {
        val totalTokens = ids.size
        val finalLabels = IntArray(totalTokens)
        if (totalTokens == 0) return finalLabels

        val env = OrtEnvironment.getEnvironment()
        val step = (CHUNK_TOKENS - OVERLAP_TOKENS).coerceAtLeast(1)
        val halfOverlap = OVERLAP_TOKENS / 2

        var start = 0
        var windowIdx = 0
        while (start < totalTokens) {
            val end = minOf(start + CHUNK_TOKENS, totalTokens)
            val windowLen = end - start
            val seqLen = windowLen + 2

            val inputIds = LongArray(seqLen)
            val attentionMask = LongArray(seqLen) { 1L }
            inputIds[0] = bosId.toLong()
            for (i in 0 until windowLen) {
                inputIds[i + 1] = ids[start + i].toLong()
            }
            inputIds[seqLen - 1] = eosId.toLong()

            val shape = longArrayOf(1L, seqLen.toLong())
            val inputTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), shape)
            val maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(attentionMask), shape)

            try {
                val inputs = mapOf(
                    "input_ids" to inputTensor,
                    "attention_mask" to maskTensor
                )
                session.run(inputs).use { results ->
                    val logitsTensor = results[0] as OnnxTensor
                    val logitsShape = logitsTensor.info.shape
                    val numLabels = if (logitsShape.size >= 3) logitsShape[2].toInt() else NUM_LABELS
                    val floatBuffer = logitsTensor.floatBuffer

                    val copyStart = if (windowIdx == 0) 0 else halfOverlap.coerceAtMost(windowLen)
                    for (i in copyStart until windowLen) {
                        val baseOffset = (i + 1) * numLabels
                        var bestLabel = LABEL_NONE
                        var bestScore = Float.NEGATIVE_INFINITY
                        val checkCount = minOf(numLabels, NUM_LABELS)
                        for (c in 0 until checkCount) {
                            val score = floatBuffer.get(baseOffset + c)
                            if (score > bestScore) {
                                bestScore = score
                                bestLabel = c
                            }
                        }
                        finalLabels[start + i] = bestLabel
                    }
                }
            } finally {
                try {
                    inputTensor.close()
                } catch (_: Throwable) {}
                try {
                    maskTensor.close()
                } catch (_: Throwable) {}
            }

            if (end >= totalTokens) break
            start += step
            windowIdx++
        }

        return finalLabels
    }

    internal fun stripMarksForTest(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length)
        for (i in text.indices) {
            val ch = text[i]
            if (ch in STRIPPABLE_PUNCTUATION) {
                val prevDigit = i > 0 && text[i - 1].isDigit()
                val nextDigit = i + 1 < text.length && text[i + 1].isDigit()
                if (ch in NUMERIC_PRESERVED_MARKS && prevDigit && nextDigit) {
                    sb.append(ch)
                } else {
                    sb.append(' ')
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    internal fun scriptAwareMarkForTest(label: Int, prevChar: Char): String {
        return when (label) {
            LABEL_PERIOD -> when {
                isDevanagariOrBengali(prevChar) -> "।"
                isCjk(prevChar) -> "。"
                else -> "."
            }
            LABEL_COMMA -> when {
                isArabicScript(prevChar) -> "،"
                isCjk(prevChar) -> "，"
                else -> ","
            }
            LABEL_QUESTION -> when {
                isArabicScript(prevChar) -> "؟"
                isCjk(prevChar) -> "？"
                else -> "?"
            }
            LABEL_HYPHEN -> " -"
            LABEL_COLON -> if (isCjk(prevChar)) "：" else ":"
            else -> ""
        }
    }

    internal fun applyLabelsToText(
        cleanText: String,
        endOffsets: IntArray,
        labels: IntArray
    ): String {
        if (cleanText.isEmpty() || endOffsets.isEmpty() || labels.isEmpty()) {
            return cleanText
        }

        val count = minOf(endOffsets.size, labels.size)
        val marksByEndOffset = HashMap<Int, String>()
        for (i in 0 until count) {
            val label = labels[i]
            if (label !in 1 until NUM_LABELS) continue
            val endOffset = endOffsets[i]
            if (endOffset <= 0 || endOffset > cleanText.length) continue
            val isWordBoundary = endOffset == cleanText.length || cleanText[endOffset] == ' '
            if (!isWordBoundary) continue

            val prevChar = cleanText[endOffset - 1]
            val mark = scriptAwareMarkForTest(label, prevChar)
            if (mark.isNotEmpty()) {
                marksByEndOffset[endOffset] = mark
            }
        }

        if (marksByEndOffset.isEmpty()) return cleanText

        val out = StringBuilder(cleanText.length + marksByEndOffset.size * 2)
        for (i in cleanText.indices) {
            out.append(cleanText[i])
            val mark = marksByEndOffset[i + 1]
            if (mark != null) {
                out.append(mark)
            }
        }
        return out.toString()
    }

    private fun isDevanagariOrBengali(ch: Char): Boolean = ch in '\u0900'..'\u09FF'

    private fun isArabicScript(ch: Char): Boolean =
        ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F'

    private fun isCjk(ch: Char): Boolean =
        ch in '\u4E00'..'\u9FFF' ||
            ch in '\u3400'..'\u4DBF' ||
            ch in '\u3040'..'\u309F' ||
            ch in '\u30A0'..'\u30FF'

    private fun logWarn(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: Throwable) {}
    }

    companion object {
        private const val TAG = "NeuralPunctuationRestorer"
        private const val MODEL_FILE_NAME = "punct-mmbert-small.onnx"
        private const val TOKENIZER_FILE_NAME = "punct-mmbert-small.model"

        private const val CHUNK_TOKENS = 400
        private const val OVERLAP_TOKENS = 50

        private const val LABEL_NONE = 0
        private const val LABEL_PERIOD = 1
        private const val LABEL_COMMA = 2
        private const val LABEL_QUESTION = 3
        private const val LABEL_HYPHEN = 4
        private const val LABEL_COLON = 5
        private const val NUM_LABELS = 6

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val NUMERIC_PRESERVED_MARKS = setOf('.', ':', ',')
        private val STRIPPABLE_PUNCTUATION = setOf(
            '.', ',', '?', '!', '-', ':', ';',
            '–', '—',
            '।', '॥', '،', '؟',
            '。', '，', '？', '！', '：', '；'
        )
    }
}
