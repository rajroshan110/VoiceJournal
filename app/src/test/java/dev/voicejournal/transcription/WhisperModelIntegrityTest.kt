package dev.voicejournal.transcription

import android.content.Context
import android.util.Log
import dev.voicejournal.transcription.engine.SherpaHinglishEngine
import dev.voicejournal.transcription.engine.SherpaIndicConformerEngine
import dev.voicejournal.transcription.engine.SherpaParakeetEngine
import dev.voicejournal.transcription.engine.SherpaSenseVoiceEngine
import dev.voicejournal.transcription.engine.WhisperEngine
import dev.voicejournal.transcription.model.IndicConformerVariant
import dev.voicejournal.transcription.model.SttModelSpec
import dev.voicejournal.transcription.model.WhisperLanguage
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.security.MessageDigest

class WhisperModelIntegrityTest {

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
        assertEquals(5, SttModelSpec.entries.size)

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

        val whisperSmall = SttModelSpec.WHISPER_SMALL
        assertEquals("whisper-small-q8_0", whisperSmall.id)
        assertEquals("Whisper Small (Hindi & Global)", whisperSmall.displayName)
        assertEquals(264_464_607L, whisperSmall.sizeBytes)
        assertEquals("1.0-small-q8_0", whisperSmall.version)
        assertTrue(whisperSmall.files.isNotEmpty())
        assertNotNull(whisperSmall.sha256)
        assertTrue(sha256Regex.matches(whisperSmall.sha256))

