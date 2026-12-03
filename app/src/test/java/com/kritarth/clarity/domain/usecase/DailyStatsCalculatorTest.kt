package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.ScreenSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DailyStatsCalculatorTest {

    private val jan1 = LocalDate.of(2025, 1, 1)
    private val jan2 = LocalDate.of(2025, 1, 2)
    private val calc = DailyStatsCalculator { UTC }

    private fun utc(day: Int, h: Int, m: Int = 0, s: Int = 0) = at(UTC, 2025, 1, day, h, m, s)

    @Test
    fun emptyDay_isAllZeroWithTwentyFourBuckets() {
        val s = calc.compute(jan2, emptyList(), emptyList(), sleepEndMs = null, isComplete = true)
        assertEquals(0, s.unlockCount)
        assertEquals(0L, s.screenTimeMs)
        assertEquals(0, s.sessionCount)
        assertEquals(0L, s.longestSessionMs)
        assertEquals(List(24) { 0L }, s.hourlyScreenMs)
        assertEquals(List(24) { 0 }, s.hourlyUnlocks)
        assertNull(s.wakeTimeMs)
        assertFalse(s.hasData)
        assertTrue(s.isComplete)
    }

    @Test
    fun isCompleteFlag_isPassedThrough() {
        assertFalse(calc.compute(jan2, emptyList(), emptyList(), null, isComplete = false).isComplete)
    }

    @Test
    fun simpleSession_countsEverythingOnce() {
        val s = calc.compute(
            jan2,
            listOf(ScreenSession(utc(2, 9), utc(2, 9, 20))),
            listOf(utc(2, 9)),
            sleepEndMs = null,
            isComplete = true,
        )
        assertEquals(20 * MINUTE_MS, s.screenTimeMs)
        assertEquals(1, s.sessionCount)
        assertEquals(20 * MINUTE_MS, s.longestSessionMs)
        assertEquals(20 * MINUTE_MS, s.hourlyScreenMs[9])
        assertEquals(1, s.hourlyUnlocks[9])
        assertEquals(1, s.unlockCount)
        assertTrue(s.hasData)
    }

    @Test
    fun sessionSpanningHours_isSplitAcrossHourBuckets() {
        val s = calc.compute(
            jan2,
            listOf(ScreenSession(utc(2, 10, 45), utc(2, 12, 15))),
            emptyList(), null, true,
        )
        assertEquals(15 * MINUTE_MS, s.hourlyScreenMs[10])
        assertEquals(HOUR_MS, s.hourlyScreenMs[11])
        assertEquals(15 * MINUTE_MS, s.hourlyScreenMs[12])
        assertEquals(s.screenTimeMs, s.hourlyScreenMs.sum())
    }

    @Test
    fun sessionOnExactHourBoundaries_fillsWholeBuckets() {
        val s = calc.compute(jan2, listOf(ScreenSession(utc(2, 5), utc(2, 7))), emptyList(), null, true)
        assertEquals(HOUR_MS, s.hourlyScreenMs[5])
        assertEquals(HOUR_MS, s.hourlyScreenMs[6])
        assertEquals(0L, s.hourlyScreenMs[7])
    }

    @Test
    fun sessionAcrossMidnight_isClippedPerDay_andCountedOnlyOnTheStartDay() {
        val session = ScreenSession(utc(1, 23, 30), utc(2, 0, 30))

        val first = calc.compute(jan1, listOf(session), emptyList(), null, true)
        assertEquals(30 * MINUTE_MS, first.screenTimeMs)
        assertEquals(30 * MINUTE_MS, first.hourlyScreenMs[23])
        assertEquals(1, first.sessionCount)
        assertEquals(30 * MINUTE_MS, first.longestSessionMs)

        val second = calc.compute(jan2, listOf(session), emptyList(), null, true)
        assertEquals(30 * MINUTE_MS, second.screenTimeMs)
        assertEquals(30 * MINUTE_MS, second.hourlyScreenMs[0])
        assertEquals(0, second.sessionCount)
        assertEquals(30 * MINUTE_MS, second.longestSessionMs)
    }

    @Test
    fun sessionEndingExactlyAtMidnight_doesNotLeakIntoTheNextDay() {
        val session = ScreenSession(utc(1, 23), utc(2, 0))
        val next = calc.compute(jan2, listOf(session), emptyList(), null, true)
        assertEquals(0L, next.screenTimeMs)
        assertEquals(0, next.sessionCount)
        assertFalse(next.hasData)
    }

    @Test
    fun sessionStartingExactlyAtMidnight_belongsToTheNewDay() {
        val session = ScreenSession(utc(2, 0), utc(2, 0, 10))
        assertEquals(0, calc.compute(jan1, listOf(session), emptyList(), null, true).sessionCount)
        val day = calc.compute(jan2, listOf(session), emptyList(), null, true)
        assertEquals(1, day.sessionCount)
        assertEquals(10 * MINUTE_MS, day.hourlyScreenMs[0])
    }

    @Test
    fun veryLongSession_coveringWholeDay_fillsEveryBucket() {
        val session = ScreenSession(utc(1, 18), utc(3, 6)) // 36 h
        val day = calc.compute(jan2, listOf(session), emptyList(), null, true)
        assertEquals(24 * HOUR_MS, day.screenTimeMs)
        assertEquals(24 * HOUR_MS, day.longestSessionMs)
        assertEquals(List(24) { HOUR_MS }, day.hourlyScreenMs)
        assertEquals(0, day.sessionCount) // it started the day before

        val start = calc.compute(jan1, listOf(session), emptyList(), null, true)
        assertEquals(6 * HOUR_MS, start.screenTimeMs)
        assertEquals(1, start.sessionCount)
    }

    @Test
    fun sessionsOutsideTheDay_areIgnored() {
        val day = calc.compute(
            jan2,
            listOf(ScreenSession(utc(1, 10), utc(1, 11)), ScreenSession(utc(3, 10), utc(3, 11))),
            emptyList(), null, true,
        )
        assertEquals(0L, day.screenTimeMs)
        assertEquals(0, day.sessionCount)
    }

    @Test
    fun longestSession_isTheLongestClippedOne_inAnyInputOrder() {
        val day = calc.compute(
            jan2,
            listOf(
                ScreenSession(utc(2, 15), utc(2, 15, 5)),
                ScreenSession(utc(2, 8), utc(2, 8, 50)),
                ScreenSession(utc(2, 12), utc(2, 12, 30)),
            ),
            emptyList(), null, true,
        )
        assertEquals(3, day.sessionCount)
        assertEquals(50 * MINUTE_MS, day.longestSessionMs)
        assertEquals(85 * MINUTE_MS, day.screenTimeMs)
    }

    @Test
    fun unlocks_areBucketedByHour_andDayBoundsAreHalfOpen() {
        val unlocks = listOf(
            utc(1, 23, 59, 59), // previous day
            utc(2, 0),          // first instant of the day: included
            utc(2, 0, 59, 59),
            utc(2, 13, 30),
            utc(3, 0),          // first instant of the next day: excluded
        )
        val day = calc.compute(jan2, emptyList(), unlocks, null, true)
        assertEquals(3, day.unlockCount)
        assertEquals(2, day.hourlyUnlocks[0])
        assertEquals(1, day.hourlyUnlocks[13])
        assertEquals(3, day.hourlyUnlocks.sum())
    }

    // ---- wake time ----------------------------------------------------------------------------------------

    @Test
    fun wakeTime_isFirstUnlockAtOrAfterSleepEnd() {
        val day = calc.compute(
            jan2, emptyList(),
            listOf(utc(2, 2), utc(2, 7, 30), utc(2, 9)),
            sleepEndMs = utc(2, 7),
            isComplete = true,
        )
        assertEquals(utc(2, 7, 30), day.wakeTimeMs)
    }

    @Test
    fun wakeTime_unlockExactlyAtSleepEnd_counts() {
        val day = calc.compute(jan2, emptyList(), listOf(utc(2, 7)), sleepEndMs = utc(2, 7), isComplete = true)
        assertEquals(utc(2, 7), day.wakeTimeMs)
    }

    @Test
    fun wakeTime_withoutSleepWindow_ignoresUnlocksBeforeFourAm() {
        val day = calc.compute(
            jan2, emptyList(), listOf(utc(2, 2), utc(2, 3, 59), utc(2, 5)),
            sleepEndMs = null, isComplete = true,
        )
        assertEquals(utc(2, 5), day.wakeTimeMs)
    }

    @Test
    fun wakeTime_fallsBackToFirstScreenOn_whenNoUnlockAfterThreshold() {
        val day = calc.compute(
            jan2,
            listOf(ScreenSession(utc(2, 3), utc(2, 3, 5)), ScreenSession(utc(2, 8, 10), utc(2, 8, 20))),
            listOf(utc(2, 1)),
            sleepEndMs = null, isComplete = true,
        )
        assertEquals(utc(2, 8, 10), day.wakeTimeMs)
    }

    @Test
    fun wakeTime_isNull_whenNothingHappensAfterTheThreshold() {
        val day = calc.compute(
            jan2, listOf(ScreenSession(utc(2, 1), utc(2, 2))), listOf(utc(2, 1)),
            sleepEndMs = utc(2, 7), isComplete = true,
        )
        assertNull(day.wakeTimeMs)
    }

    @Test
    fun wakeTime_sleepEndOnThePreviousDay_isClampedToStartOfDay() {
        val day = calc.compute(
            jan2, emptyList(), listOf(utc(2, 0, 10)),
            sleepEndMs = utc(1, 7), isComplete = true,
        )
        assertEquals(utc(2, 0, 10), day.wakeTimeMs)
    }

    @Test
    fun wakeTime_unlockOfTheNextDay_isNeverUsed() {
        val day = calc.compute(jan2, emptyList(), listOf(utc(3, 7)), sleepEndMs = utc(2, 7), isComplete = true)
        assertNull(day.wakeTimeMs)
    }

    // ---- time zones and DST ---------------------------------------------------------------------------------

    @Test
    fun zoneIsReadAtCallTime_soATimeZoneChangeIsPickedUp() {
        var zone: ZoneId = UTC
        val dynamic = DailyStatsCalculator { zone }
        val session = ScreenSession(at(UTC, 2025, 1, 2, 10), at(UTC, 2025, 1, 2, 11))

        assertEquals(HOUR_MS, dynamic.compute(jan2, listOf(session), emptyList(), null, true).hourlyScreenMs[10])

        zone = NEW_YORK // 10:00Z is 05:00 in New York in January
        val ny = dynamic.compute(jan2, listOf(session), emptyList(), null, true)
        assertEquals(HOUR_MS, ny.hourlyScreenMs[5])
        assertEquals(0L, ny.hourlyScreenMs[10])
    }

    @Test
    fun dayBoundsFollowTheLocalZone_notUtc() {
        val ny = DailyStatsCalculator { NEW_YORK }
        // 23:30 Jan 1 in New York is 04:30Z on Jan 2: still Jan 1 locally.
        val session = ScreenSession(at(NEW_YORK, 2025, 1, 1, 23, 30), at(NEW_YORK, 2025, 1, 2, 0, 30))
        val first = ny.compute(jan1, listOf(session), emptyList(), null, true)
        assertEquals(30 * MINUTE_MS, first.hourlyScreenMs[23])
        assertEquals(1, first.sessionCount)
    }

    @Test
    fun springForward_dayHasTwentyThreeHours_andNoBucketForTheMissingHour() {
        val ny = DailyStatsCalculator { NEW_YORK }
        val date = LocalDate.of(2025, 3, 9) // 02:00 -> 03:00 in New York
        val session = ScreenSession(at(NEW_YORK, 2025, 3, 8, 22), at(NEW_YORK, 2025, 3, 10, 2))
        val day = ny.compute(date, listOf(session), emptyList(), null, true)

        assertEquals(23 * HOUR_MS, day.screenTimeMs)
        assertEquals(0L, day.hourlyScreenMs[2])
        for (h in (0..23) - 2) assertEquals("hour $h", HOUR_MS, day.hourlyScreenMs[h])
        assertEquals(day.screenTimeMs, day.hourlyScreenMs.sum())
    }

    @Test
    fun fallBack_dayHasTwentyFiveHours_andTheRepeatedHourIsCountedTwice() {
        val ny = DailyStatsCalculator { NEW_YORK }
        val date = LocalDate.of(2025, 11, 2) // 02:00 -> 01:00 in New York
        val session = ScreenSession(at(NEW_YORK, 2025, 11, 1, 22), at(NEW_YORK, 2025, 11, 3, 2))
        val day = ny.compute(date, listOf(session), emptyList(), null, true)

        assertEquals(25 * HOUR_MS, day.screenTimeMs)
        assertEquals(2 * HOUR_MS, day.hourlyScreenMs[1])
        for (h in (0..23) - 1) assertEquals("hour $h", HOUR_MS, day.hourlyScreenMs[h])
        assertEquals(day.screenTimeMs, day.hourlyScreenMs.sum())
    }

    @Test
    fun unlockAfterSpringForward_landsInTheLocalHour() {
        val ny = DailyStatsCalculator { NEW_YORK }
        val date = LocalDate.of(2025, 3, 9)
        val unlock = at(NEW_YORK, 2025, 3, 9, 3, 30) // 03:30 EDT, one real hour after 01:30 EST
        val day = ny.compute(date, emptyList(), listOf(unlock), null, true)
        assertEquals(1, day.hourlyUnlocks[3])
        assertEquals(1, day.unlockCount)
    }

    @Test
    fun wakeTime_onDstDay_usesLocalFourAmFallback() {
        val ny = DailyStatsCalculator { NEW_YORK }
        val date = LocalDate.of(2025, 3, 9)
        val early = at(NEW_YORK, 2025, 3, 9, 1, 30)
        val wake = at(NEW_YORK, 2025, 3, 9, 6, 15)
        val day = ny.compute(date, emptyList(), listOf(early, wake), null, true)
        assertEquals(wake, day.wakeTimeMs)
    }
}
