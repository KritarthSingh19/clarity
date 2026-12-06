package com.kritarth.clarity.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Totals over the days with data of one week. Averages divide by [daysWithData]. */
data class WeekTotals(
    val totalScreenMs: Long,
    val averageScreenMs: Long,
    val totalUnlocks: Int,
    val averageUnlocks: Int,
    val daysWithData: Int,
)

/** A highlighted day of the week. */
data class DayHighlight(
    val date: LocalDate,
    val screenTimeMs: Long,
    val unlockCount: Int,
)

/**
 * Summary of Monday..Sunday ([weekStart]..[weekEnd]). Only days with data count. Best day = least screen time,
 * worst day = most screen time (both null with fewer than 2 days with data). Changes compare daily averages
 * with the previous week.
 */
data class WeeklyReport(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val totals: WeekTotals,
    val bestDay: DayHighlight?,
    val worstDay: DayHighlight?,
    val averageSleepMs: Long?,
    val goalStreaks: GoalStreaks,
    val previousWeek: WeekTotals?,
) {
    init {
        require(weekEnd == weekStart.plusDays(6)) { "A report covers exactly 7 days" }
        require(weekEnd.dayOfWeek == NOTIFY_DAY) { "A report week ends on a Sunday" }
    }

    /** Change of the average daily screen time versus the previous week, in percent (+ = more), or null. */
    val screenTimeChangePercent: Int?
        get() = changePercent(totals.averageScreenMs, previousWeek?.averageScreenMs)

    /** Change of the average daily unlocks versus the previous week, in percent (+ = more), or null. */
    val unlocksChangePercent: Int?
        get() = changePercent(totals.averageUnlocks.toLong(), previousWeek?.averageUnlocks?.toLong())

    companion object {
        val NOTIFY_DAY: DayOfWeek = DayOfWeek.SUNDAY

        /** Local time of the Sunday-evening notification. */
        val NOTIFY_TIME: LocalTime = LocalTime.of(18, 0)

        /** The Sunday that ends the most recent report week at or before [today]. */
        fun latestWeekEnd(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(NOTIFY_DAY))

        private fun changePercent(current: Long, previous: Long?): Int? {
            if (previous == null || previous <= 0L) return null
            return Math.round((current - previous) * 100.0 / previous).toInt()
        }
    }
}

/** One plain-language observation. Each carries the numbers behind it so the UI can explain them. */
sealed interface Insight {
    /** Stable id for list keys. */
    val id: String

    /** The hour of day (0..23) with the most unlocks: [unlocksInHour] of [totalUnlocks] over [days] days. */
    data class PeakUnlockHour(
        val hour: Int,
        val unlocksInHour: Int,
        val totalUnlocks: Int,
        val days: Int,
    ) : Insight {
        override val id: String get() = "peak_unlock_hour"
    }

    /** Average screen time on weekdays (Mon-Fri) versus weekends (Sat-Sun), days with data only. */
    data class WeekdayVsWeekend(
        val weekdayAverageMs: Long,
        val weekendAverageMs: Long,
        val weekdayDays: Int,
        val weekendDays: Int,
    ) : Insight {
        override val id: String get() = "weekday_vs_weekend"
    }

    /** The app that was the first one opened after an unlock most often: [count] of [totalUnlocksWithApp]. */
    data class FollowingApp(
        val packageName: String,
        val count: Int,
        val totalUnlocksWithApp: Int,
        val days: Int,
    ) : Insight {
        override val id: String get() = "following_app"
    }
}

/**
 * Insights over the last [windowDays] days. [daysOfData] counts days with data in that window; [insights] is
 * empty while [daysOfData] < [MIN_DAYS_OF_DATA], and the UI then shows the "needs more days" hint instead.
 */
data class InsightsReport(
    val windowDays: Int,
    val daysOfData: Int,
    val insights: List<Insight>,
) {
    val isAvailable: Boolean get() = daysOfData >= MIN_DAYS_OF_DATA

    companion object {
        const val MIN_DAYS_OF_DATA = 7
        const val WINDOW_DAYS = 30

        val EMPTY = InsightsReport(WINDOW_DAYS, 0, emptyList())
    }
}
