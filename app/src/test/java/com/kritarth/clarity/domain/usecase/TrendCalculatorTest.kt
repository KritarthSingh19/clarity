package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.TrendRange
import com.kritarth.clarity.stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class TrendCalculatorTest {

    private val calc = TrendCalculator()
    private val today = LocalDate.of(2025, 3, 1)

    private fun week(build: (LocalDate) -> DailyStats = { DailyStats.empty(it) }): List<DailyStats> =
        (6 downTo 0).map { build(today.minusDays(it.toLong())) }

    private fun sleep(night: LocalDate, hours: Long) =
        SleepWindow(night, 0L, hours * HOUR_MS, SleepSource.ESTIMATED)

    @Test
    fun dateRange_weekAndMonthEndToday() {
        val w = calc.dateRange(TrendRange.WEEK, today)
        assertEquals(LocalDate.of(2025, 2, 23), w.start)
        assertEquals(today, w.endInclusive)

        val m = calc.dateRange(TrendRange.MONTH, today)
        assertEquals(LocalDate.of(2025, 1, 31), m.start)
        assertEquals(today, m.endInclusive)
    }

    @Test
    fun dateRange_acrossLeapDay() {
        val w = calc.dateRange(TrendRange.WEEK, LocalDate.of(2024, 3, 2))
        assertEquals(LocalDate.of(2024, 2, 25), w.start)
    }

    @Test
    fun wrongNumberOfDays_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            calc.summarize(TrendRange.WEEK, week().drop(1), emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            calc.summarize(TrendRange.MONTH, week(), emptyList())
        }
    }

    @Test
    fun allDaysEmpty_givesZeroAveragesAndNoBusiestDay() {
        val days = week()
        val s = calc.summarize(TrendRange.WEEK, days, emptyList())
        assertEquals(0L, s.averageScreenTimeMs)
        assertEquals(0, s.averageUnlocks)
        assertNull(s.averageSleepMs)
        assertNull(s.busiestDay)
        assertEquals(TrendRange.WEEK, s.range)
        assertSame(days, s.days)
    }

    @Test
    fun averages_onlyCountDaysWithData() {
        val days = week { d ->
            when (d) {
                today -> stats(d, screenTimeMs = 2 * HOUR_MS, unlocks = 30, sessions = 4)
                today.minusDays(2) -> stats(d, screenTimeMs = HOUR_MS, unlocks = 10, sessions = 2)
                else -> DailyStats.empty(d)
            }
        }
        val s = calc.summarize(TrendRange.WEEK, days, emptyList())
        assertEquals(HOUR_MS * 3 / 2, s.averageScreenTimeMs)
        assertEquals(20, s.averageUnlocks)
    }

    @Test
    fun averages_roundToNearest() {
        val days = week { d ->
            when (d) {
                today -> stats(d, screenTimeMs = 1, unlocks = 10, sessions = 1)
                today.minusDays(1) -> stats(d, screenTimeMs = 2, unlocks = 11, sessions = 1)
                else -> DailyStats.empty(d)
            }
        }
        val s = calc.summarize(TrendRange.WEEK, days, emptyList())
        assertEquals(2L, s.averageScreenTimeMs) // 1.5 rounds up
        assertEquals(11, s.averageUnlocks)      // 10.5 rounds up
    }

    @Test
    fun dayWithOnlyUnlocks_countsAsDataDay() {
        val days = week { d -> if (d == today) stats(d, unlocks = 8) else DailyStats.empty(d) }
        val s = calc.summarize(TrendRange.WEEK, days, emptyList())
        assertEquals(8, s.averageUnlocks)
        assertEquals(0L, s.averageScreenTimeMs)
        assertEquals(today, s.busiestDay)
    }

    @Test
    fun busiestDay_isTheOneWithMostScreenTime() {
        val days = week { d ->
            stats(d, screenTimeMs = if (d == today.minusDays(3)) 9 * HOUR_MS else HOUR_MS, unlocks = 1, sessions = 1)
        }
        assertEquals(today.minusDays(3), calc.summarize(TrendRange.WEEK, days, emptyList()).busiestDay)
    }

    @Test
    fun busiestDay_tieGoesToTheEarliestDay() {
        val days = week { d -> stats(d, screenTimeMs = 3 * HOUR_MS, unlocks = 1, sessions = 1) }
        assertEquals(today.minusDays(6), calc.summarize(TrendRange.WEEK, days, emptyList()).busiestDay)
    }

    @Test
    fun sleepAverage_onlyUsesNightsInsideTheRange() {
        val sleeps = listOf(
            sleep(today.minusDays(7), 1),  // before the window
            sleep(today.minusDays(6), 6),  // first day of the window
            sleep(today, 8),               // last day of the window
            sleep(today.plusDays(1), 12),  // after the window
        )
        val s = calc.summarize(TrendRange.WEEK, week(), sleeps)
        assertEquals(7 * HOUR_MS, s.averageSleepMs)
    }

    @Test
    fun sleepAverage_isNullWhenNoNightIsInsideTheRange() {
        val s = calc.summarize(TrendRange.WEEK, week(), listOf(sleep(today.minusDays(20), 7)))
        assertNull(s.averageSleepMs)
    }

    @Test
    fun monthRange_requiresThirtyDays_andSummarizesAll() {
        val days = (29 downTo 0).map { stats(today.minusDays(it.toLong()), screenTimeMs = HOUR_MS, unlocks = 5, sessions = 1) }
        val s = calc.summarize(TrendRange.MONTH, days, emptyList())
        assertEquals(30, s.days.size)
        assertEquals(HOUR_MS, s.averageScreenTimeMs)
        assertEquals(5, s.averageUnlocks)
    }
}
