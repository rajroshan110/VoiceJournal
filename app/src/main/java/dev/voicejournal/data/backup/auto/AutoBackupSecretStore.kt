package dev.voicejournal.data.backup.auto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import dev.voicejournal.data.backup.crypto.BackupCrypto
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

class AutoBackupKeyInvalidatedException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Stores the user-supplied backup passphrase locally for unattended background exports,
 * protected by its own Android Keystore AES-256-GCM key (`voicejournal_auto_backup_key`).
 *
 * This key is strictly isolated from the App Lock PIN key so failures never affect App Lock.
 * The exported `.vjbackup.enc` archive itself is encrypted directly with the user's passphrase
 * and remains fully portable across devices and factory resets.
 */
@Singleton
class AutoBackupSecretStore @Inject constructor() {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "voicejournal_auto_backup_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val TAG_BITS = 128
    }

    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    }

    fun deleteKey() {
        try {
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
                Log.i("AutoBackup", "Auto-backup keystore key deleted")
            }
        } catch (e: Exception) {
            Log.e("AutoBackup", "Failed to delete auto-backup keystore key", e)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        return if (keyStore.containsAlias(KEY_ALIAS)) {
            val entry = keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry
            entry.secretKey
        } else {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
    }

    fun encrypt(passphrase: CharArray): String {
        val byteBuffer = StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(passphrase))
        val plainBytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(plainBytes)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainBytes)
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } finally {
            BackupCrypto.wipeByteArray(plainBytes)
            if (byteBuffer.hasArray()) {
                BackupCrypto.wipeByteArray(byteBuffer.array())
            }
        }
    }

    fun decrypt(encryptedBase64: String): CharArray {
        if (encryptedBase64.isBlank()) {
            throw AutoBackupKeyInvalidatedException("Empty encrypted passphrase payload")
        }
        var plainBytes: ByteArray? = null
        return try {
            val combined = Base64.decode(encryptedBase64, Base64.DEFAULT)
            if (combined.size <= IV_LENGTH) {
                deleteKey()
                throw AutoBackupKeyInvalidatedException("Corrupted encrypted passphrase payload")
            }
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val cipherText = combined.copyOfRange(IV_LENGTH, combined.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            plainBytes = cipher.doFinal(cipherText)

            val charBuffer = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(plainBytes))
            val result = CharArray(charBuffer.remaining())
            charBuffer.get(result)
            if (charBuffer.hasArray()) {
                BackupCrypto.wipeCharArray(charBuffer.array())
            }
            result
        } catch (e: AutoBackupKeyInvalidatedException) {
            throw e
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKey()
            throw AutoBackupKeyInvalidatedException("Auto-backup key permanently invalidated", e)
        } catch (e: UnrecoverableKeyException) {
            deleteKey()
            throw AutoBackupKeyInvalidatedException("Auto-backup key unrecoverable", e)
        } catch (e: InvalidKeyException) {
            deleteKey()
            throw AutoBackupKeyInvalidatedException("Auto-backup key invalid", e)
        } catch (e: GeneralSecurityException) {
            deleteKey()
            throw AutoBackupKeyInvalidatedException("Auto-backup decryption failed", e)
        } catch (e: IllegalArgumentException) {
            deleteKey()
            throw AutoBackupKeyInvalidatedException("Invalid Base64 in auto-backup payload", e)
        } finally {
            BackupCrypto.wipeByteArray(plainBytes)
        }
    }
}
