package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.DayHighlight
import com.kritarth.clarity.domain.model.GoalStreaks
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.WeekTotals
import com.kritarth.clarity.domain.model.WeeklyReport
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Builds the weekly report card from stored days. Pure Kotlin; only days with data count. */
class WeeklyReportCalculator {

    /** Monday of the report week that ends on [weekEnd]. */
    fun weekStart(weekEnd: LocalDate): LocalDate = weekEnd.minusDays(6)

    /**
     * @param weekEnd a Sunday.
     * @param days stored days; those from the previous week's Monday through [weekEnd] are used.
     * @param sleep sleep windows; those of nights ending Monday..Sunday of the report week are averaged.
     * @return null when the week has no day with data at all.
     */
    fun compute(
        weekEnd: LocalDate,
        days: List<DailyStats>,
        sleep: List<SleepWindow>,
        goalStreaks: GoalStreaks,
    ): WeeklyReport? {
        require(weekEnd.dayOfWeek == WeeklyReport.NOTIFY_DAY) { "A report week ends on a Sunday, got $weekEnd" }
        val start = weekStart(weekEnd)
        val thisWeek = days.filter { inRange(it.date, start, weekEnd) && it.hasData }.sortedBy { it.date }
        if (thisWeek.isEmpty()) return null

        val previousStart = start.minusDays(7)
        val previousEnd = start.minusDays(1)
        val previous = days.filter { inRange(it.date, previousStart, previousEnd) && it.hasData }

        val weekSleep = sleep.filter { inRange(it.nightEndingOn, start, weekEnd) }
        val averageSleep = if (weekSleep.isEmpty()) null else
            (weekSleep.sumOf { it.durationMs }.toDouble() / weekSleep.size).roundToLong()

        // Best = least screen time, worst = most; the earliest day wins ties. Needs at least two days to compare.
        val best = if (thisWeek.size >= 2) thisWeek.minByOrNull { it.screenTimeMs }?.toHighlight() else null
        val worst = if (thisWeek.size >= 2) thisWeek.maxByOrNull { it.screenTimeMs }?.toHighlight() else null

        return WeeklyReport(
            weekStart = start,
            weekEnd = weekEnd,
            totals = totals(thisWeek),
            bestDay = best,
            worstDay = worst,
            averageSleepMs = averageSleep,
            goalStreaks = goalStreaks,
            previousWeek = if (previous.isEmpty()) null else totals(previous),
        )
    }

    private fun totals(daysWithData: List<DailyStats>): WeekTotals {
        val totalScreen = daysWithData.sumOf { it.screenTimeMs }
        val totalUnlocks = daysWithData.sumOf { it.unlockCount }
        val count = daysWithData.size
        return WeekTotals(
            totalScreenMs = totalScreen,
            averageScreenMs = (totalScreen.toDouble() / count).roundToLong(),
            totalUnlocks = totalUnlocks,
            averageUnlocks = (totalUnlocks.toDouble() / count).roundToInt(),
            daysWithData = count,
        )
    }

    private fun DailyStats.toHighlight() = DayHighlight(date, screenTimeMs, unlockCount)

    private fun inRange(date: LocalDate, start: LocalDate, end: LocalDate) = !date.isBefore(start) && !date.isAfter(end)
}
