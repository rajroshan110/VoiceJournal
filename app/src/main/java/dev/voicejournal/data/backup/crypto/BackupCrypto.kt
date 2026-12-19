package dev.voicejournal.data.backup.crypto

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Thrown when decryption fails GCM authentication — typically due to an incorrect
 * passphrase or modified ciphertext/header.
 */
class BackupWrongPasswordException(
    message: String = "Incorrect backup password or corrupted archive.",
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Thrown when an encrypted backup envelope has an invalid or unsupported header,
 * bad bounds, missing final chunk marker, or unexpected trailing bytes.
 */
class BackupEncryptionFormatException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Streaming authenticated encryption (PBKDF2WithHmacSHA256 + chunked AES-256-GCM)
 * for VoiceJournal `.vjbackup.enc` backup archives.
 *
 * Wire format (`VJBKENC1`, big-endian):
 * - Header (44 bytes, included in every chunk's AAD):
 *   - 0..7   : Magic ASCII "VJBKENC1"
 *   - 8      : Envelope version (0x01)
 *   - 9      : KDF ID (0x01 = PBKDF2WithHmacSHA256)
 *   - 10..13 : KDF iterations (uint32)
 *   - 14     : Salt length in bytes (uint8, default 16)
 *   - 15     : Nonce prefix length in bytes (uint8, fixed 8; full nonce = 8B prefix || 4B chunkIndex)
 *   - 16..19 : Plaintext chunk size in bytes (uint32, default 65_536)
 *   - 20..35 : Random salt (16 bytes)
 *   - 36..43 : Random nonce prefix (8 bytes)
 * - Sequential chunks (`chunkIndex = 0, 1, 2, ...`):
 *   - 1 byte : `isFinal` flag (0x00 intermediate, 0x01 final)
 *   - 4 bytes: `ciphertextLen` (uint32, includes 16-byte GCM tag)
 *   - N bytes: AES-256-GCM ciphertext + tag
 */
object BackupCrypto {

    const val MAGIC_STRING = "VJBKENC1"
    val MAGIC_BYTES: ByteArray = MAGIC_STRING.toByteArray(StandardCharsets.US_ASCII)

    const val ENVELOPE_VERSION: Int = 1
    const val KDF_PBKDF2_HMAC_SHA256: Int = 1
    const val DEFAULT_ITERATIONS: Int = 210_000
    const val SALT_LENGTH: Int = 16
    const val NONCE_PREFIX_LENGTH: Int = 8
    const val GCM_NONCE_LENGTH: Int = 12
    const val GCM_TAG_BITS: Int = 128
    const val GCM_TAG_BYTES: Int = 16
    const val DEFAULT_CHUNK_SIZE: Int = 65_536
    const val FILE_EXTENSION: String = ".vjbackup.enc"

    private const val FIXED_PREFIX_BYTES = 20 // magic(8) + ver(1) + kdf(1) + iter(4) + saltLen(1) + nonceLen(1) + chunkSize(4)
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val MIN_SALT_LENGTH = 16
    private const val MAX_SALT_LENGTH = 64
    private const val MIN_CHUNK_SIZE = 1_024
    private const val MAX_CHUNK_SIZE = 4 * 1024 * 1024 // 4 MiB

    private const val FLAG_INTERMEDIATE: Int = 0x00
    private const val FLAG_FINAL: Int = 0x01

    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_BITS = 256

    private val secureRandom = SecureRandom()

    fun wipeCharArray(chars: CharArray?) {
        chars?.fill('\u0000')
    }

    fun wipeByteArray(bytes: ByteArray?) {
        bytes?.fill(0)
    }

    /**
     * Checks whether [inputStream] starts with [MAGIC_BYTES].
     * If [inputStream] supports mark/reset (e.g. [BufferedInputStream]), resets position back to start.
     */
    fun isEncryptedStream(inputStream: InputStream): Boolean {
        val canReset = inputStream.markSupported()
        if (canReset) {
            inputStream.mark(MAGIC_BYTES.size)
        }
        val header = ByteArray(MAGIC_BYTES.size)
        var totalRead = 0
        while (totalRead < header.size) {
            val read = inputStream.read(header, totalRead, header.size - totalRead)
            if (read == -1) break
            totalRead += read
        }
        if (canReset) {
            inputStream.reset()
        }
        if (totalRead != MAGIC_BYTES.size) return false
        return header.contentEquals(MAGIC_BYTES)
    }

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        return try {
            file.inputStream().use { isEncryptedStream(it) }
        } catch (_: Exception) {
            false
        }
    }

    fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun buildHeader(
        iterations: Int,
        salt: ByteArray,
        noncePrefix: ByteArray,
        chunkSize: Int
    ): ByteArray {
        val buf = ByteBuffer.allocate(FIXED_PREFIX_BYTES + salt.size + noncePrefix.size)
        buf.put(MAGIC_BYTES)
        buf.put(ENVELOPE_VERSION.toByte())
        buf.put(KDF_PBKDF2_HMAC_SHA256.toByte())
        buf.putInt(iterations)
        buf.put(salt.size.toByte())
        buf.put(noncePrefix.size.toByte())
        buf.putInt(chunkSize)
        buf.put(salt)
        buf.put(noncePrefix)
        return buf.array()
    }

    private fun buildNonce(noncePrefix: ByteArray, chunkIndex: Int): ByteArray {
        val nonce = ByteArray(GCM_NONCE_LENGTH)
        System.arraycopy(noncePrefix, 0, nonce, 0, NONCE_PREFIX_LENGTH)
        nonce[8] = ((chunkIndex ushr 24) and 0xFF).toByte()
        nonce[9] = ((chunkIndex ushr 16) and 0xFF).toByte()
        nonce[10] = ((chunkIndex ushr 8) and 0xFF).toByte()
        nonce[11] = (chunkIndex and 0xFF).toByte()
        return nonce
    }

    private fun buildAad(headerBytes: ByteArray, chunkIndex: Int, isFinal: Int): ByteArray {
        val aad = ByteArray(headerBytes.size + 5)
        System.arraycopy(headerBytes, 0, aad, 0, headerBytes.size)
        val offset = headerBytes.size
        aad[offset] = ((chunkIndex ushr 24) and 0xFF).toByte()
        aad[offset + 1] = ((chunkIndex ushr 16) and 0xFF).toByte()
        aad[offset + 2] = ((chunkIndex ushr 8) and 0xFF).toByte()
        aad[offset + 3] = (chunkIndex and 0xFF).toByte()
        aad[offset + 4] = isFinal.toByte()
        return aad
    }

    /**
     * Streaming encrypting [OutputStream].
     *
     * Callers MUST invoke [finish] explicitly after all plaintext bytes have been written
     * (only on normal completion). [close] intentionally does NOT emit a final chunk marker
     * so that aborted/failed exports can never produce a truncated stream with a valid EOF tag.
     */
    class EncryptingOutputStream(
        private val target: OutputStream,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        private val chunkSize: Int = DEFAULT_CHUNK_SIZE
    ) : OutputStream() {

        private val dataOut = DataOutputStream(target)
        private val keyBytes: ByteArray
        private val secretKey: SecretKeySpec
        private val salt: ByteArray = ByteArray(SALT_LENGTH).also(secureRandom::nextBytes)
        private val noncePrefix: ByteArray = ByteArray(NONCE_PREFIX_LENGTH).also(secureRandom::nextBytes)
        private val headerBytes: ByteArray
        private val buffer: ByteArray
        private var bufferPos: Int = 0
        private var chunkIndex: Int = 0
        private var finished: Boolean = false
        private var closed: Boolean = false

        init {
            require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
                "KDF iterations out of safe bounds: $iterations"
            }
            require(chunkSize in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
                "Chunk size out of safe bounds: $chunkSize"
            }
            val passphraseCopy = passphrase.copyOf()
            keyBytes = try {
                deriveKey(passphraseCopy, salt, iterations)
            } finally {
                wipeCharArray(passphraseCopy)
            }
            secretKey = SecretKeySpec(keyBytes, "AES")
            headerBytes = buildHeader(iterations, salt, noncePrefix, chunkSize)
            buffer = ByteArray(chunkSize)
            dataOut.write(headerBytes)
        }

        override fun write(b: Int) {
            checkOpen()
            buffer[bufferPos++] = b.toByte()
            if (bufferPos == chunkSize) {
                emitChunk(FLAG_INTERMEDIATE)
            }
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            checkOpen()
            if (len < 0 || off < 0 || off + len > b.size) {
                throw IndexOutOfBoundsException("Invalid offset/length for write")
            }
            var offset = off
            var remaining = len
            while (remaining > 0) {
                val space = chunkSize - bufferPos
                val toCopy = minOf(space, remaining)
                System.arraycopy(b, offset, buffer, bufferPos, toCopy)
                bufferPos += toCopy
                offset += toCopy
                remaining -= toCopy
                if (bufferPos == chunkSize) {
                    emitChunk(FLAG_INTERMEDIATE)
                }
            }
        }

        /**
         * Emits the final authenticated chunk (even if 0 plaintext bytes remain),
         * flushes the underlying stream, and wipes sensitive material.
         */
        fun finish() {
            if (finished) return
            check(!closed) { "EncryptingOutputStream already closed" }
            emitChunk(FLAG_FINAL)
            finished = true
            dataOut.flush()
            wipeSensitiveState()
        }

        override fun flush() {
            if (!closed) {
                dataOut.flush()
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                wipeSensitiveState()
            } finally {
                target.close()
            }
        }

        private fun checkOpen() {
            check(!finished && !closed) { "EncryptingOutputStream is already finished or closed" }
        }

        private fun emitChunk(isFinal: Int) {
            if (chunkIndex == Int.MAX_VALUE) {
                throw IOException("Backup exceeds maximum chunk count")
            }
            val nonce = buildNonce(noncePrefix, chunkIndex)
            val aad = buildAad(headerBytes, chunkIndex, isFinal)

            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, nonce))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(buffer, 0, bufferPos)

            dataOut.writeByte(isFinal)
            dataOut.writeInt(ciphertext.size)
            dataOut.write(ciphertext)

            wipeByteArray(nonce)
            bufferPos = 0
            chunkIndex++
        }

        private fun wipeSensitiveState() {
            wipeByteArray(keyBytes)
            wipeByteArray(buffer)
        }
    }

    /**
     * Streaming decrypting [InputStream] that validates the header, chunk ordering,
     * GCM authentication tags, `isFinal` flag, and absence of trailing garbage bytes.
     */
    class DecryptingInputStream(
        private val source: InputStream,
        passphrase: CharArray
    ) : InputStream() {

        private val dataIn = DataInputStream(source)
        private val headerBytes: ByteArray
        private val chunkSize: Int
        private val noncePrefix: ByteArray
        private val keyBytes: ByteArray
        private val secretKey: SecretKeySpec

        private var chunkPlaintext: ByteArray = ByteArray(0)
        private var chunkPos: Int = 0
        private var chunkIndex: Int = 0
        private var reachedFinal: Boolean = false
        private var verifiedEof: Boolean = false
        private var closed: Boolean = false

        init {
            val prefix = ByteArray(FIXED_PREFIX_BYTES)
            readFullyOrThrow(prefix, "Encrypted backup header is truncated.")

            val buf = ByteBuffer.wrap(prefix)
            val magic = ByteArray(MAGIC_BYTES.size)
            buf.get(magic)
            if (!magic.contentEquals(MAGIC_BYTES)) {
                throw BackupEncryptionFormatException("File is not a valid encrypted VoiceJournal backup.")
            }

            val version = buf.get().toInt() and 0xFF
            if (version != ENVELOPE_VERSION) {
                throw BackupEncryptionFormatException("Unsupported encrypted backup version: $version.")
            }

            val kdfId = buf.get().toInt() and 0xFF
            if (kdfId != KDF_PBKDF2_HMAC_SHA256) {
                throw BackupEncryptionFormatException("Unsupported key derivation algorithm: $kdfId.")
            }

            val iterations = buf.int
            if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
                throw BackupEncryptionFormatException("Invalid key derivation iteration count.")
            }

            val saltLen = buf.get().toInt() and 0xFF
            if (saltLen !in MIN_SALT_LENGTH..MAX_SALT_LENGTH) {
                throw BackupEncryptionFormatException("Invalid salt length in backup header.")
            }

            val nonceLen = buf.get().toInt() and 0xFF
            if (nonceLen != NONCE_PREFIX_LENGTH) {
                throw BackupEncryptionFormatException("Invalid nonce prefix length in backup header.")
            }

            chunkSize = buf.int
            if (chunkSize !in MIN_CHUNK_SIZE..MAX_CHUNK_SIZE) {
                throw BackupEncryptionFormatException("Invalid chunk size in backup header.")
            }

            val salt = ByteArray(saltLen)
            readFullyOrThrow(salt, "Encrypted backup salt is truncated.")

            noncePrefix = ByteArray(nonceLen)
            readFullyOrThrow(noncePrefix, "Encrypted backup nonce prefix is truncated.")

            headerBytes = ByteArray(FIXED_PREFIX_BYTES + saltLen + nonceLen)
            System.arraycopy(prefix, 0, headerBytes, 0, FIXED_PREFIX_BYTES)
            System.arraycopy(salt, 0, headerBytes, FIXED_PREFIX_BYTES, saltLen)
            System.arraycopy(noncePrefix, 0, headerBytes, FIXED_PREFIX_BYTES + saltLen, nonceLen)

            val passphraseCopy = passphrase.copyOf()
            keyBytes = try {
                deriveKey(passphraseCopy, salt, iterations)
            } finally {
                wipeCharArray(passphraseCopy)
            }
            secretKey = SecretKeySpec(keyBytes, "AES")

            // Immediately decrypt and verify chunk 0 so wrong passphrases fail fast
            // before any staging files are created on disk.
            try {
                readNextChunk()
            } catch (e: Throwable) {
                wipeSensitiveState()
                throw e
            }
        }

        override fun read(): Int {
            check(!closed) { "DecryptingInputStream is closed" }
            while (chunkPos >= chunkPlaintext.size) {
                if (reachedFinal) {
                    verifyTrailingEof()
                    return -1
                }
                readNextChunk()
            }
            return chunkPlaintext[chunkPos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            check(!closed) { "DecryptingInputStream is closed" }
            if (len == 0) return 0
            if (len < 0 || off < 0 || off + len > b.size) {
                throw IndexOutOfBoundsException("Invalid offset/length for read")
            }
            var totalRead = 0
            while (totalRead < len) {
                while (chunkPos >= chunkPlaintext.size) {
                    if (reachedFinal) {
                        verifyTrailingEof()
                        return if (totalRead == 0) -1 else totalRead
                    }
                    readNextChunk()
                }
                val available = chunkPlaintext.size - chunkPos
                val toCopy = minOf(available, len - totalRead)
                System.arraycopy(chunkPlaintext, chunkPos, b, off + totalRead, toCopy)
                chunkPos += toCopy
                totalRead += toCopy
            }
            return totalRead
        }

        /**
         * Reads and discards any remaining plaintext bytes (such as the ZIP central directory
         * that [java.util.zip.ZipInputStream] stops before) so that the final chunk's GCM tag,
         * `isFinal` marker, and absence of trailing bytes are fully authenticated.
         */
        fun drainAndVerify(maxBytes: Long) {
            val scratch = ByteArray(8192)
            var drained = 0L
            while (true) {
                val read = read(scratch, 0, scratch.size)
                if (read == -1) break
                drained += read
                if (drained > maxBytes) {
                    throw BackupEncryptionFormatException("Encrypted backup trailing data exceeds safety limit.")
                }
            }
            wipeByteArray(scratch)
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                wipeSensitiveState()
            } finally {
                source.close()
            }
        }

        private fun wipeSensitiveState() {
            wipeByteArray(keyBytes)
            wipeByteArray(chunkPlaintext)
        }

        private fun readNextChunk() {
            if (chunkIndex == Int.MAX_VALUE) {
                throw BackupEncryptionFormatException("Encrypted backup exceeds maximum chunk count.")
            }
            val flagByte = source.read()
            if (flagByte == -1) {
                throw BackupEncryptionFormatException("Encrypted backup is truncated (missing final chunk).")
            }
            if (flagByte != FLAG_INTERMEDIATE && flagByte != FLAG_FINAL) {
                throw BackupEncryptionFormatException("Invalid chunk marker in encrypted backup.")
            }

            val ciphertextLen = try {
                dataIn.readInt()
            } catch (e: EOFException) {
                throw BackupEncryptionFormatException("Encrypted backup is truncated (missing chunk length).", e)
            }

            val maxCiphertextLen = chunkSize + GCM_TAG_BYTES
            if (ciphertextLen < GCM_TAG_BYTES || ciphertextLen > maxCiphertextLen) {
                throw BackupEncryptionFormatException("Invalid chunk length in encrypted backup: $ciphertextLen.")
            }

            val ciphertext = ByteArray(ciphertextLen)
            readFullyOrThrow(ciphertext, "Encrypted backup chunk data is truncated.")

            val nonce = buildNonce(noncePrefix, chunkIndex)
            val aad = buildAad(headerBytes, chunkIndex, flagByte)

            val plaintext = try {
                val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, nonce))
                cipher.updateAAD(aad)
                cipher.doFinal(ciphertext)
            } catch (e: AEADBadTagException) {
                throw BackupWrongPasswordException(
                    message = if (chunkIndex == 0) {
                        "Incorrect backup password or modified backup header."
                    } else {
                        "Encrypted backup integrity check failed (chunk $chunkIndex)."
                    },
                    cause = e
                )
            } finally {
                wipeByteArray(nonce)
                wipeByteArray(ciphertext)
            }

            if (flagByte == FLAG_INTERMEDIATE && plaintext.isEmpty()) {
                wipeByteArray(plaintext)
                throw BackupEncryptionFormatException("Invalid empty intermediate chunk in encrypted backup.")
            }

            wipeByteArray(chunkPlaintext)
            chunkPlaintext = plaintext
            chunkPos = 0
            chunkIndex++
            if (flagByte == FLAG_FINAL) {
                reachedFinal = true
            }
        }

        private fun verifyTrailingEof() {
            if (verifiedEof) return
            val extra = source.read()
            if (extra != -1) {
                throw BackupEncryptionFormatException("Encrypted backup contains unexpected trailing data.")
            }
            verifiedEof = true
        }

        private fun readFullyOrThrow(dest: ByteArray, message: String) {
            try {
                dataIn.readFully(dest)
            } catch (e: EOFException) {
                throw BackupEncryptionFormatException(message, e)
            }
        }
    }

    /**
     * Wraps an [InputStream] so that callers (such as [java.util.zip.ZipInputStream])
     * closing the wrapper will not prematurely close the underlying stream.
     */
    class NonClosingInputStream(private val delegate: InputStream) : InputStream() {
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun available(): Int = delegate.available()
        override fun close() {
            // Intentionally do not close delegate
        }
    }

    /**
     * Wraps an [OutputStream] so that callers (such as [java.util.zip.ZipOutputStream])
     * closing the wrapper will flush without closing the underlying stream.
     */
    class NonClosingOutputStream(private val delegate: OutputStream) : OutputStream() {
        override fun write(b: Int) = delegate.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = delegate.write(b, off, len)
        override fun flush() = delegate.flush()
        override fun close() {
            delegate.flush()
        }
    }
}