        assertEquals(parakeet, SttModelSpec.fromId("parakeet-ultra-v3"))
        assertEquals(parakeet, SttModelSpec.fromId("  PARAKEET-ULTRA-V3 "))
        assertEquals(indicConformer, SttModelSpec.fromId("indicconformer"))
        assertEquals(indicConformer, SttModelSpec.fromId("indicconformer-hi-int8"))
        assertEquals(indicConformer, SttModelSpec.fromId("  INDICCONFORMER-HI-INT8 "))
        assertEquals(hinglishSwift, SttModelSpec.fromId("hinglish-swift"))
        assertEquals(senseVoice, SttModelSpec.fromId("sensevoice-small-int8"))
        assertEquals(whisperSmall, SttModelSpec.fromId("whisper-small-q8_0"))
        assertEquals(whisperSmall, SttModelSpec.fromId("WHISPER-SMALL-Q8_0"))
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
        }

        assertEquals(IndicConformerVariant.HI, IndicConformerVariant.fromCode("hi"))
        assertEquals(IndicConformerVariant.TA, IndicConformerVariant.fromCode("ta"))
        assertEquals(IndicConformerVariant.MR, IndicConformerVariant.fromCode("  MR "))
        assertEquals(IndicConformerVariant.HI, IndicConformerVariant.fromCode(null))
        assertEquals(IndicConformerVariant.HI, IndicConformerVariant.fromCode("xx-unknown"))
    }

    @Test
    fun testSherpaIndicConformerDevanagariPunctuation() {
        assertEquals(
            "क्या हाल है?",
            SherpaIndicConformerEngine.formatIndicUtterance("क्या हाल है", "hi")
        )
        assertEquals(
            "आप कब आ रहे हैं?",
            SherpaIndicConformerEngine.formatIndicUtterance("आप कब आ रहे हैं", "hi")
        )
        assertEquals(
            "आज मौसम अच्छा है।",
            SherpaIndicConformerEngine.formatIndicUtterance("आज मौसम अच्छा है", "hi")
        )
    }

    @Test
    fun testWhisperLanguageIndicConformerSupport() {
        assertTrue(WhisperLanguage.isIndicConformerSupported("auto"))
        assertTrue(WhisperLanguage.isIndicConformerSupported(null))
        assertTrue(WhisperLanguage.isIndicConformerSupported("hi"))
        assertTrue(WhisperLanguage.isIndicConformerSupported("hi-IN"))
        assertFalse(WhisperLanguage.isIndicConformerSupported("en"))
        assertFalse(WhisperLanguage.isIndicConformerSupported("fr"))
        assertFalse(WhisperLanguage.isIndicConformerSupported("ja"))
    }

    @Test
    fun testWhisperLanguageParakeetSupport() {
        assertTrue(WhisperLanguage.isParakeetSupported("auto"))
        assertTrue(WhisperLanguage.isParakeetSupported(null))
        assertTrue(WhisperLanguage.isParakeetSupported("en"))
        assertTrue(WhisperLanguage.isParakeetSupported("EN-US"))
        assertTrue(WhisperLanguage.isParakeetSupported("fr"))
        assertTrue(WhisperLanguage.isParakeetSupported("de"))
        assertTrue(WhisperLanguage.isParakeetSupported("es"))
        assertFalse(WhisperLanguage.isParakeetSupported("hi"))
        assertFalse(WhisperLanguage.isParakeetSupported("hi-IN"))
        assertFalse(WhisperLanguage.isParakeetSupported("ja"))
        assertFalse(WhisperLanguage.isParakeetSupported("zh"))
        assertFalse(WhisperLanguage.isParakeetSupported("ar"))
    }

    @Test
    fun testWhisperLanguageCatalogAndLookup() {
        val all = WhisperLanguage.ALL
        assertTrue(all.size > 50)
        assertEquals(WhisperLanguage.AUTO, all[0])
        assertEquals(WhisperLanguage.ENGLISH, all[1])
        assertEquals(WhisperLanguage.HINDI, all[2])

        val remaining = all.drop(3)
        assertEquals(remaining.sortedBy { it.displayName }, remaining)

        assertEquals(WhisperLanguage.HINDI, WhisperLanguage.findByCode("hi"))
        assertEquals(WhisperLanguage.ENGLISH, WhisperLanguage.findByCode("en"))
        assertEquals(WhisperLanguage.AUTO, WhisperLanguage.findByCode("auto"))
        assertEquals(WhisperLanguage.HINDI, WhisperLanguage.findByCode("hi-IN"))
        assertEquals(WhisperLanguage.ENGLISH, WhisperLanguage.findByCode("  EN_US "))

        val spanish = WhisperLanguage.findByCode("es")
        assertNotNull(spanish)
        assertEquals("es", spanish?.code)
        assertEquals("Spanish", spanish?.displayName)

        assertNull(WhisperLanguage.findByCode(null))
        assertNull(WhisperLanguage.findByCode("  "))
        assertNull(WhisperLanguage.findByCode("xx-unknown"))

        assertEquals(WhisperLanguage.HINDI, WhisperLanguage.fromCode("hi"))
        assertEquals(WhisperLanguage.HINDI, WhisperLanguage.fromCode("hi-IN"))
        assertEquals(WhisperLanguage.AUTO, WhisperLanguage.fromCode("xx-unknown"))
        assertEquals(WhisperLanguage.AUTO, WhisperLanguage.fromCode(null))
    }

    @Test
    fun testLegacyModelFilesAreCleanedOnEngineInit() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0

        try {
            val filesDir = tempFolder.newFolder("legacy_cleanup_files")
            val modelsDir = File(filesDir, "models").apply { mkdirs() }
            val legacyFiles = listOf(
                "ggml-base-q5_1.bin",
                "ggml-base-q5_1.bin.tmp",
                "ggml-small-q5_1.bin",
                "ggml-small-q5_1.bin.tmp",
                "ggml-large-v3-turbo-q5_0.bin",
                "ggml-large-v3-turbo-q5_0.bin.tmp"
            ).map { name -> File(modelsDir, name).apply { writeText("legacy-$name") } }
            val currentSmall = File(modelsDir, SttModelSpec.WHISPER_SMALL.fileName).apply {
                writeText("keep-me")
            }

            val context = mockk<Context>(relaxed = true) {
                every { this@mockk.filesDir } returns filesDir
            }

            WhisperEngine(context)

            legacyFiles.forEach { legacyFile ->
                assertFalse("Expected ${legacyFile.name} to be deleted", legacyFile.exists())
            }
            assertTrue(currentSmall.exists())
        } finally {
            unmockkStatic(Log::class)
        }
    }

    @Test
    fun testValidModelSha256Verification() {
        val sampleFile = tempFolder.newFile("sample_model.bin")
        val sampleData = "Whisper GGML Q5_1 Model Binary Verification Content".toByteArray()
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
        val spec = SttModelSpec.WHISPER_SMALL
        val prodModel = File(modelsDir, spec.fileName)
        val initialProdBytes = "Valid Previous Production Model".toByteArray()
        prodModel.writeBytes(initialProdBytes)

        val tempDownload = File(modelsDir, "${spec.fileName}.tmp")
        val corruptBytes = "Corrupted / Tampered Model Content".toByteArray()
        tempDownload.writeBytes(corruptBytes)

        val computedSha = calculateSha256(tempDownload)
        assertFalse(computedSha == spec.sha256)

        val isVerified = (computedSha == spec.sha256)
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
        val spec = SttModelSpec.WHISPER_SMALL
        val prodModel = File(modelsDir, spec.fileName)
        val tempDownload = File(modelsDir, "${spec.fileName}.tmp")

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
    fun testRedirectUrlResolutionAndHttpsVerification() {
        val currentUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin"

        // 1. Relative redirect resolution
        val relativeRedirect = "/cdn-lfs/ggml-small-q5_1.bin"
        val resolved = WhisperEngine.resolveRedirectUrl(currentUrl, relativeRedirect)
        assertEquals("https://huggingface.co/cdn-lfs/ggml-small-q5_1.bin", resolved)
        assertTrue(resolved.startsWith("https://"))

        // 2. Sibling relative redirect resolution
        val siblingRedirect = "ggml-small-q5_1-mirror.bin"
        val resolvedSibling = WhisperEngine.resolveRedirectUrl(currentUrl, siblingRedirect)
        assertEquals("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1-mirror.bin", resolvedSibling)
        assertTrue(resolvedSibling.startsWith("https://"))

        // 3. Absolute HTTPS redirect resolution (case-insensitive scheme)
        val absoluteHttpsRedirect = "HTTPS://cdn.huggingface.co/model.bin"
        val resolvedAbsolute = WhisperEngine.resolveRedirectUrl(currentUrl, absoluteHttpsRedirect)
        assertEquals("https://cdn.huggingface.co/model.bin", resolvedAbsolute.lowercase())
        assertTrue(java.net.URL(resolvedAbsolute).protocol.equals("https", ignoreCase = true))

        // 4. Insecure HTTP redirect (including mixed-case) must throw SecurityException
        val insecureRedirect = "http://insecure-cdn.com/model.bin"
        assertThrows(SecurityException::class.java) {
            WhisperEngine.resolveRedirectUrl(currentUrl, insecureRedirect)
        }
        assertThrows(SecurityException::class.java) {
            WhisperEngine.resolveRedirectUrl(currentUrl, "HTTP://insecure-cdn.com/model.bin")
        }

        // 5. Insecure non-HTTPS schemes (e.g. file:, ftp:) must throw SecurityException
        assertThrows(SecurityException::class.java) {
            WhisperEngine.resolveRedirectUrl(currentUrl, "file:///etc/passwd")
        }
        assertThrows(SecurityException::class.java) {
            WhisperEngine.resolveRedirectUrl(currentUrl, "ftp://example.com/model.bin")
        }
    }

    @Test
    fun testEnsureModelDownloadedDisablesAutoRedirectsAndBlocksHttpRedirect() = runBlocking {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0

        try {
            val filesDir = tempFolder.newFolder("files")
            val context = mockk<Context>(relaxed = true) {
                every { this@mockk.filesDir } returns filesDir
            }
            val engine = WhisperEngine(context)

            val connections = mutableListOf<HttpURLConnection>()
            engine.connectionFactory = { _ ->
                mockk<HttpURLConnection>(relaxed = true) {
                    every { responseCode } returns HttpURLConnection.HTTP_MOVED_TEMP
                    every { getHeaderField("Location") } returns "http://insecure.example.com/model.bin"
                }.also { connections.add(it) }
            }

            val result = engine.ensureModelDownloaded(SttModelSpec.WHISPER_SMALL)

            assertFalse(result)
            assertTrue(connections.isNotEmpty())
            connections.forEach { conn ->
                verify { conn.instanceFollowRedirects = false }
            }
        } finally {
            unmockkStatic(Log::class)
        }
    }

    @Test
    fun testEnsureModelDownloadedFollowsHttpsRedirectsWithManualRedirectDisabled() = runBlocking {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0

        try {
            val filesDir = tempFolder.newFolder("files_https")
            val context = mockk<Context>(relaxed = true) {
                every { this@mockk.filesDir } returns filesDir
            }
            val engine = WhisperEngine(context)

            val requestedUrls = mutableListOf<String>()
            val connections = mutableListOf<HttpURLConnection>()
            engine.connectionFactory = { url ->
                val urlStr = url.toString()
                requestedUrls.add(urlStr)
                val conn = if (requestedUrls.size == 1) {
                    mockk<HttpURLConnection>(relaxed = true) {
                        every { responseCode } returns HttpURLConnection.HTTP_MOVED_PERM
                        every { getHeaderField("Location") } returns "HTTPS://cdn.huggingface.co/verified-model.bin"
                    }
                } else {
                    mockk<HttpURLConnection>(relaxed = true) {
                        every { responseCode } returns HttpURLConnection.HTTP_OK
                        every { contentLengthLong } returns 4L
                        every { inputStream } returns ByteArrayInputStream(byteArrayOf(1, 2, 3, 4))
                    }
                }
                connections.add(conn)
                conn
            }

            // Fails size/hash check after following HTTPS redirect, proving redirect happened safely
            val result = engine.ensureModelDownloaded(SttModelSpec.WHISPER_SMALL)

            assertFalse(result)
            assertTrue(requestedUrls.any { it.equals("https://cdn.huggingface.co/verified-model.bin", ignoreCase = true) })
            connections.forEach { conn ->
                verify { conn.instanceFollowRedirects = false }
            }
        } finally {
            unmockkStatic(Log::class)
        }
    }

    @Test
    fun testThreadSchedulingClampRange() {
        assertEquals(2, WhisperEngine.calculateNumThreads(0))
        assertEquals(2, WhisperEngine.calculateNumThreads(1))
        assertEquals(2, WhisperEngine.calculateNumThreads(2))
        assertEquals(3, WhisperEngine.calculateNumThreads(3))
        assertEquals(4, WhisperEngine.calculateNumThreads(4))
        assertEquals(5, WhisperEngine.calculateNumThreads(5))
        assertEquals(6, WhisperEngine.calculateNumThreads(6))
        assertEquals(6, WhisperEngine.calculateNumThreads(8))
        assertEquals(6, WhisperEngine.calculateNumThreads(16))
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
}
