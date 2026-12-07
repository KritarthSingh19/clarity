package com.kritarth.clarity.data.repository

import com.kritarth.clarity.domain.model.DailyGoalResult
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalSettings
import com.kritarth.clarity.domain.model.GoalStreaks
import com.kritarth.clarity.domain.model.NotificationKind
import com.kritarth.clarity.domain.repository.GoalsRepository
import com.kritarth.clarity.domain.repository.NotificationLedger
import com.kritarth.clarity.domain.repository.Notifier
import com.kritarth.clarity.domain.repository.UsageRepository
import com.kritarth.clarity.domain.repository.WellbeingSettingsRepository
import com.kritarth.clarity.domain.usecase.GoalProgressCalculator
import com.kritarth.clarity.domain.usecase.GoalStreakCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Goal progress from stored daily stats and the current limits, streaks, and the single calm nudge per goal per day.
 *
 * Notifications: nothing is claimed or posted unless [Notifier.canPost] is true, so granting the permission later
 * the same day can still deliver the one note. A claimed (kind, day) pair is never posted again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GoalsRepositoryImpl(
    private val usage: UsageRepository,
    private val settings: WellbeingSettingsRepository,
    private val ledger: NotificationLedger,
    private val notifier: Notifier,
    private val progress: GoalProgressCalculator = GoalProgressCalculator(),
    private val streaks: GoalStreakCalculator = GoalStreakCalculator(),
    private val today: () -> LocalDate = { LocalDate.now() },
) : GoalsRepository {

    private val goals: Flow<GoalSettings> = settings.settings.map { it.goals }.distinctUntilChanged()

    override fun observeProgress(date: LocalDate): Flow<DailyGoalResult> =
        combine(usage.observeDay(date), goals) { stats, g -> progress.evaluate(stats, g) }.distinctUntilChanged()

    override fun observeHistory(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<DailyGoalResult>> =
        combine(usage.observeRange(startInclusive, endInclusive), goals) { days, g -> progress.evaluateAll(days, g) }
            .distinctUntilChanged()

    override fun observeStreaks(endInclusive: LocalDate): Flow<GoalStreaks> =
        usage.observeEarliestDate().flatMapLatest { earliest ->
            val days: Flow<List<DailyStats>> =
                if (earliest == null || earliest.isAfter(endInclusive)) flowOf(emptyList())
                else usage.observeRange(earliest, endInclusive)
            combine(days, goals) { stored, g -> streaks.compute(stored, g, endInclusive) }
        }.distinctUntilChanged()

    override suspend fun notifyIfExceeded(): List<GoalKind> {
        val day = today()
        val limits = settings.settings.first().goals
        if (!limits.isAnyActive) return emptyList()
        val result = progress.evaluate(usage.observeDay(day).first(), limits)
        val exceeded = result.progress.filter { it.isExceeded }
        if (exceeded.isEmpty() || !notifier.canPost()) return emptyList()

        val notified = ArrayList<GoalKind>()
        for (p in exceeded) {
            val kind = when (p.kind) {
                GoalKind.SCREEN_TIME -> NotificationKind.GOAL_SCREEN_TIME
                GoalKind.UNLOCKS -> NotificationKind.GOAL_UNLOCKS
            }
            if (ledger.tryClaim(kind, day)) {
                notifier.postGoalExceeded(p)
                notified.add(p.kind)
            }
        }
        return notified
    }
}
