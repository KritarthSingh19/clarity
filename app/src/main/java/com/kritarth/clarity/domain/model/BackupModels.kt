package com.kritarth.clarity.domain.model

import java.time.LocalDate

/**
 * Constants of the encrypted backup file (format version 1). Layout of the file:
 *
 * ```
 * offset size  field
 * 0      4     magic "CLRB" (0x43 0x4C 0x52 0x42)
 * 4      2     format version, big-endian unsigned (1)
 * 6      1     KDF id (1 = PBKDF2-HMAC-SHA256)
 * 7      4     KDF iterations, big-endian unsigned
 * 11     16    random salt (SecureRandom)
 * 27     12    random AES-GCM nonce (SecureRandom)
 * 39     n     ciphertext || 16-byte GCM tag
 * ```
 * The 39 header bytes are the GCM additional authenticated data, so any change to version, KDF id,
 * iterations, salt or nonce makes decryption fail. The key is PBKDF2-HMAC-SHA256(password as UTF-8,
 * salt, iterations) with a 256-bit output used as an AES-256-GCM key. The plaintext is the GZIP stream of
 * the payload encoded by BackupCodec (see [BackupData]); a new payload layout needs a new format version.
 * A fresh salt and nonce are drawn for every export, so a (key, nonce) pair is never reused.
 */
object BackupFormat {
    val MAGIC: ByteArray = byteArrayOf(0x43, 0x4C, 0x52, 0x42)
    const val VERSION = 1
    const val KDF_PBKDF2_HMAC_SHA256 = 1
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    const val KEY_BITS = 256
    const val SALT_BYTES = 16
    const val NONCE_BYTES = 12
    const val TAG_BITS = 128
    const val HEADER_BYTES = 4 + 2 + 1 + 4 + SALT_BYTES + NONCE_BYTES

    /** OWASP-class cost for PBKDF2-HMAC-SHA256. Stored in the header, so it can be raised later. */
    const val DEFAULT_ITERATIONS = 600_000

    /** Accepted range when reading a file; protects against absurd values in a tampered header. */
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 5_000_000

    /** Upper bound for the decrypted payload, protecting against decompression bombs. */
    const val MAX_PLAINTEXT_BYTES: Long = 256L * 1024 * 1024

    const val MIN_PASSWORD_LENGTH = 8
    const val MIME_TYPE = "application/octet-stream"
    const val FILE_EXTENSION = "clarityback"

    /** Suggested file name for the system picker, e.g. clarity-2026-12-07.clarityback. */
    fun suggestedFileName(date: LocalDate): String = "clarity-$date.$FILE_EXTENSION"
}

/** One per-app daily row (the app_daily table), used by backups. */
data class AppDailyRow(
    val date: LocalDate,
    val packageName: String,
    val foregroundMs: Long,
    val firstAfterUnlockCount: Int,
)

/**
 * Everything a backup contains: all stored history, including user sleep corrections. Not included: app
 * settings (lock, retention, goals, bedtime), the sync cursor, the notification ledger, the password.
 */
data class BackupData(
    val createdAtMs: Long,
    val dailyStats: List<DailyStats>,
    val sessions: List<ScreenSession>,
    val unlockTimesMs: List<Long>,
    val sleepWindows: List<SleepWindow>,
    val appDaily: List<AppDailyRow>,
) {
    /** Counts and range shown to the user before they confirm a restore. */
    fun summary(): BackupSummary = BackupSummary(
        formatVersion = BackupFormat.VERSION,
        createdAtMs = createdAtMs,
        dayCount = dailyStats.size,
        firstDate = dailyStats.minOfOrNull { it.date },
        lastDate = dailyStats.maxOfOrNull { it.date },
        sleepWindowCount = sleepWindows.size,
        appRowCount = appDaily.size,
    )
}

/** What a backup file holds (safe to show before restoring). */
data class BackupSummary(
    val formatVersion: Int,
    val createdAtMs: Long,
    val dayCount: Int,
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
    val sleepWindowCount: Int,
    val appRowCount: Int,
)

/** Why a backup operation failed. */
enum class BackupError {
    /** The file does not start with the Clarity backup magic. */
    NOT_A_BACKUP,

    /** The file's format version is newer than this app understands (or the KDF/iterations are invalid). */
    UNSUPPORTED_VERSION,

    /** GCM authentication failed: wrong password, or the file was modified. AES-GCM cannot tell them apart. */
    WRONG_PASSWORD_OR_CORRUPT,

    /** The file ended early or the decrypted payload is malformed. */
    TRUNCATED_OR_MALFORMED,

    /** Reading or writing the file failed (see the cause). */
    IO_FAILURE,
}

/** Thrown by BackupRepository; the UI maps [error] to a message. Never swallowed. */
class BackupException(
    val error: BackupError,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
