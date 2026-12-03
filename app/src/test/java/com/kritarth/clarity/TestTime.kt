package com.kritarth.clarity

import com.kritarth.clarity.domain.model.DailyStats
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Shared helpers for the JVM tests. */
internal const val MINUTE_MS = 60_000L
internal const val HOUR_MS = 60 * MINUTE_MS

internal val UTC: ZoneId = ZoneId.of("UTC")
internal val NEW_YORK: ZoneId = ZoneId.of("America/New_York")

/** Epoch millis of the local wall-clock time [year]-[month]-[day] [hour]:[minute]:[second] in [zone]. */
internal fun at(
    zone: ZoneId,
    year: Int,
    month: Int,
    day: Int,
    hour: Int = 0,
    minute: Int = 0,
    second: Int = 0,
): Long = LocalDateTime.of(year, month, day, hour, minute, second).atZone(zone).toInstant().toEpochMilli()

/** A [DailyStats] with only the fields the trend tests care about. */
internal fun stats(
    date: LocalDate,
    screenTimeMs: Long = 0L,
    unlocks: Int = 0,
    sessions: Int = 0,
): DailyStats = DailyStats.empty(date).copy(
    unlockCount = unlocks,
    screenTimeMs = screenTimeMs,
    sessionCount = sessions,
    longestSessionMs = screenTimeMs,
)
