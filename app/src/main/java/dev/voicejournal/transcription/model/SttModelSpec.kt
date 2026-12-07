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
 * - [INDIC_CONFORMER_HI]: Fast Devanagari Hindi & Hinglish via AI4Bharat IndicConformer (sherpa-onnx NeMo CTC).
 * - [WHISPER_SMALL]: 99 global languages via accelerated whisper.cpp + Silero VAD.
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
    INDIC_CONFORMER_HI(
        id = "indicconformer-hi-int8",
        displayName = "IndicConformer Hindi (AI4Bharat)",
        subtitle = "Fast Devanagari Hindi & Hinglish (~13% WER, offline)",
        sizeBytes = 197_745_441L,
        version = "1.0-indicconformer-hi-int8",
        relativeDir = "indicconformer-hi-int8",
        files = listOf(
            ModelFileSpec(
                fileName = "model.int8-matmul.onnx",
                expectedSizeBytes = 197_677_836L,
                sha256 = "0782be8f731c97cb212d5416390e5c8129afec56ae0b2a785cb641cb13d12575",
                downloadUrl = "https://huggingface.co/ngiftsun/indicconformer-hi-int8-sherpa/resolve/main/model.int8-matmul.onnx"
            ),
            ModelFileSpec(
                fileName = "tokens.txt",
                expectedSizeBytes = 67_605L,
                sha256 = "ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2",
                downloadUrl = "https://huggingface.co/ngiftsun/indicconformer-hi-int8-sherpa/resolve/main/tokens.txt"
            )
        )
    ),
    WHISPER_SMALL(
        id = "whisper-small-q8_0",
        displayName = "Whisper Small (Hindi & Global)",
        subtitle = "99 global languages (optional fallback, slower)",
        sizeBytes = 264_464_607L,
        version = "1.0-small-q8_0",
        relativeDir = null,
        files = listOf(
            ModelFileSpec(
                fileName = "ggml-small-q8_0.bin",
                expectedSizeBytes = 264_464_607L,
                sha256 = "49c8fb02b65e6049d5fa6c04f81f53b867b5ec9540406812c643f177317f779f",
                downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q8_0.bin"
            )
        )
    );

    val expectedSizeBytes: Long
        get() = sizeBytes

    val minValidSizeBytes: Long
        get() = MIN_VALID_MODEL_BYTES

    val fileName: String
        get() = files.first().fileName

    val sha256: String
        get() = files.first().sha256.orEmpty()

    val downloadUrls: List<String>
        get() = files.map { it.downloadUrl }

    fun targetDir(modelsRootDir: File): File =
        if (relativeDir != null) File(modelsRootDir, relativeDir) else modelsRootDir

    fun fileFor(modelsRootDir: File, fileSpec: ModelFileSpec = files.first()): File =
        File(targetDir(modelsRootDir), fileSpec.fileName)

    companion object {
        const val MIN_VALID_MODEL_BYTES = 100_000_000L

        val LEGACY_MODEL_FILES = listOf(
            "ggml-base-q5_1.bin",
            "ggml-base-q5_1.bin.tmp",
            "ggml-small-q5_1.bin",
            "ggml-small-q5_1.bin.tmp",
            "ggml-large-v3-turbo-q5_0.bin",
            "ggml-large-v3-turbo-q5_0.bin.tmp"
        )

        fun fromId(id: String?): SttModelSpec? {
            if (id.isNullOrBlank()) return null
            val normalized = id.trim()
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
