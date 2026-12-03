package com.kritarth.clarity.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Owns the non-exportable AES-256-GCM wrapping key in the Android Keystore and uses it to encrypt/decrypt small
 * secrets (the database passphrase). The key material never leaves the Keystore; it requires no user
 * authentication so background workers can open the database. StrongBox is requested first and the regular
 * hardware-backed Keystore is used only when StrongBox is unavailable on the device.
 *
 * Blob format: 12-byte IV followed by the GCM ciphertext (including the 128-bit tag).
 * Blocking calls: invoke from a background thread only.
 */
class KeystoreKeyManager(private val alias: String = DEFAULT_ALIAS) {

    /** Encrypts [plain]; the caller keeps ownership of (and should zero) [plain]. */
    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(AAD)
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected GCM IV length ${iv.size}" }
        return iv + cipher.doFinal(plain)
    }

    /**
     * Decrypts a blob produced by [encrypt]. Throws (e.g. AEADBadTagException, InvalidKeyException) when the
     * blob is corrupt or the Keystore key is gone; it never fabricates a value.
     */
    fun decrypt(blob: ByteArray): ByteArray {
        require(blob.size > IV_BYTES) { "Encrypted blob too short" }
        val key = existingKey() ?: throw IllegalStateException("Keystore key '$alias' does not exist")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES))
        cipher.updateAAD(AAD)
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    /** True when the wrapping key exists in the Keystore. */
    fun hasKey(): Boolean = existingKey() != null

    /** Removes the wrapping key; anything wrapped with it becomes unrecoverable. */
    fun deleteKey() {
        val store = keyStore()
        if (store.containsAlias(alias)) store.deleteEntry(alias)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore().getKey(alias, null) as SecretKey?

    private fun getOrCreateKey(): SecretKey {
        existingKey()?.let { return it }
        return try {
            generateKey(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generateKey(strongBox = false)
        }
    }

    private fun generateKey(strongBox: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .setUserAuthenticationRequired(false)
            .setIsStrongBoxBacked(strongBox)
            .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        const val DEFAULT_ALIAS = "clarity_db_wrap_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_BITS = 256
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private val AAD = "clarity-db-key-v1".toByteArray(Charsets.UTF_8)
    }
}
