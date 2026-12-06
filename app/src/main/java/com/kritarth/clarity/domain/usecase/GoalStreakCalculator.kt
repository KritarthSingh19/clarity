package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.DailyGoalResult
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalProgress
import com.kritarth.clarity.domain.model.GoalSettings
import com.kritarth.clarity.domain.model.GoalStreak
import com.kritarth.clarity.domain.model.GoalStreaks
import java.time.LocalDate

/** Turns one day's numbers and the current limits into [DailyGoalResult]s. Pure Kotlin. */
class GoalProgressCalculator {

    fun evaluate(stats: DailyStats, goals: GoalSettings): DailyGoalResult = DailyGoalResult(
        date = stats.date,
        screenTime = goals.screenTimeLimitMs?.let { GoalProgress(GoalKind.SCREEN_TIME, stats.screenTimeMs, it) },
        unlocks = goals.unlockLimit?.let { GoalProgress(GoalKind.UNLOCKS, stats.unlockCount.toLong(), it.toLong()) },
    )

    fun evaluateAll(days: List<DailyStats>, goals: GoalSettings): List<DailyGoalResult> =
        days.map { evaluate(it, goals) }
}

/**
 * Consecutive days within a goal. Pure Kotlin.
 *
 * A day counts for a goal when it has data and is within the limit (`current <= limit`). Walking back from the
 * end day: a day without data breaks the streak, except the end day itself while it is still in progress
 * (not complete), which is skipped so the streak does not read 0 at 00:05. An end day that exceeds the limit
 * makes [GoalStreak.currentDays] 0. [GoalStreak.bestDays] is the longest run anywhere in the given days.
 * Limits are not versioned: today's limit is applied to the whole history.
 */
class GoalStreakCalculator {

    /**
     * @param days consecutive stored-or-empty days ascending, the last one being [endInclusive]
     *   (days after it are ignored).
     */
    fun compute(days: List<DailyStats>, goals: GoalSettings, endInclusive: LocalDate): GoalStreaks {
        val relevant = days.filter { !it.date.isAfter(endInclusive) }.sortedBy { it.date }
        return GoalStreaks(
            screenTime = goals.screenTimeLimitMs?.let { limit ->
                streak(GoalKind.SCREEN_TIME, relevant, endInclusive) { it.screenTimeMs <= limit }
            },
            unlocks = goals.unlockLimit?.let { limit ->
                streak(GoalKind.UNLOCKS, relevant, endInclusive) { it.unlockCount <= limit }
            },
        )
    }

    private fun streak(
        kind: GoalKind,
        days: List<DailyStats>,
        endInclusive: LocalDate,
        withinLimit: (DailyStats) -> Boolean,
    ): GoalStreak {
        val byDate = days.associateBy { it.date }

        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in days) {
            val continues = previous != null && previous.plusDays(1) == day.date
            val good = day.hasData && withinLimit(day)
            run = when {
                !good -> 0
                continues -> run + 1
                else -> 1
            }
            if (run > best) best = run
            previous = day.date
        }

        var current = 0
        var date = endInclusive
        val endDay = byDate[endInclusive]
        if (endDay == null || (!endDay.hasData && !endDay.isComplete)) {
            date = date.minusDays(1) // today has not produced data yet: neither counts nor breaks
        }
        while (true) {
            val day = byDate[date] ?: break
            if (!day.hasData || !withinLimit(day)) break
            current++
            date = date.minusDays(1)
        }
        return GoalStreak(kind, current, maxOf(best, current))
    }
}
