package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.AfterBedtimeUsage
import com.kritarth.clarity.domain.model.ScreenSession
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Phone use between bedtime and the end of the night (rules in the KDoc of [AfterBedtimeUsage]). Pure Kotlin,
 * DST-safe (bedtime and bounds are resolved with java.time in the device zone).
 */
class AfterBedtimeCalculator(
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {

    /**
     * Instant of the bedtime of the night that ends on [nightEndingOn]: a bedtime of 12:00 or later belongs to the
     * previous evening, an earlier one (e.g. 00:30) to the morning of [nightEndingOn] itself.
     */
    fun bedtimeMs(nightEndingOn: LocalDate, bedtime: LocalTime): Long {
        val date = if (bedtime >= EVENING_START) nightEndingOn.minusDays(1) else nightEndingOn
        return date.atTime(bedtime).atZone(zone()).toInstant().toEpochMilli()
    }

    /** End of the night: the end of the sleep window when it is after bedtime, otherwise bedtime + 8 h. */
    fun untilMs(bedtimeMs: Long, sleepWindowEndMs: Long?): Long =
        if (sleepWindowEndMs != null && sleepWindowEndMs > bedtimeMs) {
            sleepWindowEndMs
        } else {
            bedtimeMs + AfterBedtimeUsage.FALLBACK_NIGHT_MS
        }

    /**
     * @param sessions sessions overlapping [bedtimeMs(...), untilMs(...)) (extra sessions are harmless).
     * @param unlocksMs unlock timestamps (extra ones outside the night are ignored).
     * @param sleepWindowEndMs end of the effective sleep window (user correction wins) or null.
     */
    fun compute(
        nightEndingOn: LocalDate,
        bedtime: LocalTime,
        sleepWindowEndMs: Long?,
        sessions: List<ScreenSession>,
        unlocksMs: List<Long>,
    ): AfterBedtimeUsage {
        val from = bedtimeMs(nightEndingOn, bedtime)
        val until = untilMs(from, sleepWindowEndMs)
        var screenMs = 0L
        for (session in sessions) {
            val start = maxOf(session.startMs, from)
            val end = minOf(session.endMs, until)
            if (end > start) screenMs += end - start
        }
        val unlockCount = unlocksMs.count { it >= from && it < until }
        return AfterBedtimeUsage(
            nightEndingOn = nightEndingOn,
            bedtimeMs = from,
            untilMs = until,
            screenMs = screenMs,
            unlockCount = unlockCount,
        )
    }

    private companion object {
        val EVENING_START: LocalTime = LocalTime.NOON
    }
}
