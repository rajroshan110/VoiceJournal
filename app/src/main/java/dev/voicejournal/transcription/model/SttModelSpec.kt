package dev.voicejournal.transcription.model

import java.io.File

data class ModelFileSpec(
    val fileName: String,
    val expectedSizeBytes: Long,
    val sha256: String?,
    val downloadUrl: String
)

/**
 * On-device Speech-to-Text model catalog:
 * - [PARAKEET_ULTRA]: Ultra-fast English & 24 European languages via sherpa-onnx TDT v3.
 * - [INDIC_CONFORMER]: Fast AI4Bharat Conformer across 22 Indian languages (variant files live in [IndicConformerVariant]).
 * - [HINGLISH_SWIFT]: Fast Romanized Hindi-English code-switched dictation + punctuation via sherpa-onnx Whisper.
 * - [SENSE_VOICE]: Ultra-fast zh, en, ja, ko & yue with native punctuation & ITN via sherpa-onnx SenseVoice.
 * - [OMNILINGUAL_ASR]: Meta Omnilingual ASR (300M CTC INT8) across 1,600+ languages via sherpa-onnx.
 */
enum class SttModelSpec(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val sizeBytes: Long,
    val version: String,
    val relativeDir: String?,
    val files: List<ModelFileSpec>
) {
    PARAKEET_ULTRA(
        id = "parakeet-ultra-v3",
        displayName = "Parakeet Ultra (Fast English & EU)",
        subtitle = "Ultra-fast English & 24 European languages with native punctuation",
        sizeBytes = 684_624_010L,
        version = "1.0-parakeet-ultra-v3",
        relativeDir = "parakeet-ultra-v3",
        files = listOf(
            ModelFileSpec(
                fileName = "encoder.int8.onnx",
                expectedSizeBytes = 630_748_061L,
                sha256 = "677ec8e965d3319f7094548231a56efe4c08b16f90fddd064db2de277dcb6325",
                downloadUrl = "https://huggingface.co/erponce/sherpa-onnx-parakeet-ultra-tdt-0.6b-v3-int8/resolve/main/encoder.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "decoder.int8.onnx",
                expectedSizeBytes = 47_658_545L,
                sha256 = "bd806df64c71fce9269769d825da80542c2761b946be4fafa30e0dabdb85025a",
                downloadUrl = "https://huggingface.co/erponce/sherpa-onnx-parakeet-ultra-tdt-0.6b-v3-int8/resolve/main/decoder.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "joiner.int8.onnx",
                expectedSizeBytes = 6_123_465L,
                sha256 = "d90a4d2a41a081c6255b19a5b102fd7289feb648374a1e745392380781e1578f",
                downloadUrl = "https://huggingface.co/erponce/sherpa-onnx-parakeet-ultra-tdt-0.6b-v3-int8/resolve/main/joiner.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "tokens.txt",
                expectedSizeBytes = 93_939L,
                sha256 = "d58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d",
                downloadUrl = "https://huggingface.co/erponce/sherpa-onnx-parakeet-ultra-tdt-0.6b-v3-int8/resolve/main/tokens.txt"
            )
        )
    ),
    INDIC_CONFORMER(
        id = "indicconformer",
        displayName = "IndicConformer (22 Indian Langs)",
        subtitle = "Fast AI4Bharat Conformer across 22 Indian languages (~198 MB each)",
        sizeBytes = 197_745_441L,
        version = "1.0-indicconformer-int8",
        relativeDir = "indicconformer",
        files = emptyList()
    ),
    HINGLISH_SWIFT(
        id = "hinglish-swift",
        displayName = "Oriserve Hinglish (Swift)",
        subtitle = "Fast Romanized Hindi-English code-switched dictation + punctuation",
        sizeBytes = 160_719_803L,
        version = "1.0-hinglish-swift",
        relativeDir = "hinglish-swift",
        files = listOf(
            ModelFileSpec(
                fileName = "encoder.int8.onnx",
                expectedSizeBytes = 29_122_029L,
                sha256 = "817f10919051ba8c784935a54da22683fceefd45a8c3547e68369204fc36c5ff",
                downloadUrl = "https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx/resolve/main/hi-hinglish-swift/encoder.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "decoder.int8.onnx",
                expectedSizeBytes = 130_781_044L,
                sha256 = "19e88530a38a00af1744bc2c9340e72d4687f017e19b37b1b6c69c2b5128fc12",
                downloadUrl = "https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx/resolve/main/hi-hinglish-swift/decoder.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "tokens.txt",
                expectedSizeBytes = 816_730L,
                sha256 = "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126",
                downloadUrl = "https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx/resolve/main/hi-hinglish-swift/tokens.txt"
            )
        )
    ),
    SENSE_VOICE(
        id = "sensevoice-small-int8",
        displayName = "SenseVoiceSmall (INT8)",
        subtitle = "Ultra-fast zh, en, ja, ko & yue with native punctuation & ITN",
        sizeBytes = 239_549_735L,
        version = "1.0-sensevoice-int8",
        relativeDir = "sensevoice-small-int8",
        files = listOf(
            ModelFileSpec(
                fileName = "model.int8.onnx",
                expectedSizeBytes = 239_233_841L,
                sha256 = "c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51",
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/main/model.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "tokens.txt",
                expectedSizeBytes = 315_894L,
                sha256 = "f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc",
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/main/tokens.txt"
            )
        )
    ),
    OMNILINGUAL_ASR(
        id = "omnilingual-asr-300m-ctc",
        displayName = "Meta Omnilingual ASR (1,600+ Langs)",
        subtitle = "Fast global speech recognition across 1,600+ languages",
        sizeBytes = 365_438_543L,
        version = "1.0-omnilingual-300m-ctc-int8",
        relativeDir = "omnilingual-asr-300m-ctc",
        files = listOf(
            ModelFileSpec(
                fileName = "model.int8.onnx",
                expectedSizeBytes = 365_352_120L,
                sha256 = "e7c4e54ee4c4c47829cc6667d5d00ed8ea7bef1dcfeef0fce766f77752a2726c",
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-omnilingual-asr-1600-languages-300M-ctc-int8-2025-11-12/resolve/main/model.int8.onnx"
            ),
            ModelFileSpec(
                fileName = "tokens.txt",
                expectedSizeBytes = 86_423L,
                sha256 = "a7a044c52cb29cbe8b0dc1953e92cefd4ca16b0ed968177b6beab21f9a7d0b31",
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-omnilingual-asr-1600-languages-300M-ctc-int8-2025-11-12/resolve/main/tokens.txt"
            )
        )
    );

    val expectedSizeBytes: Long
        get() = sizeBytes

    val minValidSizeBytes: Long
        get() = MIN_VALID_MODEL_BYTES

    val fileName: String
        get() = files.firstOrNull()?.fileName.orEmpty()

    val sha256: String
        get() = files.firstOrNull()?.sha256.orEmpty()

    val downloadUrls: List<String>
        get() = files.map { it.downloadUrl }

    fun targetDir(modelsRootDir: File): File =
        if (relativeDir != null) File(modelsRootDir, relativeDir) else modelsRootDir

    fun fileFor(modelsRootDir: File, fileSpec: ModelFileSpec = files.first()): File =
        File(targetDir(modelsRootDir), fileSpec.fileName)

    companion object {
        const val MIN_VALID_MODEL_BYTES = 100_000_000L
        private const val LEGACY_INDIC_CONFORMER_ID = "indicconformer-hi-int8"

        private val LEGACY_OMNILINGUAL_IDS = setOf(
            "whisper-small-q8_0",
            "small",
            "whisper-small-q5_1",
            "whisper-base-q5_1",
            "whisper-large-v3-turbo-q5_0"
        )

        val LEGACY_MODEL_FILES = listOf(
            "ggml-base-q5_1.bin",
            "ggml-base-q5_1.bin.tmp",
            "ggml-small-q5_1.bin",
            "ggml-small-q5_1.bin.tmp",
            "ggml-small-q8_0.bin",
            "ggml-small-q8_0.bin.tmp",
            "ggml-large-v3-turbo-q5_0.bin",
            "ggml-large-v3-turbo-q5_0.bin.tmp"
        )

        fun fromId(id: String?): SttModelSpec? {
            if (id.isNullOrBlank()) return null
            val normalized = id.trim()
            if (normalized.equals(LEGACY_INDIC_CONFORMER_ID, ignoreCase = true)) {
                return INDIC_CONFORMER
            }
            if (LEGACY_OMNILINGUAL_IDS.any { it.equals(normalized, ignoreCase = true) }) {
                return OMNILINGUAL_ASR
            }
            return entries.firstOrNull { it.id.equals(normalized, ignoreCase = true) }
        }

        fun cleanupLegacyModels(modelsRootDir: File) {
            if (!modelsRootDir.exists()) return
            for (legacyName in LEGACY_MODEL_FILES) {
                val legacyFile = File(modelsRootDir, legacyName)
                if (legacyFile.exists()) {
                    legacyFile.delete()
                }
            }
        }
    }
}
