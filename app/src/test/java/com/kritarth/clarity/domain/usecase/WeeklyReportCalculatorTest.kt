package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalStreak
import com.kritarth.clarity.domain.model.GoalStreaks
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WeeklyReportCalculatorTest {

    private val calc = WeeklyReportCalculator()

    /** Sunday 2025-01-05; the report week is Monday 2024-12-30 .. Sunday 2025-01-05. */
    private val sunday = LocalDate.of(2025, 1, 5)
    private val monday = LocalDate.of(2024, 12, 30)

    private fun day(date: LocalDate, screenMs: Long = HOUR_MS, unlocks: Int = 10) =
        stats(date, screenMs, unlocks, sessions = 1)

    private fun week(start: LocalDate, screenMs: Long = HOUR_MS, unlocks: Int = 10): List<DailyStats> =
        (0..6).map { day(start.plusDays(it.toLong()), screenMs, unlocks) }

    private fun sleepOn(date: LocalDate, hours: Long) =
        SleepWindow(date, at(UTC, 2025, 1, 1) - hours * HOUR_MS, at(UTC, 2025, 1, 1), SleepSource.ESTIMATED)

    private fun report(days: List<DailyStats>, sleep: List<SleepWindow> = emptyList(), streaks: GoalStreaks = GoalStreaks.NONE) =
        calc.compute(sunday, days, sleep, streaks)

    // ---- guards ----

    @Test
    fun weekEnd_mustBeASunday() {
        assertThrows(IllegalArgumentException::class.java) {
            calc.compute(LocalDate.of(2025, 1, 6), emptyList(), emptyList(), GoalStreaks.NONE)
        }
    }

    @Test
    fun weekStart_isTheMondaySixDaysEarlier() {
        assertEquals(monday, calc.weekStart(sunday))
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
    }

    @Test
    fun noDataInTheWeek_givesNoReport_evenWithEmptyDayRows() {
        assertNull(report(emptyList()))
        assertNull(report((0..6).map { DailyStats.empty(monday.plusDays(it.toLong())) }))
        assertNull(report(week(monday.minusDays(7)))) // only the previous week has data
    }

    // ---- totals ----

    @Test
    fun totals_sumAndAverageOverDaysWithData() {
        val r = report(week(monday, screenMs = 2 * HOUR_MS, unlocks = 30))!!
        assertEquals(monday, r.weekStart)
        assertEquals(sunday, r.weekEnd)
        assertEquals(14 * HOUR_MS, r.totals.totalScreenMs)
        assertEquals(2 * HOUR_MS, r.totals.averageScreenMs)
        assertEquals(210, r.totals.totalUnlocks)
        assertEquals(30, r.totals.averageUnlocks)
        assertEquals(7, r.totals.daysWithData)
    }

    @Test
    fun emptyDays_doNotDragTheAverageDown() {
        val days = listOf(day(monday, 4 * HOUR_MS, 40), DailyStats.empty(monday.plusDays(1)), day(monday.plusDays(2), 2 * HOUR_MS, 20))
        val r = report(days)!!
        assertEquals(2, r.totals.daysWithData)
        assertEquals(3 * HOUR_MS, r.totals.averageScreenMs)
        assertEquals(30, r.totals.averageUnlocks)
    }

    @Test
    fun averages_roundHalfUp() {
        val days = listOf(day(monday, screenMs = 1, unlocks = 1), day(monday.plusDays(1), screenMs = 2, unlocks = 2))
        val r = report(days)!!
        assertEquals(2L, r.totals.averageScreenMs) // 1.5 -> 2
        assertEquals(2, r.totals.averageUnlocks) // 1.5 -> 2
        assertEquals(3L, r.totals.totalScreenMs)
    }

    @Test
    fun daysOutsideTheWeek_areIgnored() {
        val days = week(monday) + day(sunday.plusDays(1), 20 * HOUR_MS, 500) + day(monday.minusDays(15), 20 * HOUR_MS, 500)
        val r = report(days)!!
        assertEquals(7 * HOUR_MS, r.totals.totalScreenMs)
        assertEquals(7, r.totals.daysWithData)
    }

    // ---- best / worst ----

    @Test
    fun bestIsLeastScreenTime_worstIsMost() {
        val days = listOf(
            day(monday, 3 * HOUR_MS, 30),
            day(monday.plusDays(1), HOUR_MS, 12),
            day(monday.plusDays(2), 5 * HOUR_MS, 55),
        )
        val r = report(days)!!
        assertEquals(monday.plusDays(1), r.bestDay!!.date)
        assertEquals(HOUR_MS, r.bestDay!!.screenTimeMs)
        assertEquals(12, r.bestDay!!.unlockCount)
        assertEquals(monday.plusDays(2), r.worstDay!!.date)
        assertEquals(55, r.worstDay!!.unlockCount)
    }

    @Test
    fun tiesGoToTheEarliestDay() {
        val r = report(week(monday))!!
        assertEquals(monday, r.bestDay!!.date)
        assertEquals(monday, r.worstDay!!.date)
    }

    @Test
    fun aSingleDayHasNoBestOrWorst() {
        val r = report(listOf(day(monday.plusDays(3))))!!
        assertNull(r.bestDay)
        assertNull(r.worstDay)
        assertEquals(1, r.totals.daysWithData)
    }

    @Test
    fun aDayWithNoDataCanNeverBeTheBestDay() {
        val days = listOf(DailyStats.empty(monday), day(monday.plusDays(1), 2 * HOUR_MS), day(monday.plusDays(2), 3 * HOUR_MS))
        assertEquals(monday.plusDays(1), report(days)!!.bestDay!!.date)
    }

    // ---- previous week ----

    @Test
    fun changeVersusThePreviousWeek_isInPercentOfTheDailyAverage() {
        val days = week(monday, screenMs = 90 * MINUTE_MS, unlocks = 30) + week(monday.minusDays(7), screenMs = 60 * MINUTE_MS, unlocks = 40)
        val r = report(days)!!
        assertEquals(60 * MINUTE_MS, r.previousWeek!!.averageScreenMs)
        assertEquals(50, r.screenTimeChangePercent)
        assertEquals(-25, r.unlocksChangePercent)
    }

    @Test
    fun changeIsRoundedToAWholePercent() {
        val days = week(monday, screenMs = 1125) + week(monday.minusDays(7), screenMs = 1000)
        assertEquals(13, report(days)!!.screenTimeChangePercent) // 12.5 -> 13
    }

    @Test
    fun noPreviousWeek_meansNoChange() {
        val r = report(week(monday))!!
        assertNull(r.previousWeek)
        assertNull(r.screenTimeChangePercent)
        assertNull(r.unlocksChangePercent)
    }

    @Test
    fun previousWeekWithZeroAverage_cannotProduceAChange() {
        val previous = week(monday.minusDays(7), screenMs = 0L, unlocks = 5) // unlocks only: has data, 0 screen time
        val r = report(week(monday) + previous)!!
        assertNotNull(r.previousWeek)
        assertNull(r.screenTimeChangePercent)
        assertEquals(100, r.unlocksChangePercent) // 10 vs 5 unlocks
    }

    @Test
    fun previousWeekOnlyUsesTheSevenDaysBeforeTheReportWeek() {
        val days = week(monday, screenMs = HOUR_MS) +
            day(monday.minusDays(8), 10 * HOUR_MS) + // too old
            day(monday.minusDays(7), 2 * HOUR_MS)
        val r = report(days)!!
        assertEquals(1, r.previousWeek!!.daysWithData)
        assertEquals(2 * HOUR_MS, r.previousWeek!!.totalScreenMs)
        assertEquals(-50, r.screenTimeChangePercent)
    }

    // ---- sleep and streaks ----

    @Test
    fun averageSleep_usesNightsEndingInTheReportWeek() {
        val sleep = listOf(
            sleepOn(monday, 6),
            sleepOn(sunday, 8),
            sleepOn(monday.minusDays(1), 12), // night ending on the Sunday before: outside
            sleepOn(sunday.plusDays(1), 12), // outside
        )
        assertEquals(7 * HOUR_MS, report(week(monday), sleep)!!.averageSleepMs)
    }

    @Test
    fun noSleepData_meansNoAverage() {
        assertNull(report(week(monday))!!.averageSleepMs)
    }

    @Test
    fun goalStreaks_arePassedThrough() {
        val streaks = GoalStreaks(GoalStreak(GoalKind.SCREEN_TIME, 3, 5), null)
        assertEquals(streaks, report(week(monday), streaks = streaks)!!.goalStreaks)
    }

    // ---- WeeklyReport model ----

    @Test
    fun latestWeekEnd_isTheMostRecentSundayAtOrBeforeToday() {
        assertEquals(sunday, WeeklyReport.latestWeekEnd(sunday))
        assertEquals(sunday, WeeklyReport.latestWeekEnd(LocalDate.of(2025, 1, 8)))
        assertEquals(sunday, WeeklyReport.latestWeekEnd(LocalDate.of(2025, 1, 11)))
        assertEquals(LocalDate.of(2024, 12, 29), WeeklyReport.latestWeekEnd(LocalDate.of(2025, 1, 4)))
        assertTrue(WeeklyReport.NOTIFY_TIME.hour == 18 && WeeklyReport.NOTIFY_TIME.minute == 0)
    }

    @Test
    fun report_mustCoverExactlySevenDaysEndingOnASunday() {
        val totals = report(week(monday))!!.totals
        assertThrows(IllegalArgumentException::class.java) {
            WeeklyReport(monday, sunday.minusDays(1), totals, null, null, null, GoalStreaks.NONE, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WeeklyReport(monday.plusDays(1), sunday.plusDays(1), totals, null, null, null, GoalStreaks.NONE, null)
        }
    }
}
