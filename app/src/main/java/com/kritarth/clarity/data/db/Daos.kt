package com.kritarth.clarity.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/*
 * Hand-written DAOs. Two flavours of methods:
 *  - `xxx(db, ...)` are blocking and operate on a database handed in by [ClarityDatabase.read]/[ClarityDatabase.write];
 *    use them to compose several statements into one transaction (they are never main-safe on their own).
 *  - suspend functions and Flows are main-safe conveniences built on top.
 */

/** Screen-on sessions (start_ms, end_ms). */
class ScreenSessionDao internal constructor(private val database: ClarityDatabase) {

    /** Sessions overlapping [fromMs, toMs), ordered by start, not clipped. */
    fun overlapping(db: SupportSQLiteDatabase, fromMs: Long, toMs: Long): List<ScreenSession> =
        db.query(
            "SELECT start_ms, end_ms FROM screen_session WHERE end_ms > ? AND start_ms < ? ORDER BY start_ms ASC",
            arrayOf<Any?>(fromMs, toMs),
        ).use { c ->
            val out = ArrayList<ScreenSession>(c.count)
            while (c.moveToNext()) out.add(ScreenSession(c.getLong(0), c.getLong(1)))
            out
        }

    /** Replaces every session starting in [fromMs, toMs) by [sessions]. Returns the number inserted. */
    fun replaceRange(db: SupportSQLiteDatabase, fromMs: Long, toMs: Long, sessions: List<ScreenSession>): Int {
        db.delete(Schema.SESSION_TABLE, "start_ms >= ? AND start_ms < ?", arrayOf<Any?>(fromMs, toMs))
        sessions.forEach { s ->
            val values = ContentValues(2).apply {
                put("start_ms", s.startMs)
                put("end_ms", s.endMs)
            }
            db.insert(Schema.SESSION_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        }
        return sessions.size
    }

    /** Every stored session ascending (backup export). */
    fun getAll(db: SupportSQLiteDatabase): List<ScreenSession> =
        db.query("SELECT start_ms, end_ms FROM screen_session ORDER BY start_ms ASC").use { c ->
            val out = ArrayList<ScreenSession>(c.count)
            while (c.moveToNext()) out.add(ScreenSession(c.getLong(0), c.getLong(1)))
            out
        }

    /** Deletes every session (restore). */
    fun deleteAll(db: SupportSQLiteDatabase): Int = db.delete(Schema.SESSION_TABLE, null, null)

    /** Inserts sessions (restore); a duplicate start replaces the earlier row. */
    fun insertAll(db: SupportSQLiteDatabase, sessions: List<ScreenSession>) {
        sessions.forEach { s ->
            val values = ContentValues(2).apply {
                put("start_ms", s.startMs)
                put("end_ms", s.endMs)
            }
            db.insert(Schema.SESSION_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        }
    }

    /** Deletes sessions that ended before [cutoffMs]. Returns the rows removed. */
    fun deleteEndedBefore(db: SupportSQLiteDatabase, cutoffMs: Long): Int =
        db.delete(Schema.SESSION_TABLE, "end_ms < ?", arrayOf<Any?>(cutoffMs))

    suspend fun getOverlapping(fromMs: Long, toMs: Long): List<ScreenSession> =
        database.read { overlapping(it, fromMs, toMs) }

    fun observeOverlapping(fromMs: Long, toMs: Long): Flow<List<ScreenSession>> =
        database.observe { overlapping(it, fromMs, toMs) }
}

/** Unlock timestamps (deduplicated by the caller; the primary key also guards against duplicates). */
class UnlockDao internal constructor(private val database: ClarityDatabase) {

    /** Unlock timestamps in [fromMs, toMs), ascending. */
    fun timestamps(db: SupportSQLiteDatabase, fromMs: Long, toMs: Long): List<Long> =
        db.query(
            "SELECT ts_ms FROM unlock WHERE ts_ms >= ? AND ts_ms < ? ORDER BY ts_ms ASC",
            arrayOf<Any?>(fromMs, toMs),
        ).use { c ->
            val out = ArrayList<Long>(c.count)
            while (c.moveToNext()) out.add(c.getLong(0))
            out
        }

    /** Replaces every unlock in [fromMs, toMs) by [timestampsMs]. */
    fun replaceRange(db: SupportSQLiteDatabase, fromMs: Long, toMs: Long, timestampsMs: List<Long>) {
        db.delete(Schema.UNLOCK_TABLE, "ts_ms >= ? AND ts_ms < ?", arrayOf<Any?>(fromMs, toMs))
        timestampsMs.forEach { ts ->
            val values = ContentValues(1).apply { put("ts_ms", ts) }
            db.insert(Schema.UNLOCK_TABLE, SQLiteDatabase.CONFLICT_IGNORE, values)
        }
    }

    /** First unlock at or after [fromMs] and before [toMs], or null. */
    fun firstIn(db: SupportSQLiteDatabase, fromMs: Long, toMs: Long): Long? =
        db.query(
            "SELECT MIN(ts_ms) FROM unlock WHERE ts_ms >= ? AND ts_ms < ?",
            arrayOf<Any?>(fromMs, toMs),
        ).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    fun deleteBefore(db: SupportSQLiteDatabase, cutoffMs: Long): Int =
        db.delete(Schema.UNLOCK_TABLE, "ts_ms < ?", arrayOf<Any?>(cutoffMs))

    /** Every stored unlock timestamp ascending (backup export). */
    fun getAll(db: SupportSQLiteDatabase): List<Long> =
        db.query("SELECT ts_ms FROM unlock ORDER BY ts_ms ASC").use { c ->
            val out = ArrayList<Long>(c.count)
            while (c.moveToNext()) out.add(c.getLong(0))
            out
        }

    /** Deletes every unlock (restore). */
    fun deleteAll(db: SupportSQLiteDatabase): Int = db.delete(Schema.UNLOCK_TABLE, null, null)

    /** Inserts unlock timestamps (restore); duplicates are ignored. */
    fun insertAll(db: SupportSQLiteDatabase, timestampsMs: List<Long>) {
        timestampsMs.forEach { ts ->
            val values = ContentValues(1).apply { put("ts_ms", ts) }
            db.insert(Schema.UNLOCK_TABLE, SQLiteDatabase.CONFLICT_IGNORE, values)
        }
    }

    suspend fun getTimestamps(fromMs: Long, toMs: Long): List<Long> =
        database.read { timestamps(it, fromMs, toMs) }
}

/** Per-day aggregates, including the hourly timeline. */
class DailyStatsDao internal constructor(private val database: ClarityDatabase) {

    private val columns =
        "epoch_day, unlocks, screen_ms, sessions, longest_ms, wake_ms, complete, hourly_screen, hourly_unlocks"

    fun upsert(db: SupportSQLiteDatabase, stats: DailyStats) {
        val values = ContentValues(9).apply {
            put("epoch_day", stats.date.toEpochDay())
            put("unlocks", stats.unlockCount)
            put("screen_ms", stats.screenTimeMs)
            put("sessions", stats.sessionCount)
            put("longest_ms", stats.longestSessionMs)
            if (stats.wakeTimeMs != null) put("wake_ms", stats.wakeTimeMs) else putNull("wake_ms")
            put("complete", if (stats.isComplete) 1 else 0)
            put("hourly_screen", stats.hourlyScreenMs.joinToString(","))
            put("hourly_unlocks", stats.hourlyUnlocks.joinToString(","))
        }
        db.insert(Schema.DAILY_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    fun upsertAll(db: SupportSQLiteDatabase, stats: List<DailyStats>) {
        stats.forEach { upsert(db, it) }
    }

    /** Stored stats for [date], or null. */
    fun get(db: SupportSQLiteDatabase, date: LocalDate): DailyStats? =
        db.query(
            "SELECT $columns FROM daily_stats WHERE epoch_day = ?",
            arrayOf<Any?>(date.toEpochDay()),
        ).use { c -> if (c.moveToFirst()) readRow(c) else null }

    /** Stored days in the inclusive range, ascending; missing days are not filled in. */
    fun getStored(db: SupportSQLiteDatabase, startInclusive: LocalDate, endInclusive: LocalDate): List<DailyStats> =
        db.query(
            "SELECT $columns FROM daily_stats WHERE epoch_day >= ? AND epoch_day <= ? ORDER BY epoch_day ASC",
            arrayOf<Any?>(startInclusive.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c ->
            val out = ArrayList<DailyStats>(c.count)
            while (c.moveToNext()) out.add(readRow(c))
            out
        }

    /** One entry per day of the inclusive range, oldest first, with [DailyStats.empty] for missing days. */
    fun getFilled(db: SupportSQLiteDatabase, startInclusive: LocalDate, endInclusive: LocalDate): List<DailyStats> {
        if (endInclusive.isBefore(startInclusive)) return emptyList()
        val byDay = getStored(db, startInclusive, endInclusive).associateBy { it.date }
        val out = ArrayList<DailyStats>()
        var day = startInclusive
        while (!day.isAfter(endInclusive)) {
            out.add(byDay[day] ?: DailyStats.empty(day))
            day = day.plusDays(1)
        }
        return out
    }

    /** All stored days ascending (CSV export). */
    fun getAll(db: SupportSQLiteDatabase): List<DailyStats> =
        db.query("SELECT $columns FROM daily_stats ORDER BY epoch_day ASC").use { c ->
            val out = ArrayList<DailyStats>(c.count)
            while (c.moveToNext()) out.add(readRow(c))
            out
        }

    fun earliest(db: SupportSQLiteDatabase): LocalDate? =
        db.query("SELECT MIN(epoch_day) FROM daily_stats").use { c ->
            if (c.moveToFirst() && !c.isNull(0)) LocalDate.ofEpochDay(c.getLong(0)) else null
        }

    /** Deletes days before [cutoff] (exclusive). Returns the number of days removed. */
    fun deleteBefore(db: SupportSQLiteDatabase, cutoff: LocalDate): Int =
        db.delete(Schema.DAILY_TABLE, "epoch_day < ?", arrayOf<Any?>(cutoff.toEpochDay()))

    /** Deletes every day (restore). */
    fun deleteAll(db: SupportSQLiteDatabase): Int = db.delete(Schema.DAILY_TABLE, null, null)

    fun observeDay(date: LocalDate): Flow<DailyStats> =
        database.observe { get(it, date) ?: DailyStats.empty(date) }

    fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<DailyStats>> =
        database.observe { getFilled(it, startInclusive, endInclusive) }

    fun observeEarliest(): Flow<LocalDate?> = database.observe { earliest(it) }

    suspend fun getAllDays(): List<DailyStats> = database.read { getAll(it) }

    private fun readRow(c: android.database.Cursor): DailyStats = DailyStats(
        date = LocalDate.ofEpochDay(c.getLong(0)),
        unlockCount = c.getInt(1),
        screenTimeMs = c.getLong(2),
        sessionCount = c.getInt(3),
        longestSessionMs = c.getLong(4),
        wakeTimeMs = if (c.isNull(5)) null else c.getLong(5),
        isComplete = c.getInt(6) != 0,
        hourlyScreenMs = parseHourly(c.getString(7)) { it.toLong() },
        hourlyUnlocks = parseHourly(c.getString(8)) { it.toInt() },
    )

    private inline fun <T> parseHourly(raw: String, convert: (String) -> T): List<T> {
        val parts = raw.split(',')
        check(parts.size == DailyStats.HOURS_PER_DAY) {
            "Corrupt hourly column: expected ${DailyStats.HOURS_PER_DAY} values, found ${parts.size}"
        }
        return parts.map { convert(it.trim()) }
    }
}

/** Sleep windows keyed by the date of the morning they end on. */
class SleepWindowDao internal constructor(private val database: ClarityDatabase) {

    fun get(db: SupportSQLiteDatabase, nightEndingOn: LocalDate): SleepWindow? =
        db.query(
            "SELECT night_epoch_day, start_ms, end_ms, source FROM sleep_window WHERE night_epoch_day = ?",
            arrayOf<Any?>(nightEndingOn.toEpochDay()),
        ).use { c -> if (c.moveToFirst()) readRow(c) else null }

    /** Windows for nights ending in the inclusive range, oldest first. */
    fun getRange(db: SupportSQLiteDatabase, startInclusive: LocalDate, endInclusive: LocalDate): List<SleepWindow> =
        db.query(
            "SELECT night_epoch_day, start_ms, end_ms, source FROM sleep_window " +
                "WHERE night_epoch_day >= ? AND night_epoch_day <= ? ORDER BY night_epoch_day ASC",
            arrayOf<Any?>(startInclusive.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c ->
            val out = ArrayList<SleepWindow>(c.count)
            while (c.moveToNext()) out.add(readRow(c))
            out
        }

    /** All windows ascending (CSV export). */
    fun getAll(db: SupportSQLiteDatabase): List<SleepWindow> =
        db.query("SELECT night_epoch_day, start_ms, end_ms, source FROM sleep_window ORDER BY night_epoch_day ASC")
            .use { c ->
                val out = ArrayList<SleepWindow>(c.count)
                while (c.moveToNext()) out.add(readRow(c))
                out
            }

    /**
     * Stores an estimate for the night; an existing user correction is never overwritten.
     * Windows passed with [SleepSource.USER] are stored unconditionally (replacing anything).
     */
    fun put(db: SupportSQLiteDatabase, window: SleepWindow) {
        val source = window.source.toColumn()
        if (window.source == SleepSource.USER) {
            val values = windowValues(window, source)
            db.insert(Schema.SLEEP_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        } else {
            db.execSQL(
                "INSERT INTO sleep_window (night_epoch_day, start_ms, end_ms, source) VALUES (?, ?, ?, ?) " +
                    "ON CONFLICT(night_epoch_day) DO UPDATE SET start_ms = excluded.start_ms, " +
                    "end_ms = excluded.end_ms, source = excluded.source WHERE sleep_window.source = ?",
                arrayOf<Any?>(
                    window.nightEndingOn.toEpochDay(), window.startMs, window.endMs, source, Schema.SOURCE_ESTIMATED,
                ),
            )
        }
    }

    /** Removes the estimate for a night (no-op when the night holds a user correction). */
    fun deleteEstimate(db: SupportSQLiteDatabase, nightEndingOn: LocalDate): Int =
        db.delete(
            Schema.SLEEP_TABLE,
            "night_epoch_day = ? AND source = ?",
            arrayOf<Any?>(nightEndingOn.toEpochDay(), Schema.SOURCE_ESTIMATED),
        )

    /**
     * Removes the user correction of a night so the repository can re-estimate it.
     * Returns true when a correction existed.
     */
    fun deleteUserCorrection(db: SupportSQLiteDatabase, nightEndingOn: LocalDate): Boolean =
        db.delete(
            Schema.SLEEP_TABLE,
            "night_epoch_day = ? AND source = ?",
            arrayOf<Any?>(nightEndingOn.toEpochDay(), Schema.SOURCE_USER),
        ) > 0

    /** Deletes nights ending before [cutoff] (exclusive), user corrections included. */
    fun deleteBefore(db: SupportSQLiteDatabase, cutoff: LocalDate): Int =
        db.delete(Schema.SLEEP_TABLE, "night_epoch_day < ?", arrayOf<Any?>(cutoff.toEpochDay()))

    /** Deletes every window, user corrections included (restore). */
    fun deleteAll(db: SupportSQLiteDatabase): Int = db.delete(Schema.SLEEP_TABLE, null, null)

    fun observe(nightEndingOn: LocalDate): Flow<SleepWindow?> = database.observe { get(it, nightEndingOn) }

    fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<SleepWindow>> =
        database.observe { getRange(it, startInclusive, endInclusive) }

    suspend fun getAllWindows(): List<SleepWindow> = database.read { getAll(it) }

    private fun windowValues(window: SleepWindow, source: Int): ContentValues =
        ContentValues(4).apply {
            put("night_epoch_day", window.nightEndingOn.toEpochDay())
            put("start_ms", window.startMs)
            put("end_ms", window.endMs)
            put("source", source)
        }

    private fun SleepSource.toColumn(): Int = when (this) {
        SleepSource.ESTIMATED -> Schema.SOURCE_ESTIMATED
        SleepSource.USER -> Schema.SOURCE_USER
    }

    private fun readRow(c: android.database.Cursor): SleepWindow = SleepWindow(
        nightEndingOn = LocalDate.ofEpochDay(c.getLong(0)),
        startMs = c.getLong(1),
        endMs = c.getLong(2),
        source = when (val raw = c.getInt(3)) {
            Schema.SOURCE_ESTIMATED -> SleepSource.ESTIMATED
            Schema.SOURCE_USER -> SleepSource.USER
            else -> throw IllegalStateException("Unknown sleep source value $raw")
        },
    )
}

/** Small key/value table of longs (sync cursor). */
class MetaDao internal constructor(private val database: ClarityDatabase) {

    fun get(db: SupportSQLiteDatabase, key: String): Long? =
        db.query("SELECT value FROM meta WHERE key = ?", arrayOf<Any?>(key)).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    fun put(db: SupportSQLiteDatabase, key: String, value: Long) {
        val values = ContentValues(2).apply {
            put("key", key)
            put("value", value)
        }
        db.insert(Schema.META_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    /** Removes one key; true when it existed. */
    fun remove(db: SupportSQLiteDatabase, key: String): Boolean =
        db.delete(Schema.META_TABLE, "key = ?", arrayOf<Any?>(key)) > 0

    fun clearSyncCursor(db: SupportSQLiteDatabase): Boolean = remove(db, Schema.META_SYNC_CURSOR_MS)

    suspend fun getSyncCursorMs(): Long? = database.read { get(it, Schema.META_SYNC_CURSOR_MS) }

    fun getSyncCursorMs(db: SupportSQLiteDatabase): Long? = get(db, Schema.META_SYNC_CURSOR_MS)

    fun putSyncCursorMs(db: SupportSQLiteDatabase, valueMs: Long) = put(db, Schema.META_SYNC_CURSOR_MS, valueMs)
}
