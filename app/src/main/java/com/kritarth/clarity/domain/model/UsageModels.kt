package com.kritarth.clarity.domain.model

import java.time.LocalDate

/** Kinds of on-device usage events Clarity cares about (mapped from UsageEvents.Event types). */
enum class UsageEventType {
    /** Screen turned on (UsageEvents.Event.SCREEN_INTERACTIVE). */
    SCREEN_INTERACTIVE,

    /** Screen turned off (UsageEvents.Event.SCREEN_NON_INTERACTIVE). */
    SCREEN_NON_INTERACTIVE,

    /** Keyguard (lock screen) dismissed: this is what counts as an "unlock" (KEYGUARD_HIDDEN). */
    KEYGUARD_HIDDEN,

    /** Keyguard shown (KEYGUARD_SHOWN). */
    KEYGUARD_SHOWN,

    /** Device booted (DEVICE_STARTUP); closes any open session conservatively. */
    DEVICE_STARTUP,

    /** Device shutting down (DEVICE_SHUTDOWN); closes any open session. */
    DEVICE_SHUTDOWN,
}

/** One raw event as read from UsageStatsManager. Never persisted verbatim beyond session derivation. */
data class RawUsageEvent(
    val type: UsageEventType,
    val timestampMs: Long,
)

/** One continuous screen-on period. [endMs] >= [startMs]. */
data class ScreenSession(
    val startMs: Long,
    val endMs: Long,
) {
    init {
        require(endMs >= startMs) { "Session end ($endMs) precedes start ($startMs)" }
    }

    val durationMs: Long get() = endMs - startMs
}

/** Aggregated numbers for one local calendar day. */
data class DailyStats(
    val date: LocalDate,
    val unlockCount: Int,
    val screenTimeMs: Long,
    val sessionCount: Int,
    val longestSessionMs: Long,
    /** Screen-on milliseconds per local hour 0..23; always exactly 24 entries. */
    val hourlyScreenMs: List<Long>,
    /** Unlocks per local hour 0..23; always exactly 24 entries. */
    val hourlyUnlocks: List<Int>,
    /** Epoch millis of the first unlock after the night (the day's wake time), or null if unknown. */
    val wakeTimeMs: Long?,
    /** False for a day still in progress (today) or one only partially covered by OS history. */
    val isComplete: Boolean,
) {
    init {
        require(hourlyScreenMs.size == HOURS_PER_DAY) { "hourlyScreenMs must have 24 entries" }
        require(hourlyUnlocks.size == HOURS_PER_DAY) { "hourlyUnlocks must have 24 entries" }
    }

    val hasData: Boolean get() = sessionCount > 0 || unlockCount > 0

    companion object {
        const val HOURS_PER_DAY = 24

        fun empty(date: LocalDate): DailyStats = DailyStats(
            date = date,
            unlockCount = 0,
            screenTimeMs = 0L,
            sessionCount = 0,
            longestSessionMs = 0L,
            hourlyScreenMs = List(HOURS_PER_DAY) { 0L },
            hourlyUnlocks = List(HOURS_PER_DAY) { 0 },
            wakeTimeMs = null,
            isComplete = false,
        )
    }
}

/** Where a [SleepWindow] came from. */
enum class SleepSource {
    /** Longest screen-off period overlapping 21:00-11:00, at least 3 hours. */
    ESTIMATED,

    /** Manually corrected by the user; never overwritten by re-estimation. */
    USER,
}

/**
 * The sleep of one night, keyed by the date of the morning it ended on ([nightEndingOn]).
 * [startMs] < [endMs], both epoch millis.
 */
data class SleepWindow(
    val nightEndingOn: LocalDate,
    val startMs: Long,
    val endMs: Long,
    val source: SleepSource,
) {
    init {
        require(endMs > startMs) { "Sleep end ($endMs) must be after start ($startMs)" }
    }

    val durationMs: Long get() = endMs - startMs

    companion object {
        /** Minimum length for an estimated window: 3 hours. */
        const val MIN_ESTIMATE_MS: Long = 3L * 60 * 60 * 1000
    }
}

/** Everything the Sleep screen needs to draw one night timeline. */
data class SleepNight(
    val nightEndingOn: LocalDate,
    /** Timeline range start: 18:00 on the previous day, epoch millis. */
    val rangeStartMs: Long,
    /** Timeline range end: 14:00 on [nightEndingOn], epoch millis. */
    val rangeEndMs: Long,
    val window: SleepWindow?,
    /** Screen sessions overlapping the range, clipped to it. */
    val sessions: List<ScreenSession>,
)

/** Trend ranges offered on the Trends screen. */
enum class TrendRange(val days: Int) {
    WEEK(7),
    MONTH(30),
}

/** Aggregates over a [TrendRange]; averages only count days with data. */
data class TrendSummary(
    val range: TrendRange,
    /** Exactly [TrendRange.days] entries, oldest first, the last one being today. */
    val days: List<DailyStats>,
    val averageScreenTimeMs: Long,
    val averageUnlocks: Int,
    val averageSleepMs: Long?,
    val busiestDay: LocalDate?,
)

/** Result of a sync/backfill pass. Failures are thrown, never swallowed. */
sealed interface SyncResult {
    /** Events were read; [daysUpdated] day rows were (re)written. */
    data class Updated(val daysUpdated: Int) : SyncResult

    /** Usage Access has not been granted; nothing was read. */
    data object PermissionMissing : SyncResult
}

/** Compact snapshot rendered by home-screen widgets. */
data class WidgetSnapshot(
    val date: LocalDate,
    val screenTimeMs: Long,
    val unlockCount: Int,
    val lastNightSleep: SleepWindow?,
    val updatedAtMs: Long,
    val hasUsageAccess: Boolean,
    /** Progress of today's active goals (empty when both goals are off). Added in v1.1; defaulted for compatibility. */
    val goalProgress: List<GoalProgress> = emptyList(),
)
