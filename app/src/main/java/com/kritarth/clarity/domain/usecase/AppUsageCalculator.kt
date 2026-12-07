package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.AppEventType
import com.kritarth.clarity.domain.model.AppUsageEntry
import com.kritarth.clarity.domain.model.RawAppEvent
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.ScreenSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Per-app numbers per local day from raw events. Pure Kotlin, DST-safe (day bounds from java.time zone rules).
 *
 * - **Foreground time**: an interval starts at an app's FOREGROUND event and ends at that package's next
 *   BACKGROUND event, or at the query end when none follows. It is then limited to the screen-on session it
 *   overlaps first (so an interval can never run past SCREEN_NON_INTERACTIVE, shutdown or startup) and split at
 *   local midnight. Launcher (home) packages are ignored.
 * - **First app after an unlock**: for every unlock (KEYGUARD_HIDDEN, deduplicated exactly like [SessionBuilder]),
 *   the first non-launcher FOREGROUND event within [attributionWindowMs] after it. An unlock with no app in that
 *   time is not attributed. The count belongs to the day of the unlock.
 * - Events are only trusted where they are: nothing is invented for time before the first event of the window.
 *
 * The result has one [AppDayUsage] per day that has at least one entry, ascending by date; each day's apps are
 * ordered by foreground time descending, then package name.
 */
class AppUsageCalculator(
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val sessionBuilder: SessionBuilder = SessionBuilder(),
    private val attributionWindowMs: Long = DEFAULT_ATTRIBUTION_WINDOW_MS,
) {

    init {
        require(attributionWindowMs > 0) { "attributionWindowMs must be positive" }
    }

    fun compute(
        appEvents: List<RawAppEvent>,
        usageEvents: List<RawUsageEvent>,
        launcherPackages: Set<String>,
        windowEndMs: Long,
    ): List<AppDayUsage> {
        val z = zone()
        val derived = sessionBuilder.build(usageEvents, windowEndMs)
        val sessions = derived.sessions
        val ordered = appEvents.filter { it.packageName !in launcherPackages }.sortedBy { it.timestampMs }

        val foregroundMs = HashMap<Pair<LocalDate, String>, Long>()
        val firstAfterUnlock = HashMap<Pair<LocalDate, String>, Int>()

        for (interval in intervals(ordered, windowEndMs)) {
            val effective = limitToSession(interval.startMs, interval.endMs, sessions) ?: continue
            splitByDay(effective.first, effective.second, z) { date, ms ->
                foregroundMs.merge(date to interval.packageName, ms, Long::plus)
            }
        }

        val foregroundEvents = ordered.filter { it.type == AppEventType.FOREGROUND }
        val foregroundTimes = LongArray(foregroundEvents.size) { foregroundEvents[it].timestampMs }
        for (unlock in derived.unlockTimestampsMs) {
            val index = firstIndexAtOrAfter(foregroundTimes, unlock)
            if (index >= foregroundTimes.size) continue
            if (foregroundTimes[index] - unlock > attributionWindowMs) continue
            val date = Instant.ofEpochMilli(unlock).atZone(z).toLocalDate()
            firstAfterUnlock.merge(date to foregroundEvents[index].packageName, 1, Int::plus)
        }

        val keys = HashSet<Pair<LocalDate, String>>().apply {
            addAll(foregroundMs.keys)
            addAll(firstAfterUnlock.keys)
        }
        return keys
            .groupBy({ it.first }, { it.second })
            .toSortedMap()
            .map { (date, packages) ->
                val entries = packages
                    .map { pkg ->
                        AppUsageEntry(
                            packageName = pkg,
                            foregroundMs = foregroundMs[date to pkg] ?: 0L,
                            firstAfterUnlockCount = firstAfterUnlock[date to pkg] ?: 0,
                        )
                    }
                    .sortedWith(compareByDescending<AppUsageEntry> { it.foregroundMs }.thenBy { it.packageName })
                AppDayUsage(date, entries)
            }
    }

    private data class Interval(val packageName: String, val startMs: Long, val endMs: Long)

    /** Foreground intervals per package from the ordered events; open ones end at [windowEndMs]. */
    private fun intervals(ordered: List<RawAppEvent>, windowEndMs: Long): List<Interval> {
        val open = HashMap<String, Long>()
        val out = ArrayList<Interval>()
        for (event in ordered) {
            when (event.type) {
                AppEventType.FOREGROUND -> open.putIfAbsent(event.packageName, event.timestampMs)
                AppEventType.BACKGROUND -> {
                    val start = open.remove(event.packageName)
                    if (start != null && event.timestampMs > start) {
                        out.add(Interval(event.packageName, start, event.timestampMs))
                    }
                }
            }
        }
        for ((pkg, start) in open) {
            if (windowEndMs > start) out.add(Interval(pkg, start, windowEndMs))
        }
        return out
    }

    /** The part of [startMs, endMs) inside the first screen session that overlaps it, or null. */
    private fun limitToSession(startMs: Long, endMs: Long, sessions: List<ScreenSession>): Pair<Long, Long>? {
        // Sessions are ascending and non-overlapping: binary search the first one ending after startMs.
        var low = 0
        var high = sessions.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (sessions[mid].endMs > startMs) high = mid else low = mid + 1
        }
        if (low >= sessions.size) return null
        val session = sessions[low]
        if (session.startMs >= endMs) return null
        val start = maxOf(startMs, session.startMs)
        val end = minOf(endMs, session.endMs)
        return if (end > start) start to end else null
    }

    private inline fun splitByDay(startMs: Long, endMs: Long, z: ZoneId, emit: (LocalDate, Long) -> Unit) {
        var date = Instant.ofEpochMilli(startMs).atZone(z).toLocalDate()
        var cursor = startMs
        while (cursor < endMs) {
            val dayEnd = DailyStatsCalculator.startOfDayMs(date.plusDays(1), z)
            val segmentEnd = minOf(endMs, maxOf(dayEnd, cursor + 1))
            emit(date, segmentEnd - cursor)
            cursor = segmentEnd
            date = date.plusDays(1)
        }
    }

    /** Index of the first element >= [value] in the ascending [sorted] (size when none). */
    private fun firstIndexAtOrAfter(sorted: LongArray, value: Long): Int {
        var low = 0
        var high = sorted.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (sorted[mid] < value) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        const val DEFAULT_ATTRIBUTION_WINDOW_MS = 60_000L
    }
}
