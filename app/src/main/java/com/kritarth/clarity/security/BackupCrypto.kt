package com.kritarth.clarity.security

import com.kritarth.clarity.domain.model.BackupError
import com.kritarth.clarity.domain.model.BackupException
import com.kritarth.clarity.domain.model.BackupFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based encryption of the backup file (format in [BackupFormat]). JCA only, no native code:
 * PBKDF2-HMAC-SHA256 ([iterations] rounds, random 16-byte salt) derives a 256-bit key for AES-256-GCM with a random
 * 12-byte nonce. Salt and nonce are drawn fresh for every [encrypt] call, so a (key, nonce) pair is never reused.
 * The 39-byte header (magic, version, KDF id, iterations, salt, nonce) is the GCM additional authenticated data:
 * changing any header byte makes decryption fail.
 *
 * Key derivation is CPU heavy and runs on [Dispatchers.Default]. The password array and the derived key bytes are
 * overwritten with zeros as soon as they are no longer needed (the caller's array is cleared even on failure).
 *
 * A wrong password and a modified file are deliberately indistinguishable: both end in
 * [BackupError.WRONG_PASSWORD_OR_CORRUPT].
 *
 * @param iterations used when writing; must be inside [BackupFormat.MIN_ITERATIONS]..[BackupFormat.MAX_ITERATIONS].
 *   Reading uses the value stored in the file.
 */
class BackupCrypto(
    private val iterations: Int = BackupFormat.DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {

    init {
        require(iterations in BackupFormat.MIN_ITERATIONS..BackupFormat.MAX_ITERATIONS) {
            "iterations out of range: $iterations"
        }
    }

    /** Returns header + ciphertext + GCM tag for [plain]. Clears [password]. */
    suspend fun encrypt(plain: ByteArray, password: CharArray): ByteArray = withContext(Dispatchers.Default) {
        try {
            val salt = ByteArray(BackupFormat.SALT_BYTES).also(random::nextBytes)
            val nonce = ByteArray(BackupFormat.NONCE_BYTES).also(random::nextBytes)
            val header = buildHeader(iterations, salt, nonce)
            val key = deriveKey(password, salt, iterations)
            try {
                val cipher = Cipher.getInstance(BackupFormat.CIPHER_TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(BackupFormat.TAG_BITS, nonce))
                cipher.updateAAD(header)
                header + cipher.doFinal(plain)
            } finally {
                key.fill(0)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    /**
     * Validates the header, derives the key and authenticates + decrypts the payload. Clears [password].
     * @throws BackupException NOT_A_BACKUP, UNSUPPORTED_VERSION, TRUNCATED_OR_MALFORMED or WRONG_PASSWORD_OR_CORRUPT.
     */
    suspend fun decrypt(file: ByteArray, password: CharArray): ByteArray = withContext(Dispatchers.Default) {
        try {
            val header = parseHeader(file)
            val key = deriveKey(password, header.salt, header.iterations)
            try {
                val cipher = Cipher.getInstance(BackupFormat.CIPHER_TRANSFORMATION)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(key, "AES"),
                    GCMParameterSpec(BackupFormat.TAG_BITS, header.nonce),
                )
                cipher.updateAAD(file, 0, BackupFormat.HEADER_BYTES)
                cipher.doFinal(file, BackupFormat.HEADER_BYTES, file.size - BackupFormat.HEADER_BYTES)
            } catch (e: AEADBadTagException) {
                throw BackupException(BackupError.WRONG_PASSWORD_OR_CORRUPT, "Wrong password or the file was modified", e)
            } catch (e: GeneralSecurityException) {
                throw BackupException(BackupError.WRONG_PASSWORD_OR_CORRUPT, "Wrong password or the file was modified", e)
            } finally {
                key.fill(0)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    /** Header fields of a file, after checking magic, version, KDF and iteration range. */
    class Header(val iterations: Int, val salt: ByteArray, val nonce: ByteArray)

    /** @throws BackupException when the file is not a supported backup (no password needed). */
    fun parseHeader(file: ByteArray): Header {
        val magic = BackupFormat.MAGIC
        if (file.size < magic.size || !file.copyOfRange(0, magic.size).contentEquals(magic)) {
            throw BackupException(BackupError.NOT_A_BACKUP, "This file is not a Clarity backup")
        }
        if (file.size < BackupFormat.HEADER_BYTES + TAG_BYTES) {
            throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, "The backup file is incomplete")
        }
        val buffer = ByteBuffer.wrap(file, magic.size, BackupFormat.HEADER_BYTES - magic.size)
        val version = buffer.short.toInt() and 0xFFFF
        val kdf = buffer.get().toInt() and 0xFF
        val rounds = buffer.int // unsigned in the format; anything above Int.MAX_VALUE is out of range anyway
        if (version != BackupFormat.VERSION || kdf != BackupFormat.KDF_PBKDF2_HMAC_SHA256 ||
            rounds !in BackupFormat.MIN_ITERATIONS..BackupFormat.MAX_ITERATIONS
        ) {
            throw BackupException(BackupError.UNSUPPORTED_VERSION, "This backup uses an unsupported format")
        }
        val salt = ByteArray(BackupFormat.SALT_BYTES).also { buffer.get(it) }
        val nonce = ByteArray(BackupFormat.NONCE_BYTES).also { buffer.get(it) }
        return Header(rounds, salt, nonce)
    }

    private fun buildHeader(rounds: Int, salt: ByteArray, nonce: ByteArray): ByteArray {
        val buffer = ByteBuffer.allocate(BackupFormat.HEADER_BYTES)
        buffer.put(BackupFormat.MAGIC)
        buffer.putShort(BackupFormat.VERSION.toShort())
        buffer.put(BackupFormat.KDF_PBKDF2_HMAC_SHA256.toByte())
        buffer.putInt(rounds)
        buffer.put(salt)
        buffer.put(nonce)
        return buffer.array()
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, rounds, BackupFormat.KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(BackupFormat.KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val TAG_BYTES = BackupFormat.TAG_BITS / 8
    }
}
