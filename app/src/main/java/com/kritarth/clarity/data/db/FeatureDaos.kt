package com.kritarth.clarity.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kritarth.clarity.domain.model.AppDailyRow
import com.kritarth.clarity.domain.model.AppUsageEntry
import com.kritarth.clarity.domain.model.BackupData
import com.kritarth.clarity.domain.model.NotificationKind
import com.kritarth.clarity.domain.model.ScreenSession
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/*
 * v1.1 DAOs (schema version 2). Same conventions as Daos.kt: `xxx(db, ...)` methods are blocking and meant to run
 * inside ClarityDatabase.read/write; Flows and suspend functions are main-safe.
 */

/** Per-app rows: one row per (day, package). */
class AppDailyDao internal constructor(private val database: ClarityDatabase) {

    /** Apps of one day, most foreground time first, ties by package name. */
    fun forDay(db: SupportSQLiteDatabase, date: LocalDate): List<AppUsageEntry> =
        db.query(
            "SELECT package_name, foreground_ms, first_after_unlock FROM app_daily WHERE epoch_day = ? " +
                "ORDER BY foreground_ms DESC, package_name ASC",
            arrayOf<Any?>(date.toEpochDay()),
        ).use { c ->
            val out = ArrayList<AppUsageEntry>(c.count)
            while (c.moveToNext()) out.add(AppUsageEntry(c.getString(0), c.getLong(1), c.getInt(2)))
            out
        }

