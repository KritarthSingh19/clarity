package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.TrendRange
import com.kritarth.clarity.domain.model.TrendSummary
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Aggregates a window of days into a [TrendSummary]. Pure Kotlin. Averages only count days with data. */
class TrendCalculator {

    /** The inclusive date range (oldest first) a [range] covers when it ends on [today]. */
    fun dateRange(range: TrendRange, today: LocalDate): ClosedRange<LocalDate> =
        today.minusDays((range.days - 1).toLong())..today

    /**
     * @param days exactly [TrendRange.days] entries, oldest first, ending today.
     * @param sleep sleep windows; only those of nights ending inside [days] are averaged.
     */
    fun summarize(range: TrendRange, days: List<DailyStats>, sleep: List<SleepWindow>): TrendSummary {
        require(days.size == range.days) { "Expected ${range.days} days for $range, got ${days.size}" }

        val withData = days.filter { it.hasData }
        val averageScreen = if (withData.isEmpty()) 0L else
            (withData.sumOf { it.screenTimeMs }.toDouble() / withData.size).roundToLong()
        val averageUnlocks = if (withData.isEmpty()) 0 else
            (withData.sumOf { it.unlockCount }.toDouble() / withData.size).roundToInt()

        val first = days.first().date
        val last = days.last().date
        val relevantSleep = sleep.filter { !it.nightEndingOn.isBefore(first) && !it.nightEndingOn.isAfter(last) }
        val averageSleep = if (relevantSleep.isEmpty()) null else
            (relevantSleep.sumOf { it.durationMs }.toDouble() / relevantSleep.size).roundToLong()

        val busiest = withData.maxByOrNull { it.screenTimeMs }?.date // first of equal maxima

        return TrendSummary(
            range = range,
            days = days,
            averageScreenTimeMs = averageScreen,
            averageUnlocks = averageUnlocks,
            averageSleepMs = averageSleep,
            busiestDay = busiest,
        )
    }
}
