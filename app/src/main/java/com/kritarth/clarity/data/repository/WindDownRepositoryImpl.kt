package com.kritarth.clarity.data.repository

import androidx.sqlite.db.SupportSQLiteDatabase
import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.domain.model.AfterBedtimeUsage
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.WellbeingSettings
import com.kritarth.clarity.domain.repository.WellbeingSettingsRepository
import com.kritarth.clarity.domain.repository.WindDownRepository
import com.kritarth.clarity.domain.usecase.AfterBedtimeCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime

/**
 * "Phone used after bedtime" from the stored sessions and unlocks and the effective sleep window of each night
 * (a user correction wins over the estimate). Emits null / an empty list while bedtime wind-down is off. A night
 * counts as having data when its bedtime has passed and a day row is stored for the evening or the morning.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WindDownRepositoryImpl(
    private val database: ClarityDatabase,
    private val settings: WellbeingSettingsRepository,
    private val calculator: AfterBedtimeCalculator = AfterBedtimeCalculator(),
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) : WindDownRepository {

    private val bedtime: Flow<LocalTime?> = settings.settings
        .map { s: WellbeingSettings -> if (s.bedtime.enabled) s.bedtime.bedtime else null }
        .distinctUntilChanged()

    override fun observeAfterBedtime(nightEndingOn: LocalDate): Flow<AfterBedtimeUsage?> =
        bedtime.flatMapLatest { time ->
            if (time == null) flowOf(null) else database.observe { db -> night(db, nightEndingOn, time) }
        }.distinctUntilChanged()

    override fun observeAfterBedtimeRange(
        startInclusive: LocalDate,
        endInclusive: LocalDate,
    ): Flow<List<AfterBedtimeUsage>> =
        bedtime.flatMapLatest { time ->
            if (time == null) {
                flowOf(emptyList())
            } else {
                database.observe { db ->
                    generateSequence(startInclusive) { it.plusDays(1) }
                        .takeWhile { !it.isAfter(endInclusive) }
                        .mapNotNull { night(db, it, time) }
                        .toList()
                }
            }
        }.distinctUntilChanged()

    private fun night(db: SupportSQLiteDatabase, nightEndingOn: LocalDate, bedtime: LocalTime): AfterBedtimeUsage? {
        val from = calculator.bedtimeMs(nightEndingOn, bedtime)
        if (from >= nowMs()) return null // the night has not started yet
        val hasData = database.dailyStats.get(db, nightEndingOn.minusDays(1)) != null ||
            database.dailyStats.get(db, nightEndingOn) != null
        if (!hasData) return null

        val windowEnd = database.sleepWindows.get(db, nightEndingOn)?.endMs
        val until = calculator.untilMs(from, windowEnd)
        val sessions: List<ScreenSession> = database.sessions.overlapping(db, from, until)
        val unlocks = database.unlocks.timestamps(db, from, until)
        return calculator.compute(nightEndingOn, bedtime, windowEnd, sessions, unlocks)
    }
}
