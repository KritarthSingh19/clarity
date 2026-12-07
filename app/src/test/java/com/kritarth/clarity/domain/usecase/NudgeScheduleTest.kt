package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

class NudgeScheduleTest {

    private fun zdt(zone: java.time.ZoneId, y: Int, mo: Int, d: Int, h: Int, mi: Int = 0, s: Int = 0): ZonedDateTime =
        NudgeSchedule.zonedNow(at(zone, y, mo, d, h, mi, s), zone)

    // ---- nextDaily ----

    @Test
    fun nextDaily_laterToday() {
        val next = NudgeSchedule.nextDaily(zdt(UTC, 2025, 1, 1, 10), LocalTime.of(18, 0))
        assertEquals(at(UTC, 2025, 1, 1, 18), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextDaily_alreadyPassed_goesToTomorrow() {
        val next = NudgeSchedule.nextDaily(zdt(UTC, 2025, 1, 1, 10), LocalTime.of(9, 0))
        assertEquals(at(UTC, 2025, 1, 2, 9), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextDaily_exactlyNow_isStrictlyAfter_soTomorrow() {
        val next = NudgeSchedule.nextDaily(zdt(UTC, 2025, 1, 1, 10), LocalTime.of(10, 0))
        assertEquals(at(UTC, 2025, 1, 2, 10), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextDaily_justAfterMidnight_forAReminderBeforeMidnight() {
        val next = NudgeSchedule.nextDaily(zdt(UTC, 2025, 1, 1, 0, 0, 5), LocalTime.of(23, 45))
        assertEquals(at(UTC, 2025, 1, 1, 23, 45), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextDaily_monthAndYearRollover() {
        val next = NudgeSchedule.nextDaily(zdt(UTC, 2025, 12, 31, 23, 59), LocalTime.of(0, 30))
        assertEquals(at(UTC, 2026, 1, 1, 0, 30), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextDaily_timeInSpringForwardGap_movesForward() {
        val now = zdt(NEW_YORK, 2025, 3, 8, 23)
        val next = NudgeSchedule.nextDaily(now, LocalTime.of(2, 30))
        assertEquals(at(NEW_YORK, 2025, 3, 9, 3, 30), next.toInstant().toEpochMilli())
        assertEquals(Duration.ofMinutes(210), NudgeSchedule.delayUntil(now, next)) // 04:00Z -> 07:30Z
    }

    @Test
    fun nextDaily_repeatedAutumnHour_firesOncePerDay() {
        val now = zdt(NEW_YORK, 2025, 11, 2, 0, 30) // EDT
        val next = NudgeSchedule.nextDaily(now, LocalTime.of(1, 30))
        assertEquals(Duration.ofHours(1), NudgeSchedule.delayUntil(now, next))
        val after = NudgeSchedule.nextDaily(next, LocalTime.of(1, 30))
        assertEquals(at(NEW_YORK, 2025, 11, 3, 1, 30), after.toInstant().toEpochMilli())
    }

    @Test
    fun nextDaily_acrossAutumnFallBack_dayIsTwentyFiveHoursLong() {
        val now = zdt(NEW_YORK, 2025, 11, 1, 22) // EDT
        val next = NudgeSchedule.nextDaily(now, LocalTime.of(22, 0))
        assertEquals(Duration.ofHours(25), NudgeSchedule.delayUntil(now, next))
    }

    // ---- nextWeekly ----

    @Test
    fun nextWeekly_midWeek_goesToThisComingSunday() {
        // 2025-01-01 is a Wednesday.
        val next = NudgeSchedule.nextWeekly(zdt(UTC, 2025, 1, 1, 12), DayOfWeek.SUNDAY, LocalTime.of(18, 0))
        assertEquals(at(UTC, 2025, 1, 5, 18), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextWeekly_sundayBeforeTime_isToday() {
        val next = NudgeSchedule.nextWeekly(zdt(UTC, 2025, 1, 5, 17, 59), DayOfWeek.SUNDAY, LocalTime.of(18, 0))
        assertEquals(at(UTC, 2025, 1, 5, 18), next.toInstant().toEpochMilli())
    }

    @Test
    fun nextWeekly_sundayAtOrAfterTime_isNextSunday() {
        val exactly = NudgeSchedule.nextWeekly(zdt(UTC, 2025, 1, 5, 18), DayOfWeek.SUNDAY, LocalTime.of(18, 0))
        assertEquals(at(UTC, 2025, 1, 12, 18), exactly.toInstant().toEpochMilli())
        val later = NudgeSchedule.nextWeekly(zdt(UTC, 2025, 1, 5, 23, 59), DayOfWeek.SUNDAY, LocalTime.of(18, 0))
        assertEquals(at(UTC, 2025, 1, 12, 18), later.toInstant().toEpochMilli())
    }

    @Test
    fun nextWeekly_acrossDst_keepsTheLocalWallClockTime() {
        // Saturday 2025-03-08, DST starts the next day; Sunday 18:00 is already EDT.
        val next = NudgeSchedule.nextWeekly(zdt(NEW_YORK, 2025, 3, 8, 12), DayOfWeek.SUNDAY, LocalTime.of(18, 0))
        assertEquals(at(NEW_YORK, 2025, 3, 9, 18), next.toInstant().toEpochMilli())
        assertEquals(at(UTC, 2025, 3, 9, 22), next.toInstant().toEpochMilli())
    }

    // ---- delay / now ----

    @Test
    fun delayUntil_pastTarget_isZeroNotNegative() {
        val now = zdt(UTC, 2025, 1, 1, 12)
        assertEquals(Duration.ZERO, NudgeSchedule.delayUntil(now, now.minusHours(3)))
        assertEquals(Duration.ZERO, NudgeSchedule.delayUntil(now, now))
    }

    @Test
    fun delayUntil_futureTarget_isTheElapsedTime() {
        val now = zdt(UTC, 2025, 1, 1, 12)
        assertEquals(Duration.ofMillis(3 * HOUR_MS), NudgeSchedule.delayUntil(now, now.plusHours(3)))
    }

    @Test
    fun zonedNow_keepsTheInstantAndZone() {
        val ms = at(NEW_YORK, 2025, 6, 1, 8)
        val z = NudgeSchedule.zonedNow(ms, NEW_YORK)
        assertEquals(ms, z.toInstant().toEpochMilli())
        assertEquals(NEW_YORK, z.zone)
        assertTrue(z.hour == 8)
    }
}
