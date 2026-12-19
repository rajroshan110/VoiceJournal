package dev.voicejournal.data.backup.crypto

import android.content.Context
import dev.voicejournal.data.backup.v1.BackupUnpacker
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupCryptoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // Use minimum safe iteration count for fast unit tests while exercising the exact production path.
    private val testIterations = 10_000
    private val testChunkSize = 1_024

    private fun encryptBytes(
        plaintext: ByteArray,
        passphrase: String = "correct-horse-battery-staple",
        chunkSize: Int = testChunkSize,
        iterations: Int = testIterations
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val enc = BackupCrypto.EncryptingOutputStream(
            target = out,
            passphrase = passphrase.toCharArray(),
            iterations = iterations,
            chunkSize = chunkSize
        )
        enc.write(plaintext)
        enc.finish()
        enc.close()
        return out.toByteArray()
    }

    private fun decryptBytes(
        ciphertext: ByteArray,
        passphrase: String = "correct-horse-battery-staple"
    ): ByteArray {
        val dec = BackupCrypto.DecryptingInputStream(
            source = ByteArrayInputStream(ciphertext),
            passphrase = passphrase.toCharArray()
        )
        val result = dec.readBytes()
        dec.close()
        return result
    }

    @Test
    fun roundTrip_emptyAndBoundaryAndMultiChunkPayloads() {
        val rng = Random(42L)
        val sizes = listOf(0, 1, 10, testChunkSize - 1, testChunkSize, testChunkSize + 1, testChunkSize * 3 + 17)
        for (size in sizes) {
            val plaintext = ByteArray(size).also(rng::nextBytes)
            val encrypted = encryptBytes(plaintext)
            val decrypted = decryptBytes(encrypted)
            assertArrayEquals("Round-trip failed for size=$size", plaintext, decrypted)
        }
    }

    @Test
    fun encryptedOutput_startsWithMagicAndHidesPlaintext() {
        val secretText = "My super private voice journal entry about secret plans."
        val encrypted = encryptBytes(secretText.toByteArray(StandardCharsets.UTF_8))

        val prefix = String(encrypted.copyOfRange(0, 8), StandardCharsets.US_ASCII)
        assertEquals(BackupCrypto.MAGIC_STRING, prefix)
        assertFalse(encrypted.copyOfRange(0, 2).contentEquals(byteArrayOf('P'.code.toByte(), 'K'.code.toByte())))

        val rawAsString = String(encrypted, StandardCharsets.ISO_8859_1)
        assertFalse(rawAsString.contains("secret plans"))
    }

    @Test
    fun isEncryptedStream_detectsHeaderAndResetsBufferedStream() {
        val encrypted = encryptBytes("hello".toByteArray())
        val bufferedEnc = BufferedInputStream(ByteArrayInputStream(encrypted))
        assertTrue(BackupCrypto.isEncryptedStream(bufferedEnc))
        val firstByte = bufferedEnc.read()
        assertEquals('V'.code, firstByte)

        val zipBytes = createSimpleZip("note.txt" to "plain content")
        val bufferedZip = BufferedInputStream(ByteArrayInputStream(zipBytes))
        assertFalse(BackupCrypto.isEncryptedStream(bufferedZip))
        assertEquals('P'.code, bufferedZip.read())

        assertFalse(BackupCrypto.isEncryptedStream(ByteArrayInputStream(ByteArray(0))))
        assertFalse(BackupCrypto.isEncryptedStream(ByteArrayInputStream("short".toByteArray())))
    }

    @Test
    fun isEncryptedFile_detectsFileHeader() {
        val encFile = tempFolder.newFile("backup.vjbackup.enc")
        encFile.writeBytes(encryptBytes("journal data".toByteArray()))
        assertTrue(BackupCrypto.isEncryptedFile(encFile))

        val renamedFile = tempFolder.newFile("renamed.bin")
        renamedFile.writeBytes(encFile.readBytes())
        assertTrue(BackupCrypto.isEncryptedFile(renamedFile))

        val zipFile = tempFolder.newFile("backup.vjbackup.zip")
        zipFile.writeBytes(createSimpleZip("entries.json" to "[]"))
        assertFalse(BackupCrypto.isEncryptedFile(zipFile))
    }

    @Test
    fun wrongPassphrase_failsImmediatelyWithTypedException() {
        val encrypted = encryptBytes("sensitive notes".toByteArray(), passphrase = "right-password-123")
        assertThrows(BackupWrongPasswordException::class.java) {
            decryptBytes(encrypted, passphrase = "wrong-password-456")
        }
    }

    @Test
    fun tamperedHeaderSaltOrNonce_failsAuthentication() {
        val encrypted = encryptBytes("some journal data".toByteArray())
        // Flip a byte inside salt (offset 22)
        val tamperedSalt = encrypted.copyOf()
        tamperedSalt[22] = (tamperedSalt[22].toInt() xor 0xFF).toByte()
        assertThrows(BackupWrongPasswordException::class.java) {
            decryptBytes(tamperedSalt)
        }

        // Flip a byte inside nonce prefix (offset 38)
        val tamperedNonce = encrypted.copyOf()
        tamperedNonce[38] = (tamperedNonce[38].toInt() xor 0x01).toByte()
        assertThrows(BackupWrongPasswordException::class.java) {
            decryptBytes(tamperedNonce)
        }
    }

    @Test
    fun tamperedCiphertextInFinalChunk_failsAuthentication() {
        val payload = ByteArray(testChunkSize * 2 + 50) { it.toByte() }
        val encrypted = encryptBytes(payload)
        encrypted[encrypted.size - 5] = (encrypted[encrypted.size - 5].toInt() xor 0x0F).toByte()

        assertThrows(BackupWrongPasswordException::class.java) {
            decryptBytes(encrypted)
        }
    }

    @Test
    fun swappedChunks_failsAuthentication() {
        val payload = ByteArray(testChunkSize * 2 + 10) { (it % 251).toByte() }
        val encrypted = encryptBytes(payload)

        // Header is 44 bytes; each intermediate chunk is: 1(flag) + 4(len) + chunkSize + 16(tag)
        val chunk0Start = 44
        val chunk0Len = 1 + 4 + testChunkSize + BackupCrypto.GCM_TAG_BYTES
        val chunk1Start = chunk0Start + chunk0Len

        val swapped = encrypted.copyOf()
        // Swap ciphertext bytes between chunk 0 and chunk 1 (keeping flags/lengths intact)
        System.arraycopy(encrypted, chunk1Start + 5, swapped, chunk0Start + 5, testChunkSize + BackupCrypto.GCM_TAG_BYTES)
        System.arraycopy(encrypted, chunk0Start + 5, swapped, chunk1Start + 5, testChunkSize + BackupCrypto.GCM_TAG_BYTES)

        assertThrows(BackupWrongPasswordException::class.java) {
            decryptBytes(swapped)
        }
    }

    @Test
    fun truncatedStream_withoutFinalChunk_throwsFormatException() {
        val payload = ByteArray(testChunkSize * 2) { it.toByte() }
        val encrypted = encryptBytes(payload)
        // Truncate before the final chunk completes
        val truncated = encrypted.copyOfRange(0, 44 + 1 + 4 + testChunkSize + BackupCrypto.GCM_TAG_BYTES)

        assertThrows(BackupEncryptionFormatException::class.java) {
            decryptBytes(truncated)
        }
    }

    @Test
    fun trailingGarbageAfterFinalChunk_throwsFormatException() {
        val encrypted = encryptBytes("valid payload".toByteArray())
        val withGarbage = encrypted + byteArrayOf(0x00, 0x01, 0x02)

        assertThrows(BackupEncryptionFormatException::class.java) {
            decryptBytes(withGarbage)
        }
    }

    @Test
    fun unfinishedExportStream_doesNotWriteFinalMarker() {
        val out = ByteArrayOutputStream()
        val enc = BackupCrypto.EncryptingOutputStream(
            target = out,
            passphrase = "test-password-123".toCharArray(),
            iterations = testIterations,
            chunkSize = testChunkSize
        )
        enc.write("partial data".toByteArray())
        enc.close() // Intentionally did NOT call finish()

        assertThrows(BackupEncryptionFormatException::class.java) {
            decryptBytes(out.toByteArray(), passphrase = "test-password-123")
        }
    }

    @Test
    fun craftedHeaderWithExcessiveIterationsOrChunkSize_isRejected() {
        val header = ByteBuffer.allocate(44)
        header.put(BackupCrypto.MAGIC_BYTES)
        header.put(BackupCrypto.ENVELOPE_VERSION.toByte())
        header.put(BackupCrypto.KDF_PBKDF2_HMAC_SHA256.toByte())
        header.putInt(99_999_999) // absurd iterations
        header.put(16.toByte())
        header.put(8.toByte())
        header.putInt(65_536)
        header.put(ByteArray(24))

        assertThrows(BackupEncryptionFormatException::class.java) {
            decryptBytes(header.array())
        }
    }

    @Test
    fun endToEndZip_encryptDecryptUnpackAndDrainVerify() {
        val zipBytes = createSimpleZip(
            "manifest.json" to """{"format_name":"dev.voicejournal.backup","format_version":1}""",
            "entries.json" to """[{"title":"Encrypted note"}]""",
            "media/sample.bin" to "A".repeat(testChunkSize * 2)
        )
        val encrypted = encryptBytes(zipBytes, passphrase = "zip-test-password")

        val mockContext = mockk<Context> {
            every { cacheDir } returns tempFolder.newFolder("unpack_cache")
        }
        val unpacker = BackupUnpacker(mockContext)
        val dec = BackupCrypto.DecryptingInputStream(
            source = ByteArrayInputStream(encrypted),
            passphrase = "zip-test-password".toCharArray()
        )
        val stagingDir = unpacker.unpack(BackupCrypto.NonClosingInputStream(dec))
        dec.drainAndVerify(10 * 1024 * 1024L)
        dec.close()

        assertTrue(File(stagingDir, "manifest.json").exists())
        assertTrue(File(stagingDir, "entries.json").readText().contains("Encrypted note"))
        assertEquals(testChunkSize * 2, File(stagingDir, "media/sample.bin").length().toInt())
        unpacker.cleanup(stagingDir)
    }

    @Test
    fun wipeHelpers_zeroOutArrays() {
        val chars = "secret".toCharArray()
        val bytes = byteArrayOf(1, 2, 3, 4)
        BackupCrypto.wipeCharArray(chars)
        BackupCrypto.wipeByteArray(bytes)
        assertTrue(chars.all { it == '\u0000' })
        assertTrue(bytes.all { it == 0.toByte() })
    }

    @Test
    fun emptyIntermediateChunk_isRejected() {
        val pass = "test-password-123".toCharArray()
        val salt = ByteArray(BackupCrypto.SALT_LENGTH) { it.toByte() }
        val noncePrefix = ByteArray(BackupCrypto.NONCE_PREFIX_LENGTH) { (it + 1).toByte() }
        val keyBytes = BackupCrypto.deriveKey(pass, salt, testIterations)
        val header = ByteBuffer.allocate(44).apply {
            put(BackupCrypto.MAGIC_BYTES)
            put(BackupCrypto.ENVELOPE_VERSION.toByte())
            put(BackupCrypto.KDF_PBKDF2_HMAC_SHA256.toByte())
            putInt(testIterations)
            put(salt.size.toByte())
            put(noncePrefix.size.toByte())
            putInt(testChunkSize)
            put(salt)
            put(noncePrefix)
        }.array()

        val nonce = ByteArray(12).also { System.arraycopy(noncePrefix, 0, it, 0, 8) }
        val aad = header + byteArrayOf(0, 0, 0, 0, 0x00) // chunkIndex=0, isFinal=0x00
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
            javax.crypto.spec.GCMParameterSpec(128, nonce)
        )
        cipher.updateAAD(aad)
        val emptyChunkCiphertext = cipher.doFinal(ByteArray(0))

        val crafted = ByteArrayOutputStream().apply {
            write(header)
            write(0x00) // FLAG_INTERMEDIATE with empty plaintext
            write(ByteBuffer.allocate(4).putInt(emptyChunkCiphertext.size).array())
            write(emptyChunkCiphertext)
        }.toByteArray()

        assertThrows(BackupEncryptionFormatException::class.java) {
            decryptBytes(crafted, passphrase = "test-password-123")
        }
    }

    private fun createSimpleZip(vararg entries: Pair<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
