package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Estimates the sleep window of a night: the longest screen-off period inside 21:00 (previous day) to 11:00
 * (the morning it ends on), at least [minDurationMs] long. Pure Kotlin.
 *
 * Only data we really have is used: the range starts no earlier than `coverageStartMs` (the first event the OS
 * still held), and a night still in progress (now before 11:00) never counts the open trailing gap.
 */
class SleepEstimator(
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val minDurationMs: Long = SleepWindow.MIN_ESTIMATE_MS,
) {

    /** Epoch-millisecond bounds of the estimation range of one night. */
    data class NightBounds(val startMs: Long, val endMs: Long)

    fun nightBounds(nightEndingOn: LocalDate): NightBounds {
        val z = zone()
        val start = nightEndingOn.minusDays(1).atTime(RANGE_START_HOUR, 0).atZone(z).toInstant().toEpochMilli()
        val end = nightEndingOn.atTime(RANGE_END_HOUR, 0).atZone(z).toInstant().toEpochMilli()
        return NightBounds(start, end)
    }

    /**
     * @param sessions sessions overlapping the night's range (extra sessions are harmless).
     * @param nowMs current time.
     * @param coverageStartMs earliest instant for which usage data is known to exist.
     * @return the estimate, or null when no screen-off period reaches the minimum length.
     */
    fun estimate(
        nightEndingOn: LocalDate,
        sessions: List<ScreenSession>,
        nowMs: Long,
        coverageStartMs: Long,
    ): SleepWindow? {
        val bounds = nightBounds(nightEndingOn)
        val from = maxOf(bounds.startMs, coverageStartMs)
        val to = minOf(bounds.endMs, nowMs)
        if (from >= to) return null
        val trailingGapIsKnown = nowMs >= bounds.endMs

        var bestStart = 0L
        var bestLength = 0L
        var cursor = from

        fun consider(gapStart: Long, gapEnd: Long) {
            val length = gapEnd - gapStart
            if (length > bestLength) { // strict: the earliest of equally long gaps wins
                bestStart = gapStart
                bestLength = length
            }
        }

        for (session in sessions.sortedBy { it.startMs }) {
            if (session.endMs <= from) continue
            if (session.startMs >= to) break
            if (session.startMs > cursor) consider(cursor, session.startMs)
            cursor = maxOf(cursor, minOf(session.endMs, to))
        }
        if (trailingGapIsKnown && cursor < to) consider(cursor, to)

        if (bestLength < minDurationMs) return null
        return SleepWindow(nightEndingOn, bestStart, bestStart + bestLength, SleepSource.ESTIMATED)
    }

    companion object {
        const val RANGE_START_HOUR = 21
        const val RANGE_END_HOUR = 11
    }
}
