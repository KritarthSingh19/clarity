package com.kritarth.clarity.domain.usecase

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * When the time-based nudges fire next. Pure Kotlin, DST-safe: wall-clock times are resolved with
 * [ZonedDateTime] in the device zone (a time inside a spring-forward gap moves forward by the gap, a repeated
 * time in autumn uses the earlier offset).
 */
object NudgeSchedule {

    /** The next instant strictly after [now] whose local wall-clock time is [time]. */
    fun nextDaily(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
        val today = now.with(time)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    /** The next instant strictly after [now] that is [day] at [time] local time. */
    fun nextWeekly(now: ZonedDateTime, day: DayOfWeek, time: LocalTime): ZonedDateTime {
        val thisWeek = now.toLocalDate().with(TemporalAdjusters.nextOrSame(day)).atTime(time).atZone(now.zone)
        return if (thisWeek.isAfter(now)) thisWeek else now.toLocalDate().with(TemporalAdjusters.next(day)).atTime(time).atZone(now.zone)
    }

    /** Delay from [now] to [target], never negative. */
    fun delayUntil(now: ZonedDateTime, target: ZonedDateTime): Duration {
        val delay = Duration.between(now, target)
        return if (delay.isNegative) Duration.ZERO else delay
    }

    fun zonedNow(nowMs: Long, zone: ZoneId): ZonedDateTime =
        java.time.Instant.ofEpochMilli(nowMs).atZone(zone)
}
