package com.kritarth.clarity.data.repository

import com.kritarth.clarity.domain.model.InsightsReport
import com.kritarth.clarity.domain.model.SleepInsights
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.domain.repository.AppUsageRepository
import com.kritarth.clarity.domain.repository.GoalsRepository
import com.kritarth.clarity.domain.repository.InsightsRepository
import com.kritarth.clarity.domain.repository.SleepInsightsRepository
import com.kritarth.clarity.domain.repository.SleepRepository
import com.kritarth.clarity.domain.repository.UsageRepository
import com.kritarth.clarity.domain.repository.WeeklyReportRepository
import com.kritarth.clarity.domain.repository.WellbeingSettingsRepository
import com.kritarth.clarity.domain.usecase.InsightsCalculator
import com.kritarth.clarity.domain.usecase.SleepInsightsCalculator
import com.kritarth.clarity.domain.usecase.WeeklyReportCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Sleep consistency, debt and regularity from the stored windows (user corrections included) and the target. */
class SleepInsightsRepositoryImpl(
    private val sleep: SleepRepository,
    private val settings: WellbeingSettingsRepository,
    private val calculator: SleepInsightsCalculator = SleepInsightsCalculator(),
) : SleepInsightsRepository {

    override fun observeInsights(endInclusive: LocalDate): Flow<SleepInsights> {
        val start = endInclusive.minusDays((SleepInsights.REGULARITY_DAYS - 1).toLong())
        val target = settings.settings.map { it.sleepTargetMs }.distinctUntilChanged()
        return combine(sleep.observeSleepRange(start, endInclusive), target) { windows, targetMs ->
            calculator.compute(windows, endInclusive, targetMs)
        }.distinctUntilChanged()
    }
}

/** Weekly report card computed on the fly from stored days; nothing extra is stored. */
class WeeklyReportRepositoryImpl(
    private val usage: UsageRepository,
    private val sleep: SleepRepository,
    private val goals: GoalsRepository,
    private val calculator: WeeklyReportCalculator = WeeklyReportCalculator(),
) : WeeklyReportRepository {

    override fun observeReport(weekEnd: LocalDate): Flow<WeeklyReport?> {
        require(weekEnd.dayOfWeek == WeeklyReport.NOTIFY_DAY) { "A report week ends on a Sunday, got $weekEnd" }
        val weekStart = calculator.weekStart(weekEnd)
        return combine(
            usage.observeRange(weekStart.minusDays(7), weekEnd),
            sleep.observeSleepRange(weekStart, weekEnd),
            goals.observeStreaks(weekEnd),
        ) { days, windows, streaks -> calculator.compute(weekEnd, days, windows, streaks) }
            .distinctUntilChanged()
    }
}

/** Insights over the last 30 days of daily stats and per-app rows. */
class InsightsRepositoryImpl(
    private val usage: UsageRepository,
    private val apps: AppUsageRepository,
    private val calculator: InsightsCalculator = InsightsCalculator(),
) : InsightsRepository {

    override fun observeInsights(endInclusive: LocalDate): Flow<InsightsReport> {
        val start = endInclusive.minusDays((InsightsReport.WINDOW_DAYS - 1).toLong())
        return combine(usage.observeRange(start, endInclusive), apps.observeRange(start, endInclusive)) { days, perApp ->
            calculator.compute(days, perApp)
        }.distinctUntilChanged()
    }
}
