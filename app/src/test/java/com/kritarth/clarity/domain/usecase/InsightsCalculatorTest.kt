package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.AppUsageEntry
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.Insight
import com.kritarth.clarity.domain.model.InsightsReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InsightsCalculatorTest {

    private val calc = InsightsCalculator()

    /** Monday 2025-01-06. */
    private val monday = LocalDate.of(2025, 1, 6)

    private fun day(
        date: LocalDate,
        screenMs: Long = HOUR_MS,
        hourly: Map<Int, Int> = emptyMap(),
    ): DailyStats {
        val unlocks = List(24) { hourly[it] ?: 0 }
        return DailyStats.empty(date).copy(
            unlockCount = unlocks.sum().coerceAtLeast(1),
            screenTimeMs = screenMs,
            sessionCount = 1,
            hourlyUnlocks = unlocks,
        )
    }

    private fun week(hourly: Map<Int, Int> = emptyMap(), weekdayMs: Long = HOUR_MS, weekendMs: Long = HOUR_MS) =
        (0..6).map { day(monday.plusDays(it.toLong()), if (it >= 5) weekendMs else weekdayMs, hourly) }

    private fun apps(date: LocalDate, vararg entries: Pair<String, Int>) =
        AppDayUsage(date, entries.map { AppUsageEntry(it.first, 0L, it.second) })

    // ---- availability ----

    @Test
    fun fewerThanSevenDaysOfData_giveNoInsights() {
        val days = week(mapOf(9 to 5)).take(6)
        val report = calc.compute(days, emptyList())
        assertEquals(6, report.daysOfData)
        assertTrue(report.insights.isEmpty())
        assertFalse(report.isAvailable)
        assertEquals(InsightsReport.WINDOW_DAYS, report.windowDays)
    }

    @Test
    fun daysWithoutData_doNotCountTowardsTheSeven() {
        val days = week(mapOf(9 to 5)).take(6) + DailyStats.empty(monday.plusDays(10))
        val report = calc.compute(days, emptyList())
        assertEquals(6, report.daysOfData)
        assertTrue(report.insights.isEmpty())
    }

    @Test
    fun exactlySevenDays_areEnough() {
        val report = calc.compute(week(mapOf(9 to 5)), emptyList())
        assertTrue(report.isAvailable)
        assertEquals(7, report.daysOfData)
        assertFalse(report.insights.isEmpty())
    }

    @Test
    fun noDays_isTheEmptyReport() {
        val report = calc.compute(emptyList(), emptyList())
        assertEquals(0, report.daysOfData)
        assertTrue(report.insights.isEmpty())
        assertEquals(InsightsReport.EMPTY, report)
    }

    // ---- peak unlock hour ----

    @Test
    fun peakUnlockHour_carriesItsNumbers() {
        val report = calc.compute(week(mapOf(9 to 3, 20 to 1)), emptyList())
        val peak = report.insights.filterIsInstance<Insight.PeakUnlockHour>().single()
        assertEquals(9, peak.hour)
        assertEquals(21, peak.unlocksInHour)
        assertEquals(28, peak.totalUnlocks)
        assertEquals(7, peak.days)
        assertEquals("peak_unlock_hour", peak.id)
    }

    @Test
    fun peakUnlockHour_tieGoesToTheEarlierHour() {
        val peak = calc.compute(week(mapOf(14 to 2, 8 to 2)), emptyList()).insights.filterIsInstance<Insight.PeakUnlockHour>().single()
        assertEquals(8, peak.hour)
        assertEquals(14, peak.unlocksInHour)
    }

    @Test
    fun peakUnlockHour_needsAtLeastTwentyUnlocks() {
        val few = calc.compute(week(mapOf(9 to 1)), emptyList()) // 7 unlocks in total
        assertTrue(few.insights.filterIsInstance<Insight.PeakUnlockHour>().isEmpty())
        val enough = calc.compute(week(mapOf(9 to 3)), emptyList()) // 21 unlocks
        assertEquals(1, enough.insights.filterIsInstance<Insight.PeakUnlockHour>().size)
    }

    @Test
    fun midnightHourCanBeThePeak() {
        val peak = calc.compute(week(mapOf(0 to 4, 23 to 1)), emptyList()).insights.filterIsInstance<Insight.PeakUnlockHour>().single()
        assertEquals(0, peak.hour)
    }

    // ---- weekday vs weekend ----

    @Test
    fun weekdayVersusWeekend_averagesEachKind() {
        val report = calc.compute(week(weekdayMs = 2 * HOUR_MS, weekendMs = 4 * HOUR_MS), emptyList())
        val insight = report.insights.filterIsInstance<Insight.WeekdayVsWeekend>().single()
        assertEquals(2 * HOUR_MS, insight.weekdayAverageMs)
        assertEquals(4 * HOUR_MS, insight.weekendAverageMs)
        assertEquals(5, insight.weekdayDays)
        assertEquals(2, insight.weekendDays)
        assertEquals("weekday_vs_weekend", insight.id)
    }

    @Test
    fun weekdayVersusWeekend_needsTwoDaysOfEachKind() {
        // Monday..Saturday plus the next Monday: seven days of data but only one weekend day.
        val days = (0..5).map { day(monday.plusDays(it.toLong())) } + day(monday.plusDays(7))
        val report = calc.compute(days, emptyList())
        assertEquals(7, report.daysOfData)
        assertTrue(report.insights.filterIsInstance<Insight.WeekdayVsWeekend>().isEmpty())
    }

    @Test
    fun weekdayVersusWeekend_ignoresDaysWithoutData() {
        val days = week(weekdayMs = 2 * HOUR_MS, weekendMs = 3 * HOUR_MS) +
            DailyStats.empty(monday.plusDays(7)) + DailyStats.empty(monday.plusDays(12))
        val insight = calc.compute(days, emptyList()).insights.filterIsInstance<Insight.WeekdayVsWeekend>().single()
        assertEquals(5, insight.weekdayDays)
        assertEquals(2, insight.weekendDays)
    }

    // ---- following app ----

    @Test
    fun followingApp_isTheMostCommonFirstAppAfterUnlock() {
        val appRows = listOf(
            apps(monday, "com.chat" to 5, "com.mail" to 2),
            apps(monday.plusDays(1), "com.chat" to 4, "com.mail" to 2),
        )
        val insight = calc.compute(week(), appRows).insights.filterIsInstance<Insight.FollowingApp>().single()
        assertEquals("com.chat", insight.packageName)
        assertEquals(9, insight.count)
        assertEquals(13, insight.totalUnlocksWithApp)
        assertEquals(7, insight.days)
        assertEquals("following_app", insight.id)
    }

    @Test
    fun followingApp_tieGoesToTheAlphabeticallyFirstPackage() {
        val appRows = listOf(apps(monday, "com.zeta" to 6, "com.alpha" to 6))
        val insight = calc.compute(week(), appRows).insights.filterIsInstance<Insight.FollowingApp>().single()
        assertEquals("com.alpha", insight.packageName)
    }

    @Test
    fun followingApp_needsTenAttributedUnlocks() {
        assertTrue(calc.compute(week(), listOf(apps(monday, "com.chat" to 9))).insights.filterIsInstance<Insight.FollowingApp>().isEmpty())
        assertEquals(1, calc.compute(week(), listOf(apps(monday, "com.chat" to 10))).insights.filterIsInstance<Insight.FollowingApp>().size)
    }

    @Test
    fun followingApp_appsWithOnlyForegroundTimeDoNotCount() {
        val rows = listOf(AppDayUsage(monday, listOf(AppUsageEntry("com.video", 3 * HOUR_MS, 0), AppUsageEntry("com.chat", 0L, 12))))
        val insight = calc.compute(week(), rows).insights.filterIsInstance<Insight.FollowingApp>().single()
        assertEquals("com.chat", insight.packageName)
        assertEquals(12, insight.totalUnlocksWithApp)
    }

    @Test
    fun followingApp_absentWithoutAppRows() {
        assertNull(calc.compute(week(), emptyList()).insights.filterIsInstance<Insight.FollowingApp>().firstOrNull())
    }

    // ---- everything together ----

    @Test
    fun allInsights_appearInAStableOrder() {
        val report = calc.compute(week(mapOf(9 to 3)), listOf(apps(monday, "com.chat" to 10)))
        assertEquals(
            listOf("peak_unlock_hour", "weekday_vs_weekend", "following_app"),
            report.insights.map { it.id },
        )
    }
}
