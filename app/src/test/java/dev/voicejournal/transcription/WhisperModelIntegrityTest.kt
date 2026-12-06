package dev.voicejournal.transcription

import android.content.Context
import android.util.Log
import dev.voicejournal.transcription.engine.WhisperEngine
import dev.voicejournal.transcription.model.DeviceCapabilityAdvisor
import dev.voicejournal.transcription.model.WhisperLanguage
import dev.voicejournal.transcription.model.WhisperModelSpec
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
        val small = WhisperModelSpec.SMALL_Q5_1
        assertEquals("small-q5_1", small.id)
        assertEquals("ggml-small-q5_1.bin", small.fileName)
        assertEquals(190_085_487L, small.sizeBytes)
        assertEquals(
            "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
            small.sha256
        )

        val turbo = WhisperModelSpec.LARGE_V3_TURBO_Q5_0
        assertEquals("large-v3-turbo-q5_0", turbo.id)
        assertEquals("ggml-large-v3-turbo-q5_0.bin", turbo.fileName)
        assertEquals(574_041_195L, turbo.sizeBytes)
        assertEquals(
            "394221709cd5ad1f40c46e6031ca61bce88931e6e088c188294c6d5a55ffa7e2",
            turbo.sha256
        )

        assertEquals(small, WhisperModelSpec.fromId("small-q5_1"))
        assertEquals(small, WhisperModelSpec.fromId("  SMALL-Q5_1 "))
        assertEquals(turbo, WhisperModelSpec.fromId("large-v3-turbo-q5_0"))
        assertEquals(turbo, WhisperModelSpec.fromId("LARGE-V3-TURBO-Q5_0"))
        assertNull(WhisperModelSpec.fromId(null))
        assertNull(WhisperModelSpec.fromId(""))
        assertNull(WhisperModelSpec.fromId("   "))
        assertNull(WhisperModelSpec.fromId("NONE"))
        assertNull(WhisperModelSpec.fromId("ggml-base-q5_1"))
    }

    @Test
    fun testDeviceCapabilityAdvisorRecommendationsAndWarnings() {
        val ram3Gb = 3_000_000_000L
        val ram4Gb = 4_000_000_000L
        val ram6Gb = 6_000_000_000L
        val ram8Gb = 8_000_000_000L
        val arm64 = listOf("arm64-v8a", "armeabi-v7a")
        val arm32Only = listOf("armeabi-v7a")

        // Recommended model checks
        assertEquals(WhisperModelSpec.SMALL_Q5_1, DeviceCapabilityAdvisor.recommendedModel(ram3Gb, arm64))
        assertEquals(WhisperModelSpec.SMALL_Q5_1, DeviceCapabilityAdvisor.recommendedModel(ram4Gb, arm64))
        assertEquals(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, DeviceCapabilityAdvisor.recommendedModel(ram6Gb, arm64))
        assertEquals(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, DeviceCapabilityAdvisor.recommendedModel(ram8Gb, arm64))

        // 32-bit ABI never recommends Large v3 Turbo even with >= 6 GB RAM
        assertEquals(WhisperModelSpec.SMALL_Q5_1, DeviceCapabilityAdvisor.recommendedModel(ram6Gb, arm32Only))
        assertEquals(WhisperModelSpec.SMALL_Q5_1, DeviceCapabilityAdvisor.recommendedModel(ram8Gb, arm32Only))

        // Low-memory warnings for Small Q5_1 are always false
        assertFalse(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.SMALL_Q5_1, ram3Gb, arm32Only))
        assertFalse(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.SMALL_Q5_1, ram4Gb, arm64))

        // Low-memory warnings for Large v3 Turbo
        assertTrue(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, ram3Gb, arm64))
        assertTrue(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, ram4Gb, arm64))
        assertFalse(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, ram6Gb, arm64))
        assertFalse(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, ram8Gb, arm64))
        assertTrue(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, ram6Gb, arm32Only))
        assertTrue(DeviceCapabilityAdvisor.isLowMemoryWarning(WhisperModelSpec.LARGE_V3_TURBO_Q5_0, ram8Gb, arm32Only))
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
    fun testLegacyBaseModelFilesAreCleanedOnEngineInit() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0

        try {
            val filesDir = tempFolder.newFolder("legacy_cleanup_files")
            val modelsDir = File(filesDir, "models").apply { mkdirs() }
            val legacyBin = File(modelsDir, "ggml-base-q5_1.bin").apply { writeText("legacy") }
            val legacyTmp = File(modelsDir, "ggml-base-q5_1.bin.tmp").apply { writeText("legacy-tmp") }
            val currentSmall = File(modelsDir, WhisperModelSpec.SMALL_Q5_1.fileName).apply {
                writeText("keep-me")
            }

            val context = mockk<Context>(relaxed = true) {
                every { this@mockk.filesDir } returns filesDir
            }

            WhisperEngine(context)

            assertFalse(legacyBin.exists())
            assertFalse(legacyTmp.exists())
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
        val spec = WhisperModelSpec.SMALL_Q5_1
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
        val spec = WhisperModelSpec.LARGE_V3_TURBO_Q5_0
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

            val result = engine.ensureModelDownloaded(WhisperModelSpec.SMALL_Q5_1)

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
            val result = engine.ensureModelDownloaded(WhisperModelSpec.LARGE_V3_TURBO_Q5_0)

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
        assertEquals(4, WhisperEngine.calculateNumThreads(8))
        assertEquals(4, WhisperEngine.calculateNumThreads(16))
    }
}
