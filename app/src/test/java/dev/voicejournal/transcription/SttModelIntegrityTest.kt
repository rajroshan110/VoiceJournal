package dev.voicejournal.transcription

import dev.voicejournal.transcription.engine.NeuralPunctuationRestorer
import dev.voicejournal.transcription.engine.SentencePieceBpeTokenizer
import dev.voicejournal.transcription.engine.SherpaHinglishEngine
import dev.voicejournal.transcription.engine.SherpaParakeetEngine
import dev.voicejournal.transcription.engine.SherpaSenseVoiceEngine
import dev.voicejournal.transcription.engine.SttFailureGuidance
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class SttModelIntegrityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { fis ->
            val buffer = ByteArray(8192)
            var bytesRead = fis.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = fis.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun testModelSpecConstantsAndLookup() {
        val sha256Regex = Regex("^[0-9a-f]{64}$")
        assertEquals(4, SttModelSpec.entries.size)

        val parakeet = SttModelSpec.PARAKEET_ULTRA
        assertEquals("parakeet-ultra-v3", parakeet.id)
        assertEquals("Parakeet Ultra (Fast English & EU)", parakeet.displayName)
        assertEquals(684_624_010L, parakeet.sizeBytes)
        assertEquals("1.0-parakeet-ultra-v3", parakeet.version)
        assertTrue(parakeet.files.isNotEmpty())
        parakeet.files.forEach { fileSpec ->
            val sha = fileSpec.sha256
            assertNotNull("Expected SHA-256 for ${fileSpec.fileName}", sha)
            assertTrue("Expected 64-char hex SHA-256 for ${fileSpec.fileName}", sha256Regex.matches(sha!!))
        }

        val indicConformer = SttModelSpec.INDIC_CONFORMER
        assertEquals("indicconformer", indicConformer.id)
        assertEquals("IndicConformer (22 Indian Langs)", indicConformer.displayName)
        assertEquals(197_745_441L, indicConformer.sizeBytes)
        assertEquals("1.0-indicconformer-int8", indicConformer.version)
        assertTrue(indicConformer.files.isEmpty())

        val hinglishSwift = SttModelSpec.HINGLISH_SWIFT
        assertEquals("hinglish-swift", hinglishSwift.id)
        assertEquals("Oriserve Hinglish (Swift)", hinglishSwift.displayName)
        assertEquals(160_719_803L, hinglishSwift.sizeBytes)
        assertEquals("1.0-hinglish-swift", hinglishSwift.version)
        assertEquals(3, hinglishSwift.files.size)
        hinglishSwift.files.forEach { fileSpec ->
            val sha = fileSpec.sha256
            assertNotNull("Expected SHA-256 for ${fileSpec.fileName}", sha)
            assertTrue("Expected 64-char hex SHA-256 for ${fileSpec.fileName}", sha256Regex.matches(sha!!))
        }

        val senseVoice = SttModelSpec.SENSE_VOICE
        assertEquals("sensevoice-small-int8", senseVoice.id)
        assertEquals("SenseVoiceSmall (INT8)", senseVoice.displayName)
        assertEquals(239_549_735L, senseVoice.sizeBytes)
        assertEquals("1.0-sensevoice-int8", senseVoice.version)
        assertEquals(2, senseVoice.files.size)
        senseVoice.files.forEach { fileSpec ->
            val sha = fileSpec.sha256
            assertNotNull("Expected SHA-256 for ${fileSpec.fileName}", sha)
            assertTrue("Expected 64-char hex SHA-256 for ${fileSpec.fileName}", sha256Regex.matches(sha!!))
        }

        assertEquals(parakeet, SttModelSpec.fromId("parakeet-ultra-v3"))
        assertEquals(parakeet, SttModelSpec.fromId("  PARAKEET-ULTRA-V3 "))
        assertEquals(indicConformer, SttModelSpec.fromId("indicconformer"))
        assertEquals(hinglishSwift, SttModelSpec.fromId("hinglish-swift"))
        assertEquals(senseVoice, SttModelSpec.fromId("sensevoice-small-int8"))

        // Legacy / removed model IDs return null cleanly
        assertNull(SttModelSpec.fromId("whisper-small-q8_0"))
        assertNull(SttModelSpec.fromId("WHISPER-SMALL-Q8_0"))
        assertNull(SttModelSpec.fromId("omnilingual-asr-300m-ctc"))
        assertNull(SttModelSpec.fromId("  OMNILINGUAL-ASR-300M-CTC "))
        assertNull(SttModelSpec.fromId("indicconformer-hi-int8"))
        assertNull(SttModelSpec.fromId("  INDICCONFORMER-HI-INT8 "))
        assertNull(SttModelSpec.fromId(null))
        assertNull(SttModelSpec.fromId(""))
        assertNull(SttModelSpec.fromId("   "))
        assertNull(SttModelSpec.fromId("NONE"))
        assertNull(SttModelSpec.fromId("small-q5_1"))
        assertNull(SttModelSpec.fromId("large-v3-turbo-q5_0"))
        assertNull(SttModelSpec.fromId("ggml-base-q5_1"))
    }

    @Test
    fun testIndicConformerVariantCatalogAndHashes() {
        val sha256Regex = Regex("^[0-9a-f]{64}$")
        val variants = IndicConformerVariant.entries
        assertEquals(22, variants.size)
        assertEquals(22, variants.map { it.code }.toSet().size)

        val tokensSpec = IndicConformerVariant.TOKENS_FILE_SPEC
        assertEquals(67_605L, tokensSpec.expectedSizeBytes)
        assertEquals(
            "ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2",
            tokensSpec.sha256
        )

        val punctSpecs = IndicConformerVariant.PUNCT_FILE_SPECS
        assertEquals(3, punctSpecs.size)
        assertEquals(
            151_249_812L,
            punctSpecs.sumOf { it.expectedSizeBytes }
        )
        assertEquals(348_995_253L, IndicConformerVariant.HI.totalSizeBytes)
        assertEquals(5, IndicConformerVariant.HI.files.size)
        assertTrue(IndicConformerVariant.HI.includesNeuralPunctuation)

        val allSha256s = mutableListOf<String>()
        allSha256s.add(tokensSpec.sha256!!)
        punctSpecs.forEach { pSpec ->
            val sha = pSpec.sha256
            assertNotNull("Expected SHA-256 for ${pSpec.fileName}", sha)
            assertTrue("Expected 64-char hex SHA-256 for ${pSpec.fileName}", sha256Regex.matches(sha!!))
            assertTrue("Expected HTTPS url for ${pSpec.fileName}", pSpec.downloadUrl.startsWith("https://"))
            allSha256s.add(sha)
        }

        variants.forEach { variant ->
            assertTrue("Expected non-blank code", variant.code.isNotBlank())
            assertTrue("Expected non-blank displayName for ${variant.code}", variant.displayName.isNotBlank())
            assertTrue("Expected non-blank nativeName for ${variant.code}", variant.nativeName.isNotBlank())
            val spec = variant.modelFileSpec
            assertTrue("Expected valid size for ${variant.code}", spec.expectedSizeBytes > 100_000_000L)
            val sha = spec.sha256
            assertNotNull("Expected SHA-256 for ${variant.code}", sha)
            assertTrue("Expected 64-char hex SHA-256 for ${variant.code}", sha256Regex.matches(sha!!))
            assertTrue("Expected HTTPS url for ${variant.code}", spec.downloadUrl.startsWith("https://"))
            allSha256s.add(sha)

            assertTrue(variant.includesNeuralPunctuation)
            assertEquals(5, variant.files.size)
            assertEquals(
                spec.expectedSizeBytes + tokensSpec.expectedSizeBytes + punctSpecs.sumOf { it.expectedSizeBytes },
                variant.totalSizeBytes
            )
            assertEquals(variant.files.sumOf { it.expectedSizeBytes }, variant.totalSizeBytes)
        }

        assertEquals(
            "Expected all SHA-256 hashes (22 models + tokens + 3 punct files) to be distinct",
            26,
            allSha256s.toSet().size
        )

        assertEquals(IndicConformerVariant.HI, IndicConformerVariant.fromCode("hi"))
        assertEquals(IndicConformerVariant.TA, IndicConformerVariant.fromCode("ta"))
        assertEquals(IndicConformerVariant.MR, IndicConformerVariant.fromCode("  MR "))
        assertEquals(IndicConformerVariant.HI, IndicConformerVariant.fromCode(null))
        assertEquals(IndicConformerVariant.HI, IndicConformerVariant.fromCode("xx-unknown"))
    }

    @Test
    fun testValidModelSha256Verification() {
        val sampleFile = tempFolder.newFile("sample_model.bin")
        val sampleData = "STT Model Binary Verification Content".toByteArray()
        sampleFile.writeBytes(sampleData)

        val computedSha = calculateSha256(sampleFile)
        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(sampleData)
            .joinToString("") { "%02x".format(it) }

        assertEquals(expectedSha, computedSha)
    }

    @Test
    fun testCorruptedModelFailsVerificationAndIsRejected() {
        val modelsDir = tempFolder.newFolder("models")
        val spec = SttModelSpec.SENSE_VOICE
        val fileSpec = spec.files.first()
        val prodModel = File(modelsDir, fileSpec.fileName)
        val initialProdBytes = "Valid Previous Production Model".toByteArray()
        prodModel.writeBytes(initialProdBytes)

        val tempDownload = File(modelsDir, "${fileSpec.fileName}.tmp")
        val corruptBytes = "Corrupted / Tampered Model Content".toByteArray()
        tempDownload.writeBytes(corruptBytes)

        val computedSha = calculateSha256(tempDownload)
        assertFalse(computedSha == fileSpec.sha256)

        val isVerified = (computedSha == fileSpec.sha256)
        if (!isVerified) {
            tempDownload.delete()
        }

        assertFalse(tempDownload.exists())
        assertTrue(prodModel.exists())
        assertEquals(initialProdBytes.size.toLong(), prodModel.length())
    }

    @Test
    fun testAtomicPromotionOnVerifiedModel() {
        val modelsDir = tempFolder.newFolder("models_promote")
        val spec = SttModelSpec.SENSE_VOICE
        val fileSpec = spec.files.first()
        val prodModel = File(modelsDir, fileSpec.fileName)
        val tempDownload = File(modelsDir, "${fileSpec.fileName}.tmp")

        val validBytes = "Verified Model Payload".toByteArray()
        tempDownload.writeBytes(validBytes)

        val computedSha = calculateSha256(tempDownload)
        val mockExpectedSha = computedSha

        var isPromoted = false
        if (computedSha == mockExpectedSha) {
            if (prodModel.exists()) prodModel.delete()
            isPromoted = tempDownload.renameTo(prodModel)
        }

        assertTrue(isPromoted)
        assertTrue(prodModel.exists())
        assertFalse(tempDownload.exists())
        assertEquals(validBytes.size.toLong(), prodModel.length())
    }

    @Test
    fun testSherpaParakeetRedirectUrlResolutionAndHttpsVerification() {
        val currentUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/encoder.int8.onnx"

        val resolvedRelative = SherpaParakeetEngine.resolveRedirectUrl(currentUrl, "/cdn-lfs/encoder.int8.onnx")
        assertEquals("https://huggingface.co/cdn-lfs/encoder.int8.onnx", resolvedRelative)

        val resolvedAbsolute = SherpaParakeetEngine.resolveRedirectUrl(currentUrl, "HTTPS://cdn.huggingface.co/encoder.int8.onnx")
        assertTrue(resolvedAbsolute.lowercase().startsWith("https://"))

        assertThrows(SecurityException::class.java) {
            SherpaParakeetEngine.resolveRedirectUrl(currentUrl, "http://insecure-cdn.com/encoder.int8.onnx")
        }
        assertThrows(SecurityException::class.java) {
            SherpaParakeetEngine.resolveRedirectUrl(currentUrl, "file:///etc/passwd")
        }
    }

    @Test
    fun testSherpaSenseVoiceAndHinglishRedirectUrlResolution() {
        val senseVoiceUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/main/model.int8.onnx"
        assertEquals(
            "https://huggingface.co/cdn-lfs/model.int8.onnx",
            SherpaSenseVoiceEngine.resolveRedirectUrl(senseVoiceUrl, "/cdn-lfs/model.int8.onnx")
        )
        assertTrue(
            SherpaSenseVoiceEngine.resolveRedirectUrl(senseVoiceUrl, "HTTPS://cdn.huggingface.co/model.int8.onnx")
                .lowercase().startsWith("https://")
        )
        assertThrows(SecurityException::class.java) {
            SherpaSenseVoiceEngine.resolveRedirectUrl(senseVoiceUrl, "http://insecure.example.com/model.int8.onnx")
        }
        assertThrows(SecurityException::class.java) {
            SherpaSenseVoiceEngine.resolveRedirectUrl(senseVoiceUrl, "file:///etc/passwd")
        }

        val hinglishUrl = "https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx/resolve/main/hi-hinglish-swift/encoder.int8.onnx"
        assertEquals(
            "https://huggingface.co/cdn-lfs/encoder.int8.onnx",
            SherpaHinglishEngine.resolveRedirectUrl(hinglishUrl, "/cdn-lfs/encoder.int8.onnx")
        )
        assertTrue(
            SherpaHinglishEngine.resolveRedirectUrl(hinglishUrl, "HTTPS://cdn.huggingface.co/encoder.int8.onnx")
                .lowercase().startsWith("https://")
        )
        assertThrows(SecurityException::class.java) {
            SherpaHinglishEngine.resolveRedirectUrl(hinglishUrl, "http://insecure.example.com/encoder.int8.onnx")
        }
        assertThrows(SecurityException::class.java) {
            SherpaHinglishEngine.resolveRedirectUrl(hinglishUrl, "file:///etc/passwd")
        }
    }

    @Test
    fun testSttFailureGuidanceAcrossAllModelsAndCrashPrevention() {
        val shortChunk = FloatArray(120) { 0.2f }
        val normalized = SttFailureGuidance.normalizeChunkForRecognizer(shortChunk)
        assertEquals(8000, normalized.size)
        assertEquals(0.2f, normalized[0], 0.0001f)
        assertEquals(0f, normalized[7999], 0.0001f)

        val validChunk = FloatArray(8000) { 0.1f }
        assertTrue(SttFailureGuidance.normalizeChunkForRecognizer(validChunk) === validChunk)

        assertEquals("hello", SttFailureGuidance.sanitizeRecognizedText("  \uFFFDhello\u0000  "))
        assertFalse(SttFailureGuidance.isMeaningfulSpeechOutput("... \uFFFD --- "))
        assertTrue(SttFailureGuidance.isMeaningfulSpeechOutput("नमस्ते"))
        assertTrue(SttFailureGuidance.isMeaningfulSpeechOutput("Hello world"))

        val parakeetMsg = SttFailureGuidance.buildFailureMessage(SttModelSpec.PARAKEET_ULTRA)
        assertTrue(parakeetMsg.contains("Parakeet Ultra"))
        assertTrue(parakeetMsg.contains("IndicConformer"))

        val indicMsg = SttFailureGuidance.buildFailureMessage(
            SttModelSpec.INDIC_CONFORMER,
            IndicConformerVariant.HI
        )
        assertTrue(indicMsg.contains("Hindi"))
        assertTrue(indicMsg.contains("Parakeet Ultra"))

        val hinglishMsg = SttFailureGuidance.buildFailureMessage(SttModelSpec.HINGLISH_SWIFT)
        assertTrue(hinglishMsg.contains("Oriserve Hinglish"))
        assertTrue(hinglishMsg.contains("IndicConformer"))

        val senseVoiceMsg = SttFailureGuidance.buildFailureMessage(SttModelSpec.SENSE_VOICE)
        assertTrue(senseVoiceMsg.contains("SenseVoiceSmall"))
        assertTrue(senseVoiceMsg.contains("Parakeet Ultra"))

        var contextReleased = false
        val linkErrorResult = SttFailureGuidance.handleTranscribeThrowable(
            spec = SttModelSpec.PARAKEET_ULTRA,
            throwable = UnsatisfiedLinkError("native decode abort")
        ) {
            contextReleased = true
        }
        assertTrue(contextReleased)
        assertTrue(linkErrorResult.isFailure)
        assertTrue(linkErrorResult.exceptionOrNull()?.message?.contains("Parakeet Ultra") == true)
    }

    @Test
    fun testSentencePieceBpeTokenizerProtobufAndByteFallback() {
        val modelBytes = buildSyntheticSentencePieceModelProto(
            pieces = listOf(
                Triple("<unk>", 0f, 2),
                Triple("</s>", 0f, 3),
                Triple("<s>", 0f, 3),
                Triple("\u2581", -1.0f, 1),
                Triple("a", -2.0f, 1),
                Triple("b", -2.0f, 1),
                Triple("ab", -0.5f, 1),
                Triple("\u2581ab", -0.1f, 1),
                Triple("<0xE0>", 0f, 6),
                Triple("<0xA4>", 0f, 6),
                Triple("<0x85>", 0f, 6)
            ),
            unkId = 0,
            bosId = 2,
            eosId = 1
        )

        val modelFile = tempFolder.newFile("punct-test.model")
        modelFile.writeBytes(modelBytes)

        val tokenizer = SentencePieceBpeTokenizer(modelFile)
        assertEquals(0, tokenizer.unkId)
        assertEquals(2, tokenizer.bosId)
        assertEquals(1, tokenizer.eosId)

        val merged = tokenizer.tokenize("ab ab")
        assertTrue(merged.ids.contentEquals(intArrayOf(6, 7)))
        assertTrue(merged.endOffsets.contentEquals(intArrayOf(2, 5)))

        // 'अ' (U+0905) is not in normal vocab -> falls back to UTF-8 <0xE0><0xA4><0x85>
        val byteFallback = tokenizer.tokenize("अ")
        assertTrue(byteFallback.ids.contentEquals(intArrayOf(8, 9, 10)))
        assertTrue(byteFallback.endOffsets.contentEquals(intArrayOf(1, 1, 1)))
    }

    @Test
    fun testNeuralPunctuationRestorerScriptAwareAndFallback() {
        val restorer = NeuralPunctuationRestorer()

        assertEquals(
            "pi is 3.14 time is 10:30 क्या हाल है",
            restorer.stripMarksForTest("pi is 3.14, time is 10:30! क्या हाल है।")
        )
        assertEquals("।", restorer.scriptAwareMarkForTest(1, 'ह'))
        assertEquals(".", restorer.scriptAwareMarkForTest(1, 'a'))
        assertEquals(",", restorer.scriptAwareMarkForTest(2, 'a'))
        assertEquals("?", restorer.scriptAwareMarkForTest(3, 'ह'))

        val clean = "आज है क्या है"
        val punctuated = restorer.applyLabelsToText(
            cleanText = clean,
            endOffsets = intArrayOf(1, 2, 5, 10, 13),
            labels = intArrayOf(1, 2, 1, 0, 3) // index 1 is mid-word -> ignored
        )
        assertEquals("आज, है। क्या है?", punctuated)

        val missingDir = File(tempFolder.root, "missing_punct_dir")
        assertFalse(restorer.isModelReady(missingDir))
        assertEquals(
            "pi is 3.14 क्या हाल है",
            restorer.restorePunctuation("pi is 3.14, क्या हाल है।", missingDir)
        )

        val invalidDir = tempFolder.newFolder("invalid_punct_dir")
        IndicConformerVariant.PUNCT_FILE_SPECS.forEach { spec ->
            File(invalidDir, spec.fileName).writeBytes(byteArrayOf(1, 2, 3))
        }
        assertFalse(restorer.isModelReady(invalidDir))
        assertEquals(
            "आज मौसम अच्छा है",
            restorer.restorePunctuation("आज मौसम अच्छा है।", invalidDir)
        )
    }

    private fun buildSyntheticSentencePieceModelProto(
        pieces: List<Triple<String, Float, Int>>,
        unkId: Int,
        bosId: Int,
        eosId: Int
    ): ByteArray {
        fun ByteArrayOutputStream.writeVarint(value: Int) {
            var v = value
            while ((v and 0x7F.inv()) != 0) {
                write((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            write(v and 0x7F)
        }

        fun ByteArrayOutputStream.writeTag(fieldNumber: Int, wireType: Int) {
            writeVarint((fieldNumber shl 3) or wireType)
        }

        val out = ByteArrayOutputStream()
        for ((piece, score, type) in pieces) {
            val spOut = ByteArrayOutputStream()
            val pieceBytes = piece.toByteArray(Charsets.UTF_8)
            spOut.writeTag(1, 2)
            spOut.writeVarint(pieceBytes.size)
            spOut.write(pieceBytes)

            spOut.writeTag(2, 5)
            spOut.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(score).array())

            spOut.writeTag(3, 0)
            spOut.writeVarint(type)

            val spBytes = spOut.toByteArray()
            out.writeTag(1, 2)
            out.writeVarint(spBytes.size)
            out.write(spBytes)
        }

        val trainerOut = ByteArrayOutputStream()
        trainerOut.writeTag(40, 0)
        trainerOut.writeVarint(unkId)
        trainerOut.writeTag(41, 0)
        trainerOut.writeVarint(bosId)
        trainerOut.writeTag(42, 0)
        trainerOut.writeVarint(eosId)
        val trainerBytes = trainerOut.toByteArray()
        out.writeTag(2, 2)
        out.writeVarint(trainerBytes.size)
        out.write(trainerBytes)

        return out.toByteArray()
    }
}
