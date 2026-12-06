package com.kritarth.clarity.data.backup

import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.data.db.Schema
import com.kritarth.clarity.data.repository.DayAggregator
import com.kritarth.clarity.domain.model.BackupData
import com.kritarth.clarity.domain.model.BackupError
import com.kritarth.clarity.domain.model.BackupException
import com.kritarth.clarity.domain.model.BackupFormat
import com.kritarth.clarity.domain.model.BackupSummary
import com.kritarth.clarity.domain.repository.AppUsageRepository
import com.kritarth.clarity.domain.repository.BackupRepository
import com.kritarth.clarity.domain.repository.UsageRepository
import com.kritarth.clarity.domain.repository.WidgetRefresher
import com.kritarth.clarity.domain.usecase.BackupCodec
import com.kritarth.clarity.domain.usecase.DailyStatsCalculator
import com.kritarth.clarity.security.BackupCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId

/**
 * Encrypted backup and restore of all stored history, entirely through the streams the caller got from the
 * system file picker (no storage permission, no network, no cloud).
 *
 * - [export] reads one consistent snapshot, encodes ([BackupCodec]), encrypts ([BackupCrypto]) and writes it.
 * - [inspect] decrypts and parses without touching stored data, so the UI can show what the file holds and
 *   ask for confirmation.
 * - [restore] validates exactly like [inspect], then replaces every history table in ONE transaction (a failure
 *   rolls everything back and leaves the current data untouched). Afterwards the sync cursors are reset, the
 *   coverage start is extended to the earliest restored day, and what the OS still keeps is re-read. Re-reading
 *   never removes restored history: sessions are only replaced from the first event the OS returns, so a
 *   restored day can only be completed, not shortened. If the follow-up refresh throws, the restore itself has
 *   already been committed; the periodic sync repeats the refresh.
 *
 * Passwords are cleared by [BackupCrypto] on every path (also when reading the file fails first).
 */
class BackupRepositoryImpl(
    private val database: ClarityDatabase,
    private val codec: BackupCodec,
    private val crypto: BackupCrypto,
    private val usage: UsageRepository,
    private val appUsage: AppUsageRepository,
    private val widgets: WidgetRefresher,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : BackupRepository {

    private val restoreMutex = Mutex()

    override suspend fun export(output: OutputStream, password: CharArray): BackupSummary {
        if (password.size < BackupFormat.MIN_PASSWORD_LENGTH) {
            password.fill('\u0000')
            throw IllegalArgumentException("The password needs at least ${BackupFormat.MIN_PASSWORD_LENGTH} characters")
        }
        val data = database.readSnapshot { db -> database.backup.readAll(db, nowMs()) }
        val plain = withContext(Dispatchers.Default) { codec.encode(data) }
        val file = crypto.encrypt(plain, password)
        plain.fill(0)
        try {
            withContext(Dispatchers.IO) {
                output.write(file)
                output.flush() // the caller owns and closes [output]
            }
        } catch (e: IOException) {
            throw BackupException(BackupError.IO_FAILURE, "Could not write the backup file", e)
        }
        return data.summary()
    }

    override suspend fun inspect(input: InputStream, password: CharArray): BackupSummary =
        decode(input, password).summary()

    override suspend fun restore(input: InputStream, password: CharArray): BackupSummary =
        restoreMutex.withLock {
            val data = decode(input, password)
            val z = zone()
            val earliestMs = data.dailyStats.minOfOrNull { DailyStatsCalculator.startOfDayMs(it.date, z) }

            database.write { db ->
                database.backup.replaceAll(db, data)
                // Forget both cursors so the next passes re-read everything the OS still keeps.
                db.delete(
                    Schema.META_TABLE,
                    "key IN (?, ?)",
                    arrayOf<Any?>(Schema.META_SYNC_CURSOR_MS, Schema.META_APP_SYNC_CURSOR_MS),
                )
                if (earliestMs != null) {
                    val current = database.meta.get(db, DayAggregator.META_COVERAGE_START_MS)
                    if (current == null || earliestMs < current) {
                        database.meta.put(db, DayAggregator.META_COVERAGE_START_MS, earliestMs)
                    }
                }
            }

            usage.backfill()
            appUsage.backfill()
            widgets.updateAll()
            data.summary()
        }

    private suspend fun decode(input: InputStream, password: CharArray): BackupData {
        val bytes = try {
            readLimited(input)
        } catch (e: BackupException) {
            password.fill('\u0000')
            throw e
        } catch (e: IOException) {
            password.fill('\u0000')
            throw BackupException(BackupError.IO_FAILURE, "Could not read the backup file", e)
        }
        val plain = crypto.decrypt(bytes, password)
        try {
            return withContext(Dispatchers.Default) { codec.decode(plain) }
        } finally {
            plain.fill(0)
        }
    }

    /** Reads the whole stream, refusing files larger than any valid backup. */
    private suspend fun readLimited(input: InputStream): ByteArray = withContext(Dispatchers.IO) {
        val limit = BackupFormat.MAX_PLAINTEXT_BYTES + BackupFormat.HEADER_BYTES + BackupFormat.TAG_BITS / 8
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(CHUNK_BYTES)
        var total = 0L
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            total += n
            if (total > limit) {
                throw BackupException(BackupError.NOT_A_BACKUP, "The file is too large to be a Clarity backup")
            }
            buffer.write(chunk, 0, n)
        }
        buffer.toByteArray()
    }

    private companion object {
        const val CHUNK_BYTES = 64 * 1024
    }
}