    /** Stored entries per day for the inclusive range (days without rows are absent from the map). */
    fun forRange(
        db: SupportSQLiteDatabase,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Map<LocalDate, List<AppUsageEntry>> =
        db.query(
            "SELECT epoch_day, package_name, foreground_ms, first_after_unlock FROM app_daily " +
                "WHERE epoch_day >= ? AND epoch_day <= ? ORDER BY epoch_day ASC, foreground_ms DESC, package_name ASC",
            arrayOf<Any?>(startInclusive.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c ->
            val out = LinkedHashMap<LocalDate, MutableList<AppUsageEntry>>()
            while (c.moveToNext()) {
                val date = LocalDate.ofEpochDay(c.getLong(0))
                out.getOrPut(date) { ArrayList() }.add(AppUsageEntry(c.getString(1), c.getLong(2), c.getInt(3)))
            }
            out
        }

    /** Stored rows of one package in the inclusive range, ascending by day. */
    fun forPackage(
        db: SupportSQLiteDatabase,
        packageName: String,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Map<LocalDate, AppUsageEntry> =
        db.query(
            "SELECT epoch_day, package_name, foreground_ms, first_after_unlock FROM app_daily " +
                "WHERE package_name = ? AND epoch_day >= ? AND epoch_day <= ? ORDER BY epoch_day ASC",
            arrayOf<Any?>(packageName, startInclusive.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c ->
            val out = LinkedHashMap<LocalDate, AppUsageEntry>()
            while (c.moveToNext()) {
                out[LocalDate.ofEpochDay(c.getLong(0))] = AppUsageEntry(c.getString(1), c.getLong(2), c.getInt(3))
            }
            out
        }

    fun hasRowsForDay(db: SupportSQLiteDatabase, date: LocalDate): Boolean =
        db.query("SELECT 1 FROM app_daily WHERE epoch_day = ? LIMIT 1", arrayOf<Any?>(date.toEpochDay()))
            .use { it.moveToFirst() }

    /** Replaces every row of [date] by [entries] (an empty list just clears the day). */
    fun replaceDay(db: SupportSQLiteDatabase, date: LocalDate, entries: List<AppUsageEntry>) {
        val epochDay = date.toEpochDay()
        db.delete(Schema.APP_DAILY_TABLE, "epoch_day = ?", arrayOf<Any?>(epochDay))
        entries.forEach { e ->
            val values = ContentValues(4).apply {
                put("epoch_day", epochDay)
                put("package_name", e.packageName)
                put("foreground_ms", e.foregroundMs)
                put("first_after_unlock", e.firstAfterUnlockCount)
            }
            db.insert(Schema.APP_DAILY_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        }
    }

    /** All rows ascending (backup export). */
    fun getAll(db: SupportSQLiteDatabase): List<AppDailyRow> =
        db.query(
            "SELECT epoch_day, package_name, foreground_ms, first_after_unlock FROM app_daily " +
                "ORDER BY epoch_day ASC, package_name ASC",
        ).use { c ->
            val out = ArrayList<AppDailyRow>(c.count)
            while (c.moveToNext()) {
                out.add(AppDailyRow(LocalDate.ofEpochDay(c.getLong(0)), c.getString(1), c.getLong(2), c.getInt(3)))
            }
            out
        }

    /** Deletes days before [cutoff] (exclusive). */
    fun deleteBefore(db: SupportSQLiteDatabase, cutoff: LocalDate): Int =
        db.delete(Schema.APP_DAILY_TABLE, "epoch_day < ?", arrayOf<Any?>(cutoff.toEpochDay()))

    fun observeDay(date: LocalDate): Flow<List<AppUsageEntry>> = database.observe { forDay(it, date) }

    fun observeRange(
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Flow<Map<LocalDate, List<AppUsageEntry>>> = database.observe { forRange(it, startInclusive, endInclusive) }

    fun observePackage(
        packageName: String,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Flow<Map<LocalDate, AppUsageEntry>> = database.observe { forPackage(it, packageName, startInclusive, endInclusive) }
}

/** Which notification was already posted on which day (no notification is ever posted twice). */
class NotificationLedgerDao internal constructor(private val database: ClarityDatabase) {

    /** Records (kind, day); true when it was not recorded before. Call inside [ClarityDatabase.write]. */
    fun tryClaim(db: SupportSQLiteDatabase, kind: NotificationKind, day: LocalDate): Boolean {
        val values = ContentValues(2).apply {
            put("kind", codeOf(kind))
            put("epoch_day", day.toEpochDay())
        }
        // CONFLICT_IGNORE returns -1 when the primary key already exists.
        return db.insert(Schema.LEDGER_TABLE, SQLiteDatabase.CONFLICT_IGNORE, values) != -1L
    }

    /** Deletes entries on or before [beforeInclusive]. */
    fun deleteOnOrBefore(db: SupportSQLiteDatabase, beforeInclusive: LocalDate): Int =
        db.delete(Schema.LEDGER_TABLE, "epoch_day <= ?", arrayOf<Any?>(beforeInclusive.toEpochDay()))

    /** Deletes entries before [cutoff] (exclusive); used by retention. */
    fun deleteBefore(db: SupportSQLiteDatabase, cutoff: LocalDate): Int =
        db.delete(Schema.LEDGER_TABLE, "epoch_day < ?", arrayOf<Any?>(cutoff.toEpochDay()))

    companion object {
        /**
         * Stored codes are explicit and stable (never the enum ordinal): GOAL_SCREEN_TIME=1, GOAL_UNLOCKS=2,
         * BEDTIME_REMINDER=3, WEEKLY_REPORT=4.
         */
        fun codeOf(kind: NotificationKind): Int = when (kind) {
            NotificationKind.GOAL_SCREEN_TIME -> 1
            NotificationKind.GOAL_UNLOCKS -> 2
            NotificationKind.BEDTIME_REMINDER -> 3
            NotificationKind.WEEKLY_REPORT -> 4
        }
    }
}

/** Bulk read and replace of all history for the encrypted backup. */
class BackupDao internal constructor(private val database: ClarityDatabase) {

    /** Everything a backup contains, read with the given handle (use inside [ClarityDatabase.readSnapshot]). */
    fun readAll(db: SupportSQLiteDatabase, createdAtMs: Long): BackupData {
        val sessions = db.query("SELECT start_ms, end_ms FROM screen_session ORDER BY start_ms ASC").use { c ->
            val out = ArrayList<ScreenSession>(c.count)
            while (c.moveToNext()) out.add(ScreenSession(c.getLong(0), c.getLong(1)))
            out
        }
        val unlocks = db.query("SELECT ts_ms FROM unlock ORDER BY ts_ms ASC").use { c ->
            val out = ArrayList<Long>(c.count)
            while (c.moveToNext()) out.add(c.getLong(0))
            out
        }
        return BackupData(
            createdAtMs = createdAtMs,
            dailyStats = database.dailyStats.getAll(db),
            sessions = sessions,
            unlockTimesMs = unlocks,
            sleepWindows = database.sleepWindows.getAll(db),
            appDaily = database.appDaily.getAll(db),
        )
    }

    /**
     * Replaces screen_session, daily_stats, unlock, sleep_window and app_daily by [data]. Must run inside
     * [ClarityDatabase.write] so a failure rolls everything back. Meta (cursors, coverage) is left to the caller.
     */
    fun replaceAll(db: SupportSQLiteDatabase, data: BackupData) {
        listOf(
            Schema.SESSION_TABLE, Schema.DAILY_TABLE, Schema.UNLOCK_TABLE, Schema.SLEEP_TABLE, Schema.APP_DAILY_TABLE,
        ).forEach { db.delete(it, null, null) }

        data.sessions.forEach { s ->
            val values = ContentValues(2).apply {
                put("start_ms", s.startMs)
                put("end_ms", s.endMs)
            }
            db.insert(Schema.SESSION_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        }
        data.unlockTimesMs.forEach { ts ->
            val values = ContentValues(1).apply { put("ts_ms", ts) }
            db.insert(Schema.UNLOCK_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        }
        database.dailyStats.upsertAll(db, data.dailyStats)
        data.sleepWindows.forEach { database.sleepWindows.put(db, it) }
        data.appDaily.forEach { r ->
            val values = ContentValues(4).apply {
                put("epoch_day", r.date.toEpochDay())
                put("package_name", r.packageName)
                put("foreground_ms", r.foregroundMs)
                put("first_after_unlock", r.firstAfterUnlockCount)
            }
            db.insert(Schema.APP_DAILY_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
        }
    }
}
