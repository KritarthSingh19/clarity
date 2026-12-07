package com.kritarth.clarity.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.kritarth.clarity.domain.model.BackupData
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.time.LocalDate
import java.time.ZoneId

/**
 * Encrypted (SQLCipher, AES-256) local database.
 *
 * - The passphrase comes from [passphraseProvider] (the security layer's Keystore-wrapped random key). It is
 *   requested only when the database is first used, never in the constructor, and the returned array is handed to
 *   SQLCipher, which clears it after opening. A wrong or missing key makes the first query throw; nothing is
 *   swallowed and the database is never recreated silently.
 * - All blocking work runs on [Dispatchers.IO]; every suspend function and Flow here is main-safe.
 * - Writes are serialized by a mutex and each [write] call is one transaction. Every successful write
 *   invalidates all observing Flows (a simple invalidation counter), which re-run their query and emit only
 *   when the result changed.
 *
 * @param passphraseProvider returns a fresh passphrase byte array on every call (it will be zeroed by SQLCipher).
 */
class ClarityDatabase(
    context: Context,
    private val passphraseProvider: () -> ByteArray,
    private val databaseName: String = DEFAULT_NAME,
) {
    private val appContext: Context = context.applicationContext

    private val writeMutex = Mutex()
    private val invalidations = MutableStateFlow(0L)

    private val helper: SupportSQLiteOpenHelper by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        System.loadLibrary(NATIVE_LIBRARY)
        val factory = SupportOpenHelperFactory(passphraseProvider())
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(appContext)
            .name(databaseName)
            .callback(OpenCallback)
            .build()
        factory.create(configuration)
    }

    val sessions: ScreenSessionDao = ScreenSessionDao(this)
    val unlocks: UnlockDao = UnlockDao(this)
    val dailyStats: DailyStatsDao = DailyStatsDao(this)
    val sleepWindows: SleepWindowDao = SleepWindowDao(this)
    val meta: MetaDao = MetaDao(this)
    val appDaily: AppDailyDao = AppDailyDao(this)
    val ledger: NotificationLedgerDao = NotificationLedgerDao(this)
    val backup: BackupDao = BackupDao(this)

    /** Runs [block] against the database on the IO dispatcher. Use only for reads. */
    suspend fun <T> read(block: (SupportSQLiteDatabase) -> T): T =
        withContext(Dispatchers.IO) { block(helper.readableDatabase) }

    /**
     * Like [read], but holds the write lock so no write can happen between the statements of [block]: the result
     * is one consistent snapshot (used by the backup export). Does not notify observers.
     */
    suspend fun <T> readSnapshot(block: (SupportSQLiteDatabase) -> T): T =
        writeMutex.withLock { withContext(Dispatchers.IO) { block(helper.readableDatabase) } }

    /**
     * Runs [block] in one transaction (committed when it returns, rolled back when it throws) and then
     * notifies observers. Serialized with all other writes.
     */
    suspend fun <T> write(block: (SupportSQLiteDatabase) -> T): T =
        writeMutex.withLock {
            val result = withContext(Dispatchers.IO) { inTransaction(block) }
            invalidations.update { it + 1 }
            result
        }

    /**
     * Cold Flow that runs [query] now and after every committed write, on the IO dispatcher.
     * Equal consecutive results are not re-emitted.
     */
    fun <T> observe(query: (SupportSQLiteDatabase) -> T): Flow<T> =
        invalidations
            .map { query(helper.readableDatabase) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    /**
     * Retention pruning: deletes day rows, sessions, unlocks, per-app rows, ledger entries and sleep windows (user corrections included)
     * older than [retentionDays] before [today]. Returns the number of day rows removed.
     */
    suspend fun applyRetention(
        retentionDays: Int,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Int {
        require(retentionDays > 0) { "retentionDays must be positive, was $retentionDays" }
        val cutoffDate = today.minusDays(retentionDays.toLong())
        val cutoffMs = cutoffDate.atStartOfDay(zone).toInstant().toEpochMilli()
        return write { db ->
            val removedDays = dailyStats.deleteBefore(db, cutoffDate)
            sessions.deleteEndedBefore(db, cutoffMs)
            unlocks.deleteBefore(db, cutoffMs)
            sleepWindows.deleteBefore(db, cutoffDate)
            appDaily.deleteBefore(db, cutoffDate)
            ledger.deleteBefore(db, cutoffDate)
            removedDays
        }
    }

    /**
     * Reads everything a backup contains as one consistent snapshot (writes are blocked meanwhile, observers are
     * not notified). [createdAtMs] is stored in the result.
     */
    suspend fun readBackupData(createdAtMs: Long): BackupData =
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                val db = helper.readableDatabase
                BackupData(
                    createdAtMs = createdAtMs,
                    dailyStats = dailyStats.getAll(db),
                    sessions = sessions.getAll(db),
                    unlockTimesMs = unlocks.getAll(db),
                    sleepWindows = sleepWindows.getAll(db),
                    appDaily = appDaily.getAll(db),
                )
            }
        }

    /**
     * Restore: replaces all history (days, sessions, unlocks, sleep windows, per-app rows) by [data] in ONE
     * transaction and clears the sync cursor. Any failure rolls everything back and rethrows, leaving the existing
     * data untouched. The notification ledger is kept (it only prevents duplicate notifications).
     */
    suspend fun replaceAllHistory(data: BackupData) {
        write { db ->
            dailyStats.deleteAll(db)
            sessions.deleteAll(db)
            unlocks.deleteAll(db)
            sleepWindows.deleteAll(db)
            appDaily.deleteAll(db)
            dailyStats.upsertAll(db, data.dailyStats)
            sessions.insertAll(db, data.sessions)
            unlocks.insertAll(db, data.unlockTimesMs)
            data.sleepWindows.forEach { sleepWindows.put(db, it) }
            appDaily.insertAll(db, data.appDaily)
            meta.clearSyncCursor(db)
        }
    }

    /** Deletes every row of every table (sync cursor included) in one transaction, then runs VACUUM. */
    suspend fun deleteAllData() {
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                inTransaction { db -> Schema.ALL_TABLES.forEach { db.delete(it, null, null) } }
                // VACUUM cannot run inside a transaction; it rewrites the file so deleted data does not linger.
                helper.writableDatabase.execSQL("VACUUM")
            }
            invalidations.update { it + 1 }
        }
    }

    /** Closes the database; later use reopens nothing, so call only on shutdown or in tests. */
    fun close() {
        helper.close()
    }

    private fun <T> inTransaction(block: (SupportSQLiteDatabase) -> T): T {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private object OpenCallback : SupportSQLiteOpenHelper.Callback(Schema.VERSION) {
        override fun onConfigure(db: SupportSQLiteDatabase) {
            // WAL lets the UI/widget readers run while a sync worker writes.
            db.enableWriteAheadLogging()
        }

        override fun onCreate(db: SupportSQLiteDatabase) {
            Schema.create(db)
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
            Migrations.upgrade(db, oldVersion, newVersion)
        }
    }

    companion object {
        const val DEFAULT_NAME = "clarity.db"
        private const val NATIVE_LIBRARY = "sqlcipher"
    }
}
