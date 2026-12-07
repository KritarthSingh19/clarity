package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.AfterBedtimeUsage
import com.kritarth.clarity.domain.model.ScreenSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AfterBedtimeCalculatorTest {

    private val utc = AfterBedtimeCalculator { UTC }
    private val ny = AfterBedtimeCalculator { NEW_YORK }
    private val night = LocalDate.of(2025, 1, 2)

    private fun u(day: Int, h: Int, m: Int = 0, s: Int = 0) = at(UTC, 2025, 1, day, h, m, s)

    // ---- bedtime resolution ----

    @Test
    fun eveningBedtime_belongsToThePreviousEvening() {
        assertEquals(u(1, 23), utc.bedtimeMs(night, LocalTime.of(23, 0)))
    }

    @Test
    fun afterMidnightBedtime_belongsToTheMorningItself() {
        assertEquals(u(2, 0, 30), utc.bedtimeMs(night, LocalTime.of(0, 30)))
        assertEquals(u(2, 0, 0), utc.bedtimeMs(night, LocalTime.MIDNIGHT))
    }

    @Test
    fun noonIsTheSplit_noonIsEvening_oneMinuteEarlierIsMorning() {
        assertEquals(u(1, 12), utc.bedtimeMs(night, LocalTime.NOON))
        assertEquals(u(2, 11, 59), utc.bedtimeMs(night, LocalTime.of(11, 59)))
    }

    @Test
    fun bedtimeInSpringForwardGap_movesForwardByTheGap() {
        val d = LocalDate.of(2025, 3, 9)
        assertEquals(at(NEW_YORK, 2025, 3, 9, 3, 30), ny.bedtimeMs(d, LocalTime.of(2, 30)))
    }

    @Test
    fun bedtimeInRepeatedAutumnHour_usesTheEarlierOffset() {
        val d = LocalDate.of(2025, 11, 2)
        // 01:30 happens twice on 2025-11-02; the first one is EDT (UTC-4) = 05:30Z.
        assertEquals(at(UTC, 2025, 11, 2, 5, 30), ny.bedtimeMs(d, LocalTime.of(1, 30)))
    }

    // ---- end of the night ----

    @Test
    fun noSleepWindow_nightEndsEightHoursAfterBedtime() {
        val bed = u(1, 23)
        assertEquals(bed + 8 * HOUR_MS, utc.untilMs(bed, null))
    }

    @Test
    fun sleepWindowEndAfterBedtime_isUsed() {
        val bed = u(1, 23)
        assertEquals(u(2, 6, 15), utc.untilMs(bed, u(2, 6, 15)))
    }

    @Test
    fun sleepWindowEndNotAfterBedtime_fallsBackToEightHours() {
        val bed = u(1, 23)
        assertEquals(bed + 8 * HOUR_MS, utc.untilMs(bed, bed))
        assertEquals(bed + 8 * HOUR_MS, utc.untilMs(bed, bed - HOUR_MS))
    }

    @Test
    fun nightAcrossSpringForward_isEightWallClockHoursButSevenRealHours() {
        val d = LocalDate.of(2025, 3, 9)
        val bed = ny.bedtimeMs(d, LocalTime.of(23, 0)) // 2025-03-08 23:00 EST
        assertEquals(at(NEW_YORK, 2025, 3, 8, 23), bed)
        // 8 real hours after 23:00 EST is 08:00 EDT.
        assertEquals(at(NEW_YORK, 2025, 3, 9, 8), ny.untilMs(bed, null))
    }

    // ---- usage ----

    @Test
    fun sessionsAreClippedToTheNight_andUnlocksCountedHalfOpen() {
        val usage = utc.compute(
            nightEndingOn = night,
            bedtime = LocalTime.of(23, 0),
            sleepWindowEndMs = u(2, 7),
            sessions = listOf(
                ScreenSession(u(1, 22, 30), u(1, 23, 10)), // 10 min after bedtime
                ScreenSession(u(2, 2), u(2, 2, 20)), // 20 min
                ScreenSession(u(2, 6, 50), u(2, 7, 30)), // 10 min before the end
            ),
            unlocksMs = listOf(u(1, 22, 59, 59), u(1, 23), u(2, 2), u(2, 7), u(2, 7, 0, 1)),
        )
        assertEquals(40 * MINUTE_MS, usage.screenMs)
        assertEquals(2, usage.unlockCount) // 23:00:00 (inclusive) and 02:00; 07:00:00 is exclusive
        assertEquals(u(1, 23), usage.bedtimeMs)
        assertEquals(u(2, 7), usage.untilMs)
        assertEquals(night, usage.nightEndingOn)
        assertTrue(usage.hasUsage)
    }

    @Test
    fun usageOutsideTheNight_isIgnored() {
        val usage = utc.compute(
            night, LocalTime.of(23, 0), u(2, 7),
            sessions = listOf(ScreenSession(u(1, 20), u(1, 23)), ScreenSession(u(2, 7), u(2, 9))),
            unlocksMs = listOf(u(1, 21), u(2, 8)),
        )
        assertEquals(0L, usage.screenMs)
        assertEquals(0, usage.unlockCount)
        assertFalse(usage.hasUsage)
    }

    @Test
    fun emptyInputs_giveAnEmptyNight() {
        val usage = utc.compute(night, LocalTime.of(23, 0), null, emptyList(), emptyList())
        assertFalse(usage.hasUsage)
        assertEquals(u(2, 7), usage.untilMs)
    }

    @Test
    fun veryLongSessionCoveringTheWholeNight_countsOnlyTheNight() {
        val usage = utc.compute(
            night, LocalTime.of(23, 0), u(2, 6),
            sessions = listOf(ScreenSession(u(1, 20), u(2, 12))),
            unlocksMs = emptyList(),
        )
        assertEquals(7 * HOUR_MS, usage.screenMs)
    }

    @Test
    fun withoutSleepWindow_theEightHourFallbackBoundsTheNight() {
        val usage = utc.compute(
            night, LocalTime.of(23, 0), null,
            sessions = listOf(ScreenSession(u(1, 23, 30), u(2, 9))),
            unlocksMs = listOf(u(2, 6, 59), u(2, 7)),
        )
        assertEquals(7 * HOUR_MS + 30 * MINUTE_MS, usage.screenMs)
        assertEquals(1, usage.unlockCount)
    }

    @Test
    fun afterMidnightBedtime_usesTheMorningOfTheNightEndingDate() {
        val usage = utc.compute(
            night, LocalTime.of(0, 30), u(2, 8),
            sessions = listOf(ScreenSession(u(2, 0), u(2, 1))),
            unlocksMs = listOf(u(2, 0, 10), u(2, 0, 45)),
        )
        assertEquals(30 * MINUTE_MS, usage.screenMs)
        assertEquals(1, usage.unlockCount)
    }

    @Test
    fun nightAcrossSpringForward_countsRealElapsedTime() {
        val d = LocalDate.of(2025, 3, 9)
        val end = at(NEW_YORK, 2025, 3, 9, 7)
        val usage = ny.compute(
            d, LocalTime.of(23, 0), end,
            sessions = listOf(ScreenSession(at(NEW_YORK, 2025, 3, 8, 20), at(NEW_YORK, 2025, 3, 9, 12))),
            unlocksMs = emptyList(),
        )
        assertEquals(7 * HOUR_MS, usage.screenMs) // 23:00 EST -> 07:00 EDT is 7 real hours
    }

    @Test
    fun nightAcrossAutumnFallBack_countsRealElapsedTime() {
        val d = LocalDate.of(2025, 11, 2)
        val end = at(NEW_YORK, 2025, 11, 2, 7)
        val usage = ny.compute(
            d, LocalTime.of(23, 0), end,
            sessions = listOf(ScreenSession(at(NEW_YORK, 2025, 11, 1, 20), at(NEW_YORK, 2025, 11, 2, 12))),
            unlocksMs = emptyList(),
        )
        assertEquals(9 * HOUR_MS, usage.screenMs) // 23:00 EDT -> 07:00 EST is 9 real hours
    }

    @Test
    fun fallbackNightConstantIsEightHours() {
        assertEquals(8 * HOUR_MS, AfterBedtimeUsage.FALLBACK_NIGHT_MS)
    }
}
