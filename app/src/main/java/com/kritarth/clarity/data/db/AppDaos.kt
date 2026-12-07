package com.kritarth.clarity.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kritarth.clarity.domain.model.AppDailyRow
import com.kritarth.clarity.domain.model.AppDayPoint
import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.AppTrend
import com.kritarth.clarity.domain.model.AppUsageEntry
import com.kritarth.clarity.domain.model.NotificationKind
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/*
 * v1.1 DAOs (schema version 2). Same conventions as Daos.kt: `xxx(db, ...)` are blocking building blocks for
 * ClarityDatabase.read/write, suspend functions and Flows are main-safe.
 */

/** Per-app daily rows: foreground time and "first app after unlock" counts. */
class AppDailyDao internal constructor(private val database: ClarityDatabase) {

    /**
     * Replaces every row of the inclusive day range by [rows] (rows outside the range are rejected so a bug cannot
     * silently rewrite other days). Returns the number of rows inserted.
     */
    fun replaceDays(
        db: SupportSQLiteDatabase,
        startInclusive: LocalDate,
        endInclusive: LocalDate,
        rows: List<AppDailyRow>,
    ): Int {
        val first = startInclusive.toEpochDay()
        val last = endInclusive.toEpochDay()
        db.delete(Schema.APP_DAILY_TABLE, "epoch_day >= ? AND epoch_day <= ?", arrayOf<Any?>(first, last))
        rows.forEach { row ->
            val day = row.date.toEpochDay()
            require(day in first..last) { "App row for ${row.date} is outside the replaced range" }
            insert(db, row)
        }
        return rows.size
    }

    /** Inserts or replaces one row. */
    fun upsert(db: SupportSQLiteDatabase, row: AppDailyRow) = insert(db, row)

    /** Deletes every row (restore). */
    fun deleteAll(db: SupportSQLiteDatabase): Int = db.delete(Schema.APP_DAILY_TABLE, null, null)

    /** Inserts rows into an (emptied) table (restore); duplicates of (day, package) keep the last one. */
    fun insertAll(db: SupportSQLiteDatabase, rows: List<AppDailyRow>) {
        rows.forEach { insert(db, it) }
    }

    /** Deletes rows of days before [cutoff] (exclusive). */
    fun deleteBefore(db: SupportSQLiteDatabase, cutoff: LocalDate): Int =
        db.delete(Schema.APP_DAILY_TABLE, "epoch_day < ?", arrayOf<Any?>(cutoff.toEpochDay()))

    /** Apps of one day, most foreground time first, ties by package name. Empty when nothing is stored. */
    fun getDay(db: SupportSQLiteDatabase, date: LocalDate): AppDayUsage =
        AppDayUsage(date, readEntries(db, date.toEpochDay(), date.toEpochDay())[date.toEpochDay()].orEmpty())

    /** One [AppDayUsage] per day of the inclusive range, oldest first, empty days filled in. */
    fun getRange(db: SupportSQLiteDatabase, startInclusive: LocalDate, endInclusive: LocalDate): List<AppDayUsage> {
        if (endInclusive.isBefore(startInclusive)) return emptyList()
        val byDay = readEntries(db, startInclusive.toEpochDay(), endInclusive.toEpochDay())
        val out = ArrayList<AppDayUsage>()
        var day = startInclusive
        while (!day.isAfter(endInclusive)) {
            out.add(AppDayUsage(day, byDay[day.toEpochDay()].orEmpty()))
            day = day.plusDays(1)
        }
        return out
    }

