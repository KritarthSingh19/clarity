package com.kritarth.clarity.security

import com.kritarth.clarity.domain.model.BackupData
import com.kritarth.clarity.domain.model.BackupError
import com.kritarth.clarity.domain.model.BackupException
import com.kritarth.clarity.domain.model.BackupFormat
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.usecase.BackupCodec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.time.LocalDate

class BackupCryptoTest {

    // The lowest accepted cost keeps the suite fast; the default is covered by a constant check below.
    private val crypto = BackupCrypto(iterations = BackupFormat.MIN_ITERATIONS)
    private val plain = "SECRET-MARKER: 42 unlocks, 5 h of screen time".toByteArray()
    private val password = "correct horse battery"

    private fun pw(value: String = password) = value.toCharArray()

    private suspend fun expectError(expected: BackupError, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected a BackupException($expected)")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    private fun tampered(file: ByteArray, edit: (ByteArray) -> Unit): ByteArray = file.copyOf().also(edit)

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean =
        (0..haystack.size - needle.size).any { start -> needle.indices.all { haystack[start + it] == needle[it] } }

    // ---- configuration ----

    @Test
    fun iterationCount_mustBeInsideTheAcceptedRange() {
        assertThrows(IllegalArgumentException::class.java) { BackupCrypto(iterations = BackupFormat.MIN_ITERATIONS - 1) }
        assertThrows(IllegalArgumentException::class.java) { BackupCrypto(iterations = BackupFormat.MAX_ITERATIONS + 1) }
        BackupCrypto(iterations = BackupFormat.MAX_ITERATIONS)
    }

    @Test
    fun defaultCost_isHighEnoughForPbkdf2Sha256() {
        assertTrue(BackupFormat.DEFAULT_ITERATIONS >= 600_000)
        assertEquals(39, BackupFormat.HEADER_BYTES)
        assertEquals("CLRB", String(BackupFormat.MAGIC))
        assertTrue(BackupFormat.MIN_PASSWORD_LENGTH >= 8)
    }

    // ---- round trip ----

    @Test
    fun encryptThenDecrypt_returnsThePlaintext() = runTest {
        val file = crypto.encrypt(plain, pw())
        assertArrayEquals(plain, crypto.decrypt(file, pw()))
    }

    @Test
    fun emptyAndLargePlaintexts_roundTrip() = runTest {
        assertArrayEquals(ByteArray(0), crypto.decrypt(crypto.encrypt(ByteArray(0), pw()), pw()))
        val big = ByteArray(1_000_000) { (it * 31).toByte() }
        assertArrayEquals(big, crypto.decrypt(crypto.encrypt(big, pw()), pw()))
    }

    @Test
    fun unicodePasswords_work_andAreCaseAndWhitespaceSensitive() = runTest {
        val file = crypto.encrypt(plain, pw("pässwörd-密码-🔐"))
        assertArrayEquals(plain, crypto.decrypt(file, pw("pässwörd-密码-🔐")))
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file, pw("Pässwörd-密码-🔐")) }
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file, pw("pässwörd-密码-🔐 ")) }
    }

    @Test
    fun theWholeBackupPipeline_roundTrips() = runTest {
        val data = BackupData(
            createdAtMs = 1_000L,
            dailyStats = listOf(DailyStats.empty(LocalDate.of(2025, 1, 1)).copy(unlockCount = 3, sessionCount = 1)),
            sessions = listOf(ScreenSession(10L, 20L)),
            unlockTimesMs = listOf(10L),
            sleepWindows = emptyList(),
            appDaily = emptyList(),
        )
        val codec = BackupCodec()
        val file = crypto.encrypt(codec.encode(data), pw())
        assertEquals(data, codec.decode(crypto.decrypt(file, pw())))
    }

    // ---- file layout ----

    @Test
    fun fileLayout_followsTheDocumentedFormat() = runTest {
        val file = crypto.encrypt(plain, pw())
        assertEquals(BackupFormat.HEADER_BYTES + plain.size + BackupFormat.TAG_BITS / 8, file.size)
        assertArrayEquals(BackupFormat.MAGIC, file.copyOfRange(0, 4))
        val buffer = ByteBuffer.wrap(file)
        assertEquals(BackupFormat.VERSION, buffer.getShort(4).toInt())
        assertEquals(BackupFormat.KDF_PBKDF2_HMAC_SHA256, buffer.get(6).toInt())
        assertEquals(BackupFormat.MIN_ITERATIONS, buffer.getInt(7))
    }

    @Test
    fun parseHeader_exposesTheIterationsSaltAndNonce() = runTest {
        val file = crypto.encrypt(plain, pw())
        val header = crypto.parseHeader(file)
        assertEquals(BackupFormat.MIN_ITERATIONS, header.iterations)
        assertArrayEquals(file.copyOfRange(11, 27), header.salt)
        assertArrayEquals(file.copyOfRange(27, 39), header.nonce)
    }

    @Test
    fun theFileNeverContainsThePlaintext() = runTest {
        val file = crypto.encrypt(plain, pw())
        assertFalse(contains(file, "SECRET-MARKER".toByteArray()))
        assertFalse(contains(file, password.toByteArray()))
    }

    @Test
    fun everyEncryptionUsesAFreshSaltAndNonce() = runTest {
        val a = crypto.encrypt(plain, pw())
        val b = crypto.encrypt(plain, pw())
        assertFalse(a.contentEquals(b))
        assertFalse(a.copyOfRange(11, 27).contentEquals(b.copyOfRange(11, 27)))
        assertFalse(a.copyOfRange(27, 39).contentEquals(b.copyOfRange(27, 39)))
    }

    @Test
    fun decryptingUsesTheIterationsStoredInTheFile_notTheReadersSetting() = runTest {
        val file = crypto.encrypt(plain, pw())
        val other = BackupCrypto(iterations = BackupFormat.MIN_ITERATIONS + 50_000)
        assertArrayEquals(plain, other.decrypt(file, pw()))
    }

    // ---- wrong password / tampering ----

    @Test
    fun wrongPassword_isRejected() = runTest {
        val file = crypto.encrypt(plain, pw())
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file, pw("wrong password")) }
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file, pw("x")) }
    }

    @Test
    fun flippingACiphertextOrTagByte_isDetected() = runTest {
        val file = crypto.encrypt(plain, pw())
        for (index in listOf(BackupFormat.HEADER_BYTES, file.size / 2 + 10, file.size - 1)) {
            val bad = tampered(file) { it[index] = (it[index].toInt() xor 0x01).toByte() }
            expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(bad, pw()) }
        }
    }

    @Test
    fun flippingASaltOrNonceByte_isDetected() = runTest {
        val file = crypto.encrypt(plain, pw())
        for (index in listOf(11, 26, 27, 38)) {
            val bad = tampered(file) { it[index] = (it[index].toInt() xor 0x80).toByte() }
            expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(bad, pw()) }
        }
    }

    @Test
    fun changingTheIterationCountToAnotherValidOne_isDetected() = runTest {
        val file = crypto.encrypt(plain, pw())
        val bad = tampered(file) { ByteBuffer.wrap(it).putInt(7, BackupFormat.MIN_ITERATIONS + 1) }
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(bad, pw()) }
    }

    @Test
    fun appendedOrMissingBytes_areDetected() = runTest {
        val file = crypto.encrypt(plain, pw())
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file + byteArrayOf(0), pw()) }
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file.copyOf(file.size - 1), pw()) }
    }

    // ---- header validation (no password needed) ----

    @Test
    fun filesWithoutTheMagic_areNotBackups() = runTest {
        val file = crypto.encrypt(plain, pw())
        expectError(BackupError.NOT_A_BACKUP) { crypto.decrypt(ByteArray(0), pw()) }
        expectError(BackupError.NOT_A_BACKUP) { crypto.decrypt(byteArrayOf(0x43, 0x4C), pw()) }
        expectError(BackupError.NOT_A_BACKUP) { crypto.decrypt("PK\u0003\u0004 some zip file".toByteArray() + ByteArray(80), pw()) }
        val bad = tampered(file) { it[0] = 'X'.code.toByte() }
        expectError(BackupError.NOT_A_BACKUP) { crypto.decrypt(bad, pw()) }
    }

    @Test
    fun aFileCutShortInsideTheHeaderOrTag_isTruncated() = runTest {
        val file = crypto.encrypt(plain, pw())
        expectError(BackupError.TRUNCATED_OR_MALFORMED) { crypto.decrypt(file.copyOf(4), pw()) }
        expectError(BackupError.TRUNCATED_OR_MALFORMED) { crypto.decrypt(file.copyOf(30), pw()) }
        expectError(BackupError.TRUNCATED_OR_MALFORMED) { crypto.decrypt(file.copyOf(BackupFormat.HEADER_BYTES + 15), pw()) }
    }

    @Test
    fun aHeaderAndTagWithNoPayloadAtAll_failsAuthenticationInsteadOfCrashing() = runTest {
        val file = crypto.encrypt(plain, pw())
        val onlyTag = file.copyOf(BackupFormat.HEADER_BYTES + 16)
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(onlyTag, pw()) }
    }

    @Test
    fun unsupportedVersionKdfOrIterations_areReportedAsUnsupported() = runTest {
        val file = crypto.encrypt(plain, pw())
        val newerVersion = tampered(file) { it[5] = 2 }
        val unknownKdf = tampered(file) { it[6] = 2 }
        val tooFewRounds = tampered(file) { ByteBuffer.wrap(it).putInt(7, BackupFormat.MIN_ITERATIONS - 1) }
        val tooManyRounds = tampered(file) { ByteBuffer.wrap(it).putInt(7, BackupFormat.MAX_ITERATIONS + 1) }
        val negativeRounds = tampered(file) { ByteBuffer.wrap(it).putInt(7, -1) }
        for (bad in listOf(newerVersion, unknownKdf, tooFewRounds, tooManyRounds, negativeRounds)) {
            expectError(BackupError.UNSUPPORTED_VERSION) { crypto.decrypt(bad, pw()) }
        }
    }

    @Test
    fun anAbsurdIterationCountInAHostileHeader_isRefusedBeforeAnyKeyDerivation() = runTest {
        val file = crypto.encrypt(plain, pw())
        val bad = tampered(file) { ByteBuffer.wrap(it).putInt(7, Int.MAX_VALUE) }
        val started = System.nanoTime()
        expectError(BackupError.UNSUPPORTED_VERSION) { crypto.decrypt(bad, pw()) }
        assertTrue("header check must not run PBKDF2", System.nanoTime() - started < 2_000_000_000L)
    }

    // ---- password hygiene ----

    @Test
    fun theCallersPasswordArrayIsWiped_afterEncryptAndAfterDecrypt() = runTest {
        val enc = pw()
        val file = crypto.encrypt(plain, enc)
        assertTrue(enc.all { it == '\u0000' })

        val dec = pw()
        crypto.decrypt(file, dec)
        assertTrue(dec.all { it == '\u0000' })
    }

    @Test
    fun theCallersPasswordArrayIsWiped_evenWhenDecryptionFails() = runTest {
        val file = crypto.encrypt(plain, pw())
        val wrong = pw("wrong password")
        expectError(BackupError.WRONG_PASSWORD_OR_CORRUPT) { crypto.decrypt(file, wrong) }
        assertTrue(wrong.all { it == '\u0000' })

        val notABackup = pw()
        expectError(BackupError.NOT_A_BACKUP) { crypto.decrypt(ByteArray(10), notABackup) }
        assertTrue(notABackup.all { it == '\u0000' })
    }
}
