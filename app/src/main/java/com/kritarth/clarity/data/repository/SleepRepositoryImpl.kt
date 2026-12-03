package com.kritarth.clarity.data.repository

import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.repository.SleepRepository
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Sleep windows backed by the encrypted database. A user correction is stored with [SleepSource.USER], is never
 * overwritten by re-estimation, and immediately updates that day's wake time.
 */
class SleepRepositoryImpl(
    private val database: ClarityDatabase,
    private val aggregator: DayAggregator,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) : SleepRepository {

    override fun observeSleep(nightEndingOn: LocalDate): Flow<SleepWindow?> =
        database.sleepWindows.observe(nightEndingOn)

    override fun observeSleepRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<SleepWindow>> =
        database.sleepWindows.observeRange(startInclusive, endInclusive)

    override suspend fun setUserSleep(nightEndingOn: LocalDate, startMs: Long, endMs: Long) {
        require(endMs > startMs) { "Sleep end ($endMs) must be after start ($startMs)" }
        val window = SleepWindow(nightEndingOn, startMs, endMs, SleepSource.USER)
        database.write { db ->
            database.sleepWindows.put(db, window)
            refreshDayIfStored(db, nightEndingOn)
        }
    }

    override suspend fun clearUserSleep(nightEndingOn: LocalDate) {
        database.write { db ->
            if (database.sleepWindows.deleteUserCorrection(db, nightEndingOn)) {
                val coverage = aggregator.coverageStartMs(db)
                if (coverage != null) {
                    aggregator.reestimateNight(db, nightEndingOn, nowMs(), coverage)
                }
                refreshDayIfStored(db, nightEndingOn)
            }
        }
    }

    /** Recomputes the day's wake time, but only when the day already has a stored row (no invented days). */
    private fun refreshDayIfStored(db: androidx.sqlite.db.SupportSQLiteDatabase, date: LocalDate) {
        val coverage = aggregator.coverageStartMs(db) ?: return
        if (database.dailyStats.get(db, date) != null) {
            aggregator.recomputeDay(db, date, nowMs(), coverage)
        }
    }
}
