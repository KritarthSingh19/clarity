package com.kritarth.clarity.domain.model

import java.time.LocalDate

/** The two daily goals. */
enum class GoalKind {
    /** Total screen time per day. [GoalProgress] values are milliseconds. */
    SCREEN_TIME,

    /** Unlocks per day. [GoalProgress] values are counts. */
    UNLOCKS,
}

/** User-set daily limits. A null limit means that goal is off (the default for both). */
data class GoalSettings(
    val screenTimeLimitMs: Long? = null,
    val unlockLimit: Int? = null,
) {
    init {
        screenTimeLimitMs?.let {
            require(it in MIN_SCREEN_TIME_LIMIT_MS..MAX_SCREEN_TIME_LIMIT_MS) { "Screen time limit out of range: $it" }
        }
        unlockLimit?.let {
            require(it in MIN_UNLOCK_LIMIT..MAX_UNLOCK_LIMIT) { "Unlock limit out of range: $it" }
        }
    }

    val isAnyActive: Boolean get() = screenTimeLimitMs != null || unlockLimit != null

    companion object {
        const val MIN_SCREEN_TIME_LIMIT_MS: Long = 15L * 60 * 1000
        const val MAX_SCREEN_TIME_LIMIT_MS: Long = 16L * 60 * 60 * 1000
        const val MIN_UNLOCK_LIMIT = 5
        const val MAX_UNLOCK_LIMIT = 500
    }
}

/** Where one day stands against one goal. [current] and [limit] share the unit of [kind]. */
data class GoalProgress(
    val kind: GoalKind,
    val current: Long,
    val limit: Long,
) {
    init {
        require(limit > 0L) { "limit must be > 0" }
        require(current >= 0L) { "current must be >= 0" }
    }

    /** current / limit, not capped (1.25 = 25 % over). */
    val fraction: Float get() = current.toFloat() / limit.toFloat()

    /** True once the limit is passed (current > limit). Reaching it exactly is still within the goal. */
    val isExceeded: Boolean get() = current > limit

    val remaining: Long get() = (limit - current).coerceAtLeast(0L)
    val over: Long get() = (current - limit).coerceAtLeast(0L)
}

/** Goal status for one date; a null entry means that goal is off. */
data class DailyGoalResult(
    val date: LocalDate,
    val screenTime: GoalProgress?,
    val unlocks: GoalProgress?,
) {
    val hasActiveGoal: Boolean get() = screenTime != null || unlocks != null

    /** All active goals are within their limit (true when no goal is active). */
    val isMet: Boolean get() = screenTime?.isExceeded != true && unlocks?.isExceeded != true

    val progress: List<GoalProgress> get() = listOfNotNull(screenTime, unlocks)
}

/**
 * Consecutive days within a goal. [currentDays] counts back from the end day: an end day that is still in
 * progress counts while it is within the limit, and resets the streak to 0 once exceeded. Days without any
 * data break the streak. [bestDays] is the longest streak inside the evaluated history.
 * Limits are not versioned: today's limit is applied to the whole history.
 */
data class GoalStreak(
    val kind: GoalKind,
    val currentDays: Int,
    val bestDays: Int,
)

/** Streaks per goal; null when that goal is off. */
data class GoalStreaks(
    val screenTime: GoalStreak?,
    val unlocks: GoalStreak?,
) {
    companion object {
        val NONE = GoalStreaks(screenTime = null, unlocks = null)
    }
}
