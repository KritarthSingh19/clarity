package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.Insight
import com.kritarth.clarity.domain.model.InsightsReport
import java.time.DayOfWeek
import kotlin.math.roundToLong

/**
 * Plain-language observations over the last [InsightsReport.WINDOW_DAYS] days. Pure Kotlin. Returns no insight
 * at all while fewer than [InsightsReport.MIN_DAYS_OF_DATA] days have data. Each insight carries its numbers.
 *
 * - Peak unlock hour: hour with the most unlocks (ties choose the earlier hour); needs [MIN_UNLOCKS_FOR_PEAK] unlocks.
 * - Weekday versus weekend: average screen time Mon-Fri and Sat-Sun over days with data; needs 2 days of each.
 * - Following app: the package most often first after an unlock; needs [MIN_ATTRIBUTED_UNLOCKS] attributed unlocks.
 */
class InsightsCalculator {

    /**
     * @param days the stored days of the window (empty days may be included; only days with data count).
     * @param apps per-app rows of the same window.
     */
    fun compute(days: List<DailyStats>, apps: List<AppDayUsage>): InsightsReport {
        val withData = days.filter { it.hasData }
        val daysOfData = withData.size
        if (daysOfData < InsightsReport.MIN_DAYS_OF_DATA) {
            return InsightsReport(InsightsReport.WINDOW_DAYS, daysOfData, emptyList())
        }
        val insights = listOfNotNull(
            peakUnlockHour(withData),
            weekdayVsWeekend(withData),
            followingApp(apps, daysOfData),
        )
        return InsightsReport(InsightsReport.WINDOW_DAYS, daysOfData, insights)
    }

    private fun peakUnlockHour(withData: List<DailyStats>): Insight.PeakUnlockHour? {
        val perHour = IntArray(DailyStats.HOURS_PER_DAY)
        withData.forEach { day -> day.hourlyUnlocks.forEachIndexed { hour, count -> perHour[hour] += count } }
        val total = perHour.sum()
        if (total < MIN_UNLOCKS_FOR_PEAK) return null
        var peak = 0
        for (hour in perHour.indices) if (perHour[hour] > perHour[peak]) peak = hour // strict: earlier hour wins ties
        return Insight.PeakUnlockHour(hour = peak, unlocksInHour = perHour[peak], totalUnlocks = total, days = withData.size)
    }

    private fun weekdayVsWeekend(withData: List<DailyStats>): Insight.WeekdayVsWeekend? {
        val weekend = withData.filter { it.date.dayOfWeek == DayOfWeek.SATURDAY || it.date.dayOfWeek == DayOfWeek.SUNDAY }
        val weekday = withData.filter { it !in weekend }
        if (weekday.size < MIN_DAYS_PER_KIND || weekend.size < MIN_DAYS_PER_KIND) return null
        return Insight.WeekdayVsWeekend(
            weekdayAverageMs = average(weekday),
            weekendAverageMs = average(weekend),
            weekdayDays = weekday.size,
            weekendDays = weekend.size,
        )
    }

    private fun followingApp(apps: List<AppDayUsage>, daysOfData: Int): Insight.FollowingApp? {
        val perPackage = HashMap<String, Int>()
        apps.forEach { day ->
            day.apps.forEach { if (it.firstAfterUnlockCount > 0) perPackage.merge(it.packageName, it.firstAfterUnlockCount, Int::plus) }
        }
        val total = perPackage.values.sum()
        if (total < MIN_ATTRIBUTED_UNLOCKS) return null
        val top = perPackage.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).first()
        return Insight.FollowingApp(packageName = top.key, count = top.value, totalUnlocksWithApp = total, days = daysOfData)
    }

    private fun average(days: List<DailyStats>): Long = (days.sumOf { it.screenTimeMs }.toDouble() / days.size).roundToLong()

    companion object {
        const val MIN_UNLOCKS_FOR_PEAK = 20
        const val MIN_DAYS_PER_KIND = 2
        const val MIN_ATTRIBUTED_UNLOCKS = 10
    }
}
