package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalProgress
import com.kritarth.clarity.domain.model.GoalSettings
import com.kritarth.clarity.domain.model.GoalStreaks
import com.kritarth.clarity.stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoalCalculatorsTest {

    private val base = LocalDate.of(2025, 1, 1)
    private fun d(n: Int): LocalDate = base.plusDays(n.toLong())

    private val goals = GoalSettings(screenTimeLimitMs = 2 * HOUR_MS, unlockLimit = 50)
    private val streaks = GoalStreakCalculator()
    private val progress = GoalProgressCalculator()

    private fun day(
        n: Int,
        screenMs: Long = HOUR_MS,
        unlocks: Int = 10,
        complete: Boolean = true,
    ): DailyStats = stats(d(n), screenMs, unlocks, sessions = 1).copy(isComplete = complete)

    private fun noData(n: Int, complete: Boolean = true): DailyStats = DailyStats.empty(d(n)).copy(isComplete = complete)

    // ---- GoalSettings ----

    @Test
    fun goalSettings_defaultsAreOff() {
        val s = GoalSettings()
        assertNull(s.screenTimeLimitMs)
        assertNull(s.unlockLimit)
        assertFalse(s.isAnyActive)
        assertTrue(GoalSettings(unlockLimit = 50).isAnyActive)
        assertTrue(GoalSettings(screenTimeLimitMs = 2 * HOUR_MS).isAnyActive)
    }

    @Test
    fun goalSettings_screenTimeBounds() {
        GoalSettings(screenTimeLimitMs = GoalSettings.MIN_SCREEN_TIME_LIMIT_MS)
        GoalSettings(screenTimeLimitMs = GoalSettings.MAX_SCREEN_TIME_LIMIT_MS)
        assertThrows(IllegalArgumentException::class.java) {
            GoalSettings(screenTimeLimitMs = GoalSettings.MIN_SCREEN_TIME_LIMIT_MS - 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GoalSettings(screenTimeLimitMs = GoalSettings.MAX_SCREEN_TIME_LIMIT_MS + 1)
        }
        assertThrows(IllegalArgumentException::class.java) { GoalSettings(screenTimeLimitMs = 0L) }
    }

    @Test
    fun goalSettings_unlockBounds() {
        GoalSettings(unlockLimit = GoalSettings.MIN_UNLOCK_LIMIT)
        GoalSettings(unlockLimit = GoalSettings.MAX_UNLOCK_LIMIT)
        assertThrows(IllegalArgumentException::class.java) { GoalSettings(unlockLimit = GoalSettings.MIN_UNLOCK_LIMIT - 1) }
        assertThrows(IllegalArgumentException::class.java) { GoalSettings(unlockLimit = GoalSettings.MAX_UNLOCK_LIMIT + 1) }
        assertThrows(IllegalArgumentException::class.java) { GoalSettings(unlockLimit = -3) }
    }

    // ---- GoalProgress ----

    @Test
    fun goalProgress_reachingTheLimitExactlyIsStillWithinTheGoal() {
        val p = GoalProgress(GoalKind.UNLOCKS, 50, 50)
        assertFalse(p.isExceeded)
        assertEquals(1f, p.fraction, 0f)
        assertEquals(0L, p.remaining)
        assertEquals(0L, p.over)
    }

    @Test
    fun goalProgress_oneOverIsExceeded_andFractionIsNotCapped() {
        val p = GoalProgress(GoalKind.UNLOCKS, 51, 50)
        assertTrue(p.isExceeded)
        assertEquals(1, p.over.toInt())
        assertEquals(0L, p.remaining)
        assertEquals(1.25f, GoalProgress(GoalKind.SCREEN_TIME, 5, 4).fraction, 0f)
    }

    @Test
    fun goalProgress_belowLimitHasRemaining() {
        val p = GoalProgress(GoalKind.SCREEN_TIME, HOUR_MS, 2 * HOUR_MS)
        assertEquals(HOUR_MS, p.remaining)
        assertEquals(0.5f, p.fraction, 0f)
    }

    @Test
    fun goalProgress_rejectsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) { GoalProgress(GoalKind.UNLOCKS, 1, 0) }
        assertThrows(IllegalArgumentException::class.java) { GoalProgress(GoalKind.UNLOCKS, -1, 10) }
    }

    // ---- GoalProgressCalculator ----

    @Test
    fun evaluate_withGoalsOff_hasNoActiveGoal_andCountsAsMet() {
        val result = progress.evaluate(day(0, screenMs = 20 * HOUR_MS, unlocks = 900), GoalSettings())
        assertNull(result.screenTime)
        assertNull(result.unlocks)
        assertFalse(result.hasActiveGoal)
        assertTrue(result.isMet)
        assertTrue(result.progress.isEmpty())
    }

    @Test
    fun evaluate_usesDayNumbersAndLimits() {
        val result = progress.evaluate(day(0, screenMs = 90 * MINUTE_MS, unlocks = 20), goals)
        assertEquals(GoalProgress(GoalKind.SCREEN_TIME, 90 * MINUTE_MS, 2 * HOUR_MS), result.screenTime)
        assertEquals(GoalProgress(GoalKind.UNLOCKS, 20, 50), result.unlocks)
        assertEquals(d(0), result.date)
        assertTrue(result.isMet)
        assertEquals(2, result.progress.size)
    }

    @Test
    fun evaluate_exactlyAtTheLimitIsMet_oneUnitOverIsNot() {
        assertTrue(progress.evaluate(day(0, screenMs = 2 * HOUR_MS, unlocks = 50), goals).isMet)
        assertFalse(progress.evaluate(day(0, screenMs = 2 * HOUR_MS + 1, unlocks = 50), goals).isMet)
        assertFalse(progress.evaluate(day(0, screenMs = HOUR_MS, unlocks = 51), goals).isMet)
    }

    @Test
    fun evaluate_emptyDay_isWithinEveryLimit() {
        val result = progress.evaluate(noData(0), goals)
        assertTrue(result.isMet)
        assertEquals(0f, result.screenTime!!.fraction, 0f)
    }

    @Test
    fun evaluateAll_keepsOrderAndSize() {
        val results = progress.evaluateAll(listOf(day(2), day(0), day(1)), goals)
        assertEquals(listOf(d(2), d(0), d(1)), results.map { it.date })
    }

    // ---- GoalStreakCalculator ----

    @Test
    fun streaks_withGoalsOff_areNull() {
        assertEquals(GoalStreaks.NONE, streaks.compute(listOf(day(0)), GoalSettings(), d(0)))
    }

    @Test
    fun streaks_countConsecutiveDaysWithinLimit() {
        val result = streaks.compute(listOf(day(0), day(1), day(2)), goals, d(2))
        assertEquals(3, result.screenTime!!.currentDays)
        assertEquals(3, result.screenTime!!.bestDays)
        assertEquals(3, result.unlocks!!.currentDays)
        assertEquals(GoalKind.SCREEN_TIME, result.screenTime!!.kind)
        assertEquals(GoalKind.UNLOCKS, result.unlocks!!.kind)
    }

    @Test
    fun streaks_dayExactlyAtTheLimitCounts() {
        val result = streaks.compute(listOf(day(0, screenMs = 2 * HOUR_MS, unlocks = 50)), goals, d(0))
        assertEquals(1, result.screenTime!!.currentDays)
        assertEquals(1, result.unlocks!!.currentDays)
    }

    @Test
    fun streaks_exceededEndDayResetsCurrent_butBestIsKept() {
        val result = streaks.compute(listOf(day(0), day(1), day(2, screenMs = 3 * HOUR_MS)), goals, d(2))
        assertEquals(0, result.screenTime!!.currentDays)
        assertEquals(2, result.screenTime!!.bestDays)
        assertEquals(3, result.unlocks!!.currentDays) // the unlock goal is independent
    }

    @Test
    fun streaks_exceededEndDayThatIsStillInProgress_alsoResets() {
        val result = streaks.compute(listOf(day(0), day(1, screenMs = 3 * HOUR_MS, complete = false)), goals, d(1))
        assertEquals(0, result.screenTime!!.currentDays)
    }

    @Test
    fun streaks_inProgressEndDayWithinLimit_counts() {
        val result = streaks.compute(listOf(day(0), day(1, complete = false)), goals, d(1))
        assertEquals(2, result.screenTime!!.currentDays)
    }

    @Test
    fun streaks_todayWithoutDataYet_isSkippedInsteadOfBreaking() {
        val result = streaks.compute(listOf(day(0), day(1), noData(2, complete = false)), goals, d(2))
        assertEquals(2, result.screenTime!!.currentDays)
        assertEquals(2, result.unlocks!!.bestDays)
    }

    @Test
    fun streaks_endDayMissingFromTheList_isTreatedLikeAnInProgressDay() {
        val result = streaks.compute(listOf(day(0), day(1)), goals, d(2))
        assertEquals(2, result.screenTime!!.currentDays)
    }

    @Test
    fun streaks_completedDayWithoutData_breaksTheStreak() {
        val result = streaks.compute(listOf(day(0), day(1), noData(2), day(3), day(4)), goals, d(4))
        assertEquals(2, result.screenTime!!.currentDays)
        assertEquals(2, result.screenTime!!.bestDays)

        val endedOnEmpty = streaks.compute(listOf(day(0), day(1), noData(2)), goals, d(2))
        assertEquals(0, endedOnEmpty.screenTime!!.currentDays)
        assertEquals(2, endedOnEmpty.screenTime!!.bestDays)
    }

    @Test
    fun streaks_bestIsTheLongestRunAnywhere() {
        val days = listOf(day(0), day(1), day(2), day(3), day(4, unlocks = 99), day(5))
        val result = streaks.compute(days, goals, d(5))
        assertEquals(1, result.unlocks!!.currentDays)
        assertEquals(4, result.unlocks!!.bestDays)
        assertEquals(6, result.screenTime!!.currentDays)
    }

    @Test
    fun streaks_missingDatesInTheListBreakRuns() {
        val result = streaks.compute(listOf(day(0), day(1), day(3), day(4)), goals, d(4))
        assertEquals(2, result.screenTime!!.currentDays)
        assertEquals(2, result.screenTime!!.bestDays)
    }

    @Test
    fun streaks_daysAfterTheEndDayAreIgnored() {
        val days = listOf(day(0), day(1), day(2), day(3, screenMs = 9 * HOUR_MS))
        val result = streaks.compute(days, goals, d(2))
        assertEquals(3, result.screenTime!!.currentDays)
        assertEquals(3, result.screenTime!!.bestDays)
    }

    @Test
    fun streaks_unsortedInputGivesTheSameResult() {
        val sorted = streaks.compute(listOf(day(0), day(1), day(2)), goals, d(2))
        val shuffled = streaks.compute(listOf(day(2), day(0), day(1)), goals, d(2))
        assertEquals(sorted, shuffled)
    }

    @Test
    fun streaks_noDaysAtAll_areZero() {
        val result = streaks.compute(emptyList(), goals, d(0))
        assertEquals(0, result.screenTime!!.currentDays)
        assertEquals(0, result.screenTime!!.bestDays)
    }
}
