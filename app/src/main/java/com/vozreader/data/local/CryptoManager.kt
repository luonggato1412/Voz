package com.vozreader.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Result of attempting to decrypt a persisted payload.
 * [Corrupted] signals callers (e.g. PersistentCookieJar) to wipe corrupted storage cleanly.
 */
sealed interface DecryptResult {
    data class Success(val plainText: String) : DecryptResult
    data object Corrupted : DecryptResult
}

interface CryptoManager {
    fun encrypt(plainText: String): String?
    fun decrypt(payload: String): DecryptResult
    fun resetKey()
}

/**
 * Encrypts sensitive local session payloads (cookies) using an AES-256-GCM key stored in
 * Android Keystore. Replaces deprecated EncryptedSharedPreferences.
 *
 * Handles Keystore invalidation and decryption errors (including [AEADBadTagException] and
 * [GeneralSecurityException]) cleanly so callers can purge corrupted cookies instead of crashing.
 */
@Singleton
class AndroidKeystoreCryptoManager @Inject constructor() : CryptoManager {

    override fun encrypt(plainText: String): String? {
        return try {
            encryptInternal(plainText, getOrCreateSecretKey())
        } catch (_: GeneralSecurityException) {
            // Key may have been invalidated by OS/lockscreen/restore; recreate key once and retry.
            resetKey()
            try {
                encryptInternal(plainText, getOrCreateSecretKey())
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IOException) {
                null
            }
        } catch (_: IOException) {
            null
        }
    }

    override fun decrypt(payload: String): DecryptResult {
        val parts = payload.split(DELIMITER)
        if (parts.size != 3 || parts[0] != PAYLOAD_VERSION) {
            return DecryptResult.Corrupted
        }

        return try {
            val iv = Base64.getDecoder().decode(parts[1])
            val cipherBytes = Base64.getDecoder().decode(parts[2])
            if (iv.size != GCM_IV_LENGTH_BYTES || cipherBytes.isEmpty()) {
                return DecryptResult.Corrupted
            }

            val secretKey = getExistingSecretKey() ?: return DecryptResult.Corrupted
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            DecryptResult.Success(String(plainBytes, Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            DecryptResult.Corrupted
        } catch (_: GeneralSecurityException) {
            DecryptResult.Corrupted
        } catch (_: IllegalArgumentException) {
            DecryptResult.Corrupted
        } catch (_: IOException) {
            DecryptResult.Corrupted
        }
    }

    override fun resetKey() {
        try {
            val keyStore = loadKeyStore()
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        } catch (_: GeneralSecurityException) {
            // Ignore cleanup failure; next access will fall back cleanly.
        } catch (_: IOException) {
            // Ignore cleanup failure.
        }
    }

    private fun encryptInternal(plainText: String, secretKey: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val encodedIv = Base64.getEncoder().encodeToString(iv)
        val encodedCipher = Base64.getEncoder().encodeToString(cipherBytes)
        return "$PAYLOAD_VERSION$DELIMITER$encodedIv$DELIMITER$encodedCipher"
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = loadKeyStore()
        val entry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun loadKeyStore(): KeyStore =
        KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "vozreader_cookie_aes_gcm_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val AES_KEY_SIZE_BITS = 256
        const val GCM_IV_LENGTH_BYTES = 12
        const val GCM_TAG_LENGTH_BITS = 128
        const val PAYLOAD_VERSION = "v1"
        const val DELIMITER = ":"
    }
}
