package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.ScreenSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Computes the numbers of one local calendar day. Pure Kotlin, DST-safe (day and hour bounds come from
 * java.time zone rules, never from fixed 24 h / 1 h arithmetic).
 *
 * @param zone supplies the device time zone at call time.
 */
class DailyStatsCalculator(
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {

    /**
     * @param sessions sessions overlapping the day (not necessarily clipped, any order).
     * @param unlockTimestampsMs unlock timestamps; those outside the day are ignored.
     * @param sleepEndMs end of the sleep window of the night ending on [date], or null when there is none.
     * @param isComplete whether the day is fully covered and over.
     */
    fun compute(
        date: LocalDate,
        sessions: List<ScreenSession>,
        unlockTimestampsMs: List<Long>,
        sleepEndMs: Long?,
        isComplete: Boolean,
    ): DailyStats {
        val z = zone()
        val dayStart = startOfDayMs(date, z)
        val dayEnd = startOfDayMs(date.plusDays(1), z)

        val hourlyScreen = LongArray(DailyStats.HOURS_PER_DAY)
        val hourlyUnlocks = IntArray(DailyStats.HOURS_PER_DAY)
        var screenTotal = 0L
        var longest = 0L
        var sessionCount = 0

        val dayOrdered = sessions.sortedBy { it.startMs }
        for (session in dayOrdered) {
            val start = maxOf(session.startMs, dayStart)
            val end = minOf(session.endMs, dayEnd)
            if (end <= start) continue
            val clipped = end - start
            screenTotal += clipped
            if (clipped > longest) longest = clipped
            if (session.startMs >= dayStart && session.startMs < dayEnd) sessionCount++
            addToHourlyBuckets(hourlyScreen, start, end, z)
        }

        val dayUnlocks = unlockTimestampsMs.filter { it >= dayStart && it < dayEnd }.sorted()
        for (ts in dayUnlocks) {
            val hour = Instant.ofEpochMilli(ts).atZone(z).hour
            hourlyUnlocks[hour]++
        }

        val wake = wakeTime(date, z, dayStart, dayEnd, dayOrdered, dayUnlocks, sleepEndMs)

        return DailyStats(
            date = date,
            unlockCount = dayUnlocks.size,
            screenTimeMs = screenTotal,
            sessionCount = sessionCount,
            longestSessionMs = longest,
            hourlyScreenMs = hourlyScreen.toList(),
            hourlyUnlocks = hourlyUnlocks.toList(),
            wakeTimeMs = wake,
            isComplete = isComplete,
        )
    }

    /**
     * First unlock (else first screen-on) at or after the end of the night's sleep window; without a window,
     * the first unlock (else first screen-on) at or after 04:00 local time.
     */
    private fun wakeTime(
        date: LocalDate,
        z: ZoneId,
        dayStart: Long,
        dayEnd: Long,
        sessions: List<ScreenSession>,
        unlocks: List<Long>,
        sleepEndMs: Long?,
    ): Long? {
        val threshold = if (sleepEndMs != null) {
            maxOf(sleepEndMs, dayStart)
        } else {
            maxOf(date.atTime(WAKE_FALLBACK_HOUR, 0).atZone(z).toInstant().toEpochMilli(), dayStart)
        }
        val firstUnlock = unlocks.firstOrNull { it >= threshold && it < dayEnd }
        if (firstUnlock != null) return firstUnlock
        return sessions.firstOrNull { it.startMs >= threshold && it.startMs < dayEnd }?.startMs
    }

    private fun addToHourlyBuckets(buckets: LongArray, startMs: Long, endMs: Long, z: ZoneId) {
        var cursor = startMs
        while (cursor < endMs) {
            val zoned = Instant.ofEpochMilli(cursor).atZone(z)
            val nextHour = zoned.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val segmentEnd = minOf(maxOf(nextHour, cursor + 1), endMs)
            buckets[zoned.hour] += segmentEnd - cursor
            cursor = segmentEnd
        }
    }

    companion object {
        private const val WAKE_FALLBACK_HOUR = 4

        fun startOfDayMs(date: LocalDate, zone: ZoneId): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}