    /** The last [AppTrend.DAYS] days ending at [endInclusive] for [packageName]; missing days are zero. */
    fun getTrend(db: SupportSQLiteDatabase, packageName: String, endInclusive: LocalDate): AppTrend {
        val start = endInclusive.minusDays((AppTrend.DAYS - 1).toLong())
        val byDay = HashMap<Long, AppDayPoint>()
        db.query(
            "SELECT epoch_day, foreground_ms, first_after_unlock FROM app_daily " +
                "WHERE package_name = ? AND epoch_day >= ? AND epoch_day <= ?",
            arrayOf<Any?>(packageName, start.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c ->
            while (c.moveToNext()) {
                val date = LocalDate.ofEpochDay(c.getLong(0))
                byDay[c.getLong(0)] = AppDayPoint(date, c.getLong(1), c.getInt(2))
            }
        }
        val days = (0 until AppTrend.DAYS).map { offset ->
            val date = start.plusDays(offset.toLong())
            byDay[date.toEpochDay()] ?: AppDayPoint(date, 0L, 0)
        }
        return AppTrend(packageName, days)
    }

    /** Raw rows of the inclusive range, ordered by day then package (insights calculation). */
    fun getRows(db: SupportSQLiteDatabase, startInclusive: LocalDate, endInclusive: LocalDate): List<AppDailyRow> =
        db.query(
            "SELECT epoch_day, package_name, foreground_ms, first_after_unlock FROM app_daily " +
                "WHERE epoch_day >= ? AND epoch_day <= ? ORDER BY epoch_day ASC, package_name ASC",
            arrayOf<Any?>(startInclusive.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c -> readRows(c) }

    /** Every stored row (backup export). */
    fun getAll(db: SupportSQLiteDatabase): List<AppDailyRow> =
        db.query(
            "SELECT epoch_day, package_name, foreground_ms, first_after_unlock FROM app_daily " +
                "ORDER BY epoch_day ASC, package_name ASC",
        ).use { c -> readRows(c) }

    /** Distinct packages with a row in the inclusive range: the only packages whose names/icons get resolved. */
    fun packagesIn(db: SupportSQLiteDatabase, startInclusive: LocalDate, endInclusive: LocalDate): List<String> =
        db.query(
            "SELECT DISTINCT package_name FROM app_daily WHERE epoch_day >= ? AND epoch_day <= ? " +
                "ORDER BY package_name ASC",
            arrayOf<Any?>(startInclusive.toEpochDay(), endInclusive.toEpochDay()),
        ).use { c ->
            val out = ArrayList<String>(c.count)
            while (c.moveToNext()) out.add(c.getString(0))
            out
        }

    fun observeDay(date: LocalDate): Flow<AppDayUsage> = database.observe { getDay(it, date) }

    fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<AppDayUsage>> =
        database.observe { getRange(it, startInclusive, endInclusive) }

    fun observeTrend(packageName: String, endInclusive: LocalDate): Flow<AppTrend> =
        database.observe { getTrend(it, packageName, endInclusive) }

    fun observeRows(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<AppDailyRow>> =
        database.observe { getRows(it, startInclusive, endInclusive) }

    suspend fun getAllRows(): List<AppDailyRow> = database.read { getAll(it) }

    private fun insert(db: SupportSQLiteDatabase, row: AppDailyRow) {
        val values = ContentValues(4).apply {
            put("epoch_day", row.date.toEpochDay())
            put("package_name", row.packageName)
            put("foreground_ms", row.foregroundMs)
            put("first_after_unlock", row.firstAfterUnlockCount)
        }
        db.insert(Schema.APP_DAILY_TABLE, SQLiteDatabase.CONFLICT_REPLACE, values)
    }

    private fun readRows(c: android.database.Cursor): List<AppDailyRow> {
        val out = ArrayList<AppDailyRow>(c.count)
        while (c.moveToNext()) {
            out.add(AppDailyRow(LocalDate.ofEpochDay(c.getLong(0)), c.getString(1), c.getLong(2), c.getInt(3)))
        }
        return out
    }

    /** epoch_day -> entries sorted by foreground time descending, then package name. */
    private fun readEntries(db: SupportSQLiteDatabase, firstDay: Long, lastDay: Long): Map<Long, List<AppUsageEntry>> {
        val byDay = LinkedHashMap<Long, MutableList<AppUsageEntry>>()
        db.query(
            "SELECT epoch_day, package_name, foreground_ms, first_after_unlock FROM app_daily " +
                "WHERE epoch_day >= ? AND epoch_day <= ? " +
                "ORDER BY epoch_day ASC, foreground_ms DESC, package_name ASC",
            arrayOf<Any?>(firstDay, lastDay),
        ).use { c ->
            while (c.moveToNext()) {
                byDay.getOrPut(c.getLong(0)) { ArrayList() }
                    .add(AppUsageEntry(c.getString(1), c.getLong(2), c.getInt(3)))
            }
        }
        return byDay
    }
}

/**
 * Remembers which notifications were already posted. The (kind, epoch_day) primary key makes [tryClaim] atomic:
 * the first insert wins, every later one is ignored, so no notification can be posted twice.
 */
class NotificationLedgerDao internal constructor(private val database: ClarityDatabase) {

    /** Records (kind, day); true when this call recorded it, false when it already existed. */
    fun claim(db: SupportSQLiteDatabase, kind: NotificationKind, day: LocalDate): Boolean {
        val values = ContentValues(2).apply {
            put("kind", codeOf(kind))
            put("epoch_day", day.toEpochDay())
        }
        return db.insert(Schema.LEDGER_TABLE, SQLiteDatabase.CONFLICT_IGNORE, values) != -1L
    }

    fun isClaimed(db: SupportSQLiteDatabase, kind: NotificationKind, day: LocalDate): Boolean =
        db.query(
            "SELECT COUNT(*) FROM notification_ledger WHERE kind = ? AND epoch_day = ?",
            arrayOf<Any?>(codeOf(kind), day.toEpochDay()),
        ).use { c -> c.moveToFirst() && c.getInt(0) > 0 }

    /** Deletes entries of days up to and including [dayInclusive]. */
    fun pruneUpTo(db: SupportSQLiteDatabase, dayInclusive: LocalDate): Int =
        db.delete(Schema.LEDGER_TABLE, "epoch_day <= ?", arrayOf<Any?>(dayInclusive.toEpochDay()))

    /** Deletes entries of days before [cutoff] (exclusive); used by retention. */
    fun deleteBefore(db: SupportSQLiteDatabase, cutoff: LocalDate): Int =
        db.delete(Schema.LEDGER_TABLE, "epoch_day < ?", arrayOf<Any?>(cutoff.toEpochDay()))

    /** Main-safe atomic claim; see [claim]. */
    suspend fun tryClaim(kind: NotificationKind, day: LocalDate): Boolean =
        database.write { claim(it, kind, day) }

    /** Main-safe prune; see [pruneUpTo]. */
    suspend fun prune(dayInclusive: LocalDate) {
        database.write { pruneUpTo(it, dayInclusive) }
    }

    private fun codeOf(kind: NotificationKind): Int = when (kind) {
        NotificationKind.GOAL_SCREEN_TIME -> Schema.LEDGER_GOAL_SCREEN_TIME
        NotificationKind.GOAL_UNLOCKS -> Schema.LEDGER_GOAL_UNLOCKS
        NotificationKind.BEDTIME_REMINDER -> Schema.LEDGER_BEDTIME_REMINDER
        NotificationKind.WEEKLY_REPORT -> Schema.LEDGER_WEEKLY_REPORT
    }
}
