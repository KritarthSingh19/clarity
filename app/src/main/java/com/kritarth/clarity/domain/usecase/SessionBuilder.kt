package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.UsageEventType

/** Sessions and unlock timestamps derived from raw events. */
data class DerivedUsage(
    /** Screen-on sessions, ascending by start, never overlapping, each with a positive duration. */
    val sessions: List<ScreenSession>,
    /** Unlock (KEYGUARD_HIDDEN) timestamps, ascending, deduplicated. */
    val unlockTimestampsMs: List<Long>,
)

/**
 * Turns the raw event stream into screen sessions and unlocks. Pure Kotlin, no Android types.
 *
 * - A session starts at SCREEN_INTERACTIVE and ends at the next SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN or
 *   DEVICE_STARTUP. A repeated SCREEN_INTERACTIVE while a session is open is ignored.
 * - A session still open at the end of the stream ends at `windowEndMs` (the query end time).
 * - A closing event without an open session (its start lies before the window) is ignored: nothing is invented.
 * - Unlocks are KEYGUARD_HIDDEN events; one closer than [unlockDedupMs] to the previous kept unlock is dropped.
 */
class SessionBuilder(private val unlockDedupMs: Long = DEFAULT_UNLOCK_DEDUP_MS) {

    init {
        require(unlockDedupMs >= 0) { "unlockDedupMs must not be negative" }
    }

    fun build(events: List<RawUsageEvent>, windowEndMs: Long): DerivedUsage {
        val ordered = events.sortedBy { it.timestampMs } // stable: equal timestamps keep source order
        val sessions = ArrayList<ScreenSession>()
        val unlocks = ArrayList<Long>()
        var openSince: Long? = null
        var lastUnlock: Long? = null

        for (event in ordered) {
            when (event.type) {
                UsageEventType.SCREEN_INTERACTIVE -> if (openSince == null) openSince = event.timestampMs

                UsageEventType.SCREEN_NON_INTERACTIVE,
                UsageEventType.DEVICE_SHUTDOWN,
                UsageEventType.DEVICE_STARTUP,
                -> {
                    val start = openSince
                    if (start != null) {
                        addIfPositive(sessions, start, event.timestampMs)
                        openSince = null
                    }
                }

                UsageEventType.KEYGUARD_HIDDEN -> {
                    val previous = lastUnlock
                    if (previous == null || event.timestampMs - previous > unlockDedupMs) {
                        unlocks.add(event.timestampMs)
                        lastUnlock = event.timestampMs
                    }
                }

                UsageEventType.KEYGUARD_SHOWN -> Unit
            }
        }

        val stillOpen = openSince
        if (stillOpen != null) {
            addIfPositive(sessions, stillOpen, maxOf(stillOpen, windowEndMs))
        }
        return DerivedUsage(sessions, unlocks)
    }

    private fun addIfPositive(target: MutableList<ScreenSession>, startMs: Long, endMs: Long) {
        if (endMs > startMs) target.add(ScreenSession(startMs, endMs))
    }

    companion object {
        const val DEFAULT_UNLOCK_DEDUP_MS = 1_000L
    }
}
