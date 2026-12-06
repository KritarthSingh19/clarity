package com.kritarth.clarity.data.repository

import androidx.sqlite.db.SupportSQLiteDatabase
import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.usecase.DailyStatsCalculator
import com.kritarth.clarity.domain.usecase.SleepEstimator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Recomputes derived rows (sleep estimate, daily stats) of one day from the stored sessions and unlocks.
 * Every method is blocking and must be called inside [ClarityDatabase.write]/[ClarityDatabase.read], which
 * makes the whole aggregation of a sync one transaction. Recomputing is idempotent: it only reads stored
 * sessions and unlocks.
 */
class DayAggregator(
    private val database: ClarityDatabase,
    private val calculator: DailyStatsCalculator,
    private val estimator: SleepEstimator,
    private val zone: () -> ZoneId,
) {

    /** Epoch millis of the earliest event ever read, or null when no usage data has been seen yet. */
    fun coverageStartMs(db: SupportSQLiteDatabase): Long? = database.meta.get(db, META_COVERAGE_START_MS)

    /**
     * Re-estimates the night that ends on [date]. A stored user correction is never touched; a stale
     * estimate is removed when the data no longer supports one.
     */
    fun reestimateNight(db: SupportSQLiteDatabase, date: LocalDate, nowMs: Long, coverageStartMs: Long) {
        val bounds = estimator.nightBounds(date)
        val sessions = database.sessions.overlapping(db, bounds.startMs, bounds.endMs)
        val estimate = estimator.estimate(date, sessions, nowMs, coverageStartMs)
        if (estimate != null) {
            database.sleepWindows.put(db, estimate)
        } else {
            database.sleepWindows.deleteEstimate(db, date)
        }
    }

    /** Recomputes and stores the statistics of [date] (using the stored sleep window for the wake time). */
    fun recomputeDay(db: SupportSQLiteDatabase, date: LocalDate, nowMs: Long, coverageStartMs: Long): DailyStats {
        val z = zone()
        val dayStart = DailyStatsCalculator.startOfDayMs(date, z)
        val dayEnd = DailyStatsCalculator.startOfDayMs(date.plusDays(1), z)
        val sessions = database.sessions.overlapping(db, dayStart, dayEnd)
        val unlocks = database.unlocks.timestamps(db, dayStart, dayEnd)
        val window = database.sleepWindows.get(db, date)
        val today = Instant.ofEpochMilli(nowMs).atZone(z).toLocalDate()
        val complete = date.isBefore(today) && coverageStartMs <= dayStart
        val stats = calculator.compute(date, sessions, unlocks, window?.endMs, complete)
        database.dailyStats.upsert(db, stats)
        return stats
    }

    companion object {
        /** Meta key: first event timestamp the OS ever returned; nights/days before it are unknown, not empty. */
        const val META_COVERAGE_START_MS = "coverage_start_ms"

        /** Meta key: nothing before this instant is imported again (set when the user deletes all data). */
        const val META_HISTORY_FLOOR_MS = "history_floor_ms"
    }
}
