package dev.voicejournal.transcription.model

import java.io.File

private const val INDIC_CONFORMER_BASE_URL =
    "https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx/resolve/main"

private fun standardIndicModelSpec(
    code: String,
    expectedSizeBytes: Long,
    sha256: String
): ModelFileSpec = ModelFileSpec(
    fileName = "$code.onnx",
    expectedSizeBytes = expectedSizeBytes,
    sha256 = sha256,
    downloadUrl = "$INDIC_CONFORMER_BASE_URL/$code/model.int8.onnx"
)

/**
 * 22 official Indian languages supported by AI4Bharat IndicConformer (INT8 ONNX).
 * All variants share [TOKENS_FILE_SPEC] and download their language-specific ONNX weights on demand.
 */
enum class IndicConformerVariant(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val modelFileSpec: ModelFileSpec
) {
    HI(
        code = "hi",
        displayName = "Hindi",
        nativeName = "हिन्दी",
        modelFileSpec = ModelFileSpec(
            fileName = "hi.onnx",
            expectedSizeBytes = 197_677_836L,
            sha256 = "0782be8f731c97cb212d5416390e5c8129afec56ae0b2a785cb641cb13d12575",
            downloadUrl = "https://huggingface.co/ngiftsun/indicconformer-hi-int8-sherpa/resolve/main/model.int8-matmul.onnx"
        )
    ),
    AS(
        code = "as",
        displayName = "Assamese",
        nativeName = "অসমীয়া",
        modelFileSpec = standardIndicModelSpec(
            code = "as",
            expectedSizeBytes = 197_595_509L,
            sha256 = "b8c027e8ab6c9f64417a879b85c61254aefc3557b1875bf793fb5a33abb20426"
        )
    ),
    BN(
        code = "bn",
        displayName = "Bengali",
        nativeName = "বাংলা",
        modelFileSpec = standardIndicModelSpec(
            code = "bn",
            expectedSizeBytes = 197_595_578L,
            sha256 = "e9120a534f69df065314be468bf15579f1b92a4cd8c07ad119b80b69244718a8"
        )
    ),
    BRX(
        code = "brx",
        displayName = "Bodo",
        nativeName = "बर'",
        modelFileSpec = standardIndicModelSpec(
            code = "brx",
            expectedSizeBytes = 197_584_960L,
            sha256 = "05e4681819eccb06a39d0481828d52b90619171313ef6d7677db6842d205b177"
        )
    ),
    DOI(
        code = "doi",
        displayName = "Dogri",
        nativeName = "डोगरी",
        modelFileSpec = standardIndicModelSpec(
            code = "doi",
            expectedSizeBytes = 197_584_880L,
            sha256 = "cf2031118dcdd3eacb0738e7dd45a749770d276a6217f4e6f56e7175a44f2bbd"
        )
    ),
    GU(
        code = "gu",
        displayName = "Gujarati",
        nativeName = "ગુજરાતી",
        modelFileSpec = standardIndicModelSpec(
            code = "gu",
            expectedSizeBytes = 197_595_461L,
            sha256 = "822ed7f0b809bbd479275bf91c913d05564b88c0d082bbcba2f37999b88cb598"
        )
    ),
    KN(
        code = "kn",
        displayName = "Kannada",
        nativeName = "ಕನ್ನಡ",
        modelFileSpec = standardIndicModelSpec(
            code = "kn",
            expectedSizeBytes = 197_595_728L,
            sha256 = "b226ce7e4ea35b0dd66991964bd00e011b6b14b0fcdf4f7d1cccd777781c94dc"
        )
    ),
    KS(
        code = "ks",
        displayName = "Kashmiri",
        nativeName = "كٲشُر",
        modelFileSpec = standardIndicModelSpec(
            code = "ks",
            expectedSizeBytes = 197_584_968L,
            sha256 = "d800d7bc4fd4adda9e1ec5ba3fcceb0539347cbe1b6fdf91deda90cc0bae2a6b"
        )
    ),
    KOK(
        code = "kok",
        displayName = "Konkani",
        nativeName = "कोंकणी",
        modelFileSpec = standardIndicModelSpec(
            code = "kok",
            expectedSizeBytes = 197_585_030L,
            sha256 = "34c952a5817bef09bc118999598fa035b96c5c1900881a2bc438026bf480db07"
        )
    ),
    MAI(
        code = "mai",
        displayName = "Maithili",
        nativeName = "मैथिली",
        modelFileSpec = standardIndicModelSpec(
            code = "mai",
            expectedSizeBytes = 197_585_045L,
            sha256 = "27a6cee11bf20679821aa079e49694c5989ae16c9b7a58ea6f2052f80acff2bd"
        )
    ),
    ML(
        code = "ml",
        displayName = "Malayalam",
        nativeName = "മലയാളം",
        modelFileSpec = standardIndicModelSpec(
            code = "ml",
            expectedSizeBytes = 197_595_555L,
            sha256 = "dcbdfa9f773db910508b40b703cb76c5974e8d4c6f123ea81265b40853c3f0c2"
        )
    ),
    MNI(
        code = "mni",
        displayName = "Manipuri",
        nativeName = "ꯃꯩꯇꯩꯂꯣꯟ",
        modelFileSpec = standardIndicModelSpec(
            code = "mni",
            expectedSizeBytes = 197_585_042L,
            sha256 = "885adb2d6d48ce413e54e37fa88b41bd5eb86c78020f898fd55a554fc04df7ec"
        )
    ),
    MR(
        code = "mr",
        displayName = "Marathi",
        nativeName = "मराठी",
        modelFileSpec = standardIndicModelSpec(
            code = "mr",
            expectedSizeBytes = 197_595_593L,
            sha256 = "1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2"
        )
    ),
    NE(
        code = "ne",
        displayName = "Nepali",
        nativeName = "नेपाली",
        modelFileSpec = standardIndicModelSpec(
            code = "ne",
            expectedSizeBytes = 197_585_135L,
            sha256 = "fbbc564e369046fd788d4150192a7e47c4e675346ec3f1b78002937fb3ccfb56"
        )
    ),
    OR(
        code = "or",
        displayName = "Odia",
        nativeName = "ଓଡ଼ିଆ",
        modelFileSpec = standardIndicModelSpec(
            code = "or",
            expectedSizeBytes = 197_584_928L,
            sha256 = "31730e06bd186bca5c3214003c2a0b5eeb3234d079b5b81aa72547adbe1c9be7"
        )
    ),
    PA(
        code = "pa",
        displayName = "Punjabi",
        nativeName = "ਪੰਜਾਬੀ",
        modelFileSpec = standardIndicModelSpec(
            code = "pa",
            expectedSizeBytes = 197_595_548L,
            sha256 = "ccd02e5ae7e71b6719de517c2819ce570247c1d9e79b3348e76cfd5eb3e5dbbc"
        )
    ),
    SA(
        code = "sa",
        displayName = "Sanskrit",
        nativeName = "संस्कृतम्",
        modelFileSpec = standardIndicModelSpec(
            code = "sa",
            expectedSizeBytes = 197_585_030L,
            sha256 = "08a878cdc31ef93c2a05545dbd0c44c5a95b3884d0754104beed984262a5b981"
        )
    ),
    SAT(
        code = "sat",
        displayName = "Santali",
        nativeName = "ᱥᱟᱱᱛᱟᱲᱤ",
        modelFileSpec = standardIndicModelSpec(
            code = "sat",
            expectedSizeBytes = 197_584_818L,
            sha256 = "fc22b03c18bf911ce18ca1f7dafe8e5ccf2521f1a8c72596da22117cb8acf147"
        )
    ),
    SD(
        code = "sd",
        displayName = "Sindhi",
        nativeName = "सिन्धी",
        modelFileSpec = standardIndicModelSpec(
            code = "sd",
            expectedSizeBytes = 197_584_945L,
            sha256 = "6529b3ffac5a159696b3fd34dddb6e3bda4f3cb7521307f817e201cdc37d20b3"
        )
    ),
    TA(
        code = "ta",
        displayName = "Tamil",
        nativeName = "தமிழ்",
        modelFileSpec = standardIndicModelSpec(
            code = "ta",
            expectedSizeBytes = 197_595_513L,
            sha256 = "abb7b59d706b8d27ba3fb5e5e3db7671c9e1a09bf7bc6122de507c60030e65fb"
        )
    ),
    TE(
        code = "te",
        displayName = "Telugu",
        nativeName = "తెలుగు",
        modelFileSpec = standardIndicModelSpec(
            code = "te",
            expectedSizeBytes = 197_595_693L,
            sha256 = "710f176e33080f1be84b4f38bb5f33be3f522dcf4f191bf4d5cc89f7a85924f3"
        )
    ),
    UR(
        code = "ur",
        displayName = "Urdu",
        nativeName = "اردو",
        modelFileSpec = standardIndicModelSpec(
            code = "ur",
            expectedSizeBytes = 197_585_089L,
            sha256 = "0239f1c371a38f7623f29a8d7bae79f91f16f58aba45ea67103630dbb425cb07"
        )
    );

    val includesNeuralPunctuation: Boolean
        get() = true

    val files: List<ModelFileSpec>
        get() = listOf(modelFileSpec, TOKENS_FILE_SPEC) + PUNCT_FILE_SPECS

    val totalSizeBytes: Long
        get() = files.sumOf { it.expectedSizeBytes }

    fun modelFile(indicRootDir: File): File =
        File(File(indicRootDir, LANGS_SUBDIR), modelFileSpec.fileName)

    fun tokensFile(indicRootDir: File): File =
        File(indicRootDir, TOKENS_FILE_SPEC.fileName)

    fun punctDir(indicRootDir: File): File =
        File(indicRootDir, PUNCT_SUBDIR)

    fun punctFiles(indicRootDir: File): List<Pair<ModelFileSpec, File>> {
        val dir = punctDir(indicRootDir)
        return PUNCT_FILE_SPECS.map { it to File(dir, it.fileName) }
    }

    companion object {
        const val LANGS_SUBDIR = "langs"
        const val PUNCT_SUBDIR = "punct"

        val TOKENS_FILE_SPEC = ModelFileSpec(
            fileName = "tokens.txt",
            expectedSizeBytes = 67_605L,
            sha256 = "ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2",
            downloadUrl = "$INDIC_CONFORMER_BASE_URL/tokens.txt"
        )

        val PUNCT_FILE_SPECS: List<ModelFileSpec> = listOf(
            ModelFileSpec(
                fileName = "punct-mmbert-small.model",
                expectedSizeBytes = 4_747_941L,
                sha256 = "13cb25eeae71780a9e52d3771ebbc59a7a0eb2274ebcb20e203d68460f93a6d4",
                downloadUrl = "https://huggingface.co/wasi-master/punctuation-restoration-small-onnx-int8/resolve/main/punct-mmbert-small.model"
            ),
            ModelFileSpec(
                fileName = "punct-mmbert-small.onnx",
                expectedSizeBytes = 588_015L,
                sha256 = "1d0ac3af30fa5de2c913f3ab80b26a94a790a988a270adcb239a3a5248f0efe7",
                downloadUrl = "https://huggingface.co/wasi-master/punctuation-restoration-small-onnx-int8/resolve/main/punct-mmbert-small.onnx"
            ),
            ModelFileSpec(
                fileName = "punct-mmbert-small.onnx.data",
                expectedSizeBytes = 145_913_856L,
                sha256 = "1927826af2b8dae8b879aec82647c74fd26ca79645fb300934607e60f0f526ae",
                downloadUrl = "https://huggingface.co/wasi-master/punctuation-restoration-small-onnx-int8/resolve/main/punct-mmbert-small.onnx.data"
            )
        )

        private val BY_CODE: Map<String, IndicConformerVariant> = entries.associateBy { it.code }

        fun findByCode(code: String?): IndicConformerVariant? {
            if (code.isNullOrBlank()) return null
            val normalized = code.trim().lowercase()
            return BY_CODE[normalized]
                ?: BY_CODE[normalized.substringBefore('-').substringBefore('_')]
        }

        fun fromCode(code: String?): IndicConformerVariant = findByCode(code) ?: HI
    }
}
