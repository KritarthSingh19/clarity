package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.SleepConsistency
import com.kritarth.clarity.domain.model.SleepDebt
import com.kritarth.clarity.domain.model.SleepInsights
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SleepInsightsCalculatorTest {

    private val calc = SleepInsightsCalculator { UTC }
    private val end = LocalDate.of(2025, 1, 30)
    private val target = 8 * HOUR_MS

    private fun night(day: Int) = LocalDate.of(2025, 1, 1).plusDays((day - 1).toLong())

    /** Sleep for the night ending on January [day], going to bed at [bedH]:[bedM] and waking at [wakeH]:[wakeM]. */
    private fun sleep(
        day: Int,
        bedH: Int = 23,
        bedM: Int = 0,
        wakeH: Int = 7,
        wakeM: Int = 0,
        source: SleepSource = SleepSource.ESTIMATED,
    ): SleepWindow {
        val wake = at(UTC, 2025, 1, day, wakeH, wakeM)
        // Bedtime before noon is on the wake day; otherwise on the previous calendar day (day 1 -> Dec 31).
        val bedDate = if (bedH >= 12) night(day).minusDays(1) else night(day)
        val bed = at(UTC, bedDate.year, bedDate.monthValue, bedDate.dayOfMonth, bedH, bedM)
        return SleepWindow(night(day), bed, wake, source)
    }

    // ---- consistency ----

    @Test
    fun noWindows_giveEmptyInsights() {
        val result = calc.compute(emptyList(), end, target)
        assertEquals(SleepInsights.EMPTY, result)
        assertNull(result.debt)
    }

    @Test
    fun fewerThanThreeNights_haveNoConsistencyScore_butStillHaveDebtAndPoints() {
        val result = calc.compute(listOf(sleep(29), sleep(30)), end, target)
        assertNull(result.consistency7)
        assertNull(result.consistency30)
        assertEquals(2, result.regularity.size)
        assertEquals(2, result.debt!!.nights)
    }

    @Test
    fun perfectlySteadySchedule_scoresOneHundred() {
        val windows = (26..30).map { sleep(it) }
        val c = calc.compute(windows, end, target).consistency7!!
        assertEquals(100, c.score)
        assertEquals(0, c.bedtimeVariationMinutes)
        assertEquals(0, c.wakeVariationMinutes)
        assertEquals(5, c.nights)
        assertEquals(7, c.windowDays)
        assertEquals(SleepConsistency.Level.REGULAR, c.level)
    }

    @Test
    fun bedtimesEitherSideOfMidnight_areMeasuredOnOneContinuousAxis() {
        // 23:30, 00:30 and 00:00 are 330, 390 and 360 minutes after 18:00: sd = sqrt(600) = 24.5 min.
        // Treating minute-of-day naively (1410, 30, 0) would give a spread of hours instead.
        val windows = listOf(sleep(28, 23, 30), sleep(29, 0, 30), sleep(30, 0, 0))
        val c = calc.compute(windows, end, target).consistency7!!
        assertEquals(24, c.bedtimeVariationMinutes)
        assertEquals(0, c.wakeVariationMinutes)
        assertEquals(90, c.score) // 100 * (1 - 12.247 / 120) = 89.8
        assertEquals(SleepConsistency.Level.REGULAR, c.level)
    }

    @Test
    fun halfTheMaximumSpread_scoresFiftyAndIsIrregular() {
        // Bedtimes alternate between 18:00 (offset 0) and 22:00 (offset 240): sd 120; wake time constant.
        val windows = listOf(sleep(27, 18), sleep(28, 22), sleep(29, 18), sleep(30, 22))
        val c = calc.compute(windows, end, target).consistency7!!
        assertEquals(120, c.bedtimeVariationMinutes)
        assertEquals(0, c.wakeVariationMinutes)
        assertEquals(50, c.score)
        assertEquals(SleepConsistency.Level.IRREGULAR, c.level)
    }

    @Test
    fun spreadOfTwoHoursOrMore_scoresZero_neverNegative() {
        val windows = listOf(sleep(27, 18), sleep(28, 2), sleep(29, 18), sleep(30, 2))
        val c = calc.compute(windows, end, target).consistency7!!
        assertEquals(240, c.bedtimeVariationMinutes)
        assertEquals(0, c.score)
    }

    @Test
    fun wakeTimeVariation_isMeasuredToo() {
        val windows = listOf(sleep(27, wakeH = 6), sleep(28, wakeH = 8), sleep(29, wakeH = 6), sleep(30, wakeH = 8))
        val c = calc.compute(windows, end, target).consistency7!!
        assertEquals(0, c.bedtimeVariationMinutes)
        assertEquals(60, c.wakeVariationMinutes)
        assertEquals(75, c.score) // spread (0 + 60) / 2 = 30 -> 75
        assertEquals(SleepConsistency.Level.FAIRLY_REGULAR, c.level)
    }

    @Test
    fun sevenDayAndThirtyDayWindowsUseTheirOwnNights() {
        val steady = (24..30).map { sleep(it) }
        val erratic = (1..10).map { sleep(it, bedH = if (it % 2 == 0) 20 else 1, wakeH = if (it % 2 == 0) 5 else 10) }
        val result = calc.compute(erratic + steady, end, target)
        assertEquals(7, result.consistency7!!.nights)
        assertEquals(100, result.consistency7!!.score)
        assertEquals(17, result.consistency30!!.nights)
        assertTrue(result.consistency30!!.score < 50)
    }

    @Test
    fun userCorrectionsCountLikeEstimates_andAreMarkedInThePoints() {
        val windows = listOf(sleep(28), sleep(29, source = SleepSource.USER), sleep(30))
        val result = calc.compute(windows, end, target)
        assertEquals(3, result.consistency7!!.nights)
        assertEquals(listOf(SleepSource.ESTIMATED, SleepSource.USER, SleepSource.ESTIMATED), result.regularity.map { it.source })
    }

    // ---- ranges ----

    @Test
    fun nightsOutsideTheThirtyDayRange_areIgnored() {
        val before = SleepWindow(
            LocalDate.of(2024, 12, 31), at(UTC, 2024, 12, 30, 23), at(UTC, 2024, 12, 31, 7), SleepSource.ESTIMATED,
        )
        val after = sleep(30).copy(nightEndingOn = LocalDate.of(2025, 1, 31))
        val result = calc.compute(listOf(before, after, sleep(1), sleep(30)), end, target)
        assertEquals(listOf(night(1), night(30)), result.regularity.map { it.nightEndingOn })
    }

    @Test
    fun regularityPoints_areOldestFirst_whateverTheInputOrder() {
        val result = calc.compute(listOf(sleep(30), sleep(12), sleep(20)), end, target)
        assertEquals(listOf(night(12), night(20), night(30)), result.regularity.map { it.nightEndingOn })
    }

    @Test
    fun toPoint_usesLocalWallClockMinutes() {
        val ny = SleepInsightsCalculator { NEW_YORK }
        val window = SleepWindow(
            LocalDate.of(2025, 1, 10),
            at(NEW_YORK, 2025, 1, 9, 23, 0, 59),
            at(NEW_YORK, 2025, 1, 10, 6, 45),
            SleepSource.USER,
        )
        val point = ny.toPoint(window)
        assertEquals(23 * 60, point.bedtimeMinuteOfDay)
        assertEquals(6 * 60 + 45, point.wakeMinuteOfDay)
        assertEquals(300, point.bedtimeOffsetFrom18h)
        assertEquals(SleepSource.USER, point.source)
    }

    @Test
    fun timeZoneIsReadOnEveryCall_soATravelChangeIsPickedUp() {
        var zone = UTC
        val dynamic = SleepInsightsCalculator { zone }
        val window = sleep(30)
        assertEquals(23 * 60, dynamic.toPoint(window).bedtimeMinuteOfDay)
        zone = NEW_YORK
        assertEquals(18 * 60, dynamic.toPoint(window).bedtimeMinuteOfDay) // 23:00Z is 18:00 EST
    }

    // ---- debt ----

    @Test
    fun debt_isTargetTimesNightsMinusSleep() {
        val windows = (24..30).map { sleep(it, bedH = 0, wakeH = 7) } // 7 h each
        val debt = calc.compute(windows, end, target).debt!!
        assertEquals(7, debt.nights)
        assertEquals(49 * HOUR_MS, debt.sleptMs)
        assertEquals(7 * HOUR_MS, debt.debtMs)
        assertEquals(0L, debt.surplusMs)
    }

    @Test
    fun debt_surplusWhenSleepingMoreThanTheTarget() {
        val windows = (28..30).map { sleep(it, bedH = 22) } // 9 h each
        val debt = calc.compute(windows, end, target).debt!!
        assertEquals(0L, debt.debtMs)
        assertEquals(3 * HOUR_MS, debt.surplusMs)
    }

    @Test
    fun debt_onlyLooksAtTheLastSevenDays() {
        val windows = listOf(sleep(23, bedH = 0), sleep(24, bedH = 0), sleep(30, bedH = 0))
        val debt = calc.compute(windows, end, target).debt!!
        assertEquals(2, debt.nights) // the seven-day window is January 24..30; the 23rd is outside
        assertEquals(2 * HOUR_MS, debt.debtMs)
        assertEquals(SleepDebt.WINDOW_DAYS, 7)
    }

    @Test
    fun debt_respectsTheUsersTarget() {
        val windows = listOf(sleep(30))
        assertEquals(0L, calc.compute(windows, end, 8 * HOUR_MS).debt!!.debtMs)
        assertEquals(HOUR_MS, calc.compute(windows, end, 9 * HOUR_MS).debt!!.debtMs)
    }

    @Test
    fun debt_nightAcrossSpringForward_usesRealElapsedTime() {
        val ny = SleepInsightsCalculator { NEW_YORK }
        val night = LocalDate.of(2025, 3, 9)
        val window = SleepWindow(night, at(NEW_YORK, 2025, 3, 8, 23), at(NEW_YORK, 2025, 3, 9, 7), SleepSource.ESTIMATED)
        val debt = ny.compute(listOf(window), night, target).debt!!
        assertEquals(7 * HOUR_MS, debt.sleptMs)
        assertEquals(HOUR_MS, debt.debtMs)
    }

    @Test
    fun debt_emptyWeekIsNull_evenWhenOlderNightsExist() {
        val result = calc.compute(listOf(sleep(5), sleep(6), sleep(7)), end, target)
        assertNull(result.debt)
        assertEquals(3, result.regularity.size)
    }
}
