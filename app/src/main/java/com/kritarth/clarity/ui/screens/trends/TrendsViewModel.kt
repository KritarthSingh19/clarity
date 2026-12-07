package com.kritarth.clarity.ui.screens.trends

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.Insight
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.TrendRange
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.AppInfoResolver
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.ui.components.AppListUi
import com.kritarth.clarity.ui.components.DayPoint
import com.kritarth.clarity.ui.components.InsightsUi
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.screens.apps.toAppList
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class TrendsPhase { Loading, Content, Failed }

@Immutable
data class TrendsUi(
    val phase: TrendsPhase,
    val range: TrendRange,
    /** Exactly [TrendRange.days] points, oldest first, the last one being today. */
    val days: List<DayPoint>,
    val averageScreenMs: Long,
    val averageUnlocks: Int,
    val averageSleepMs: Long?,
    val hasData: Boolean,
    val highestScreenIndex: Int,
    val highestUnlockIndex: Int,
    /** The date of the last entry of [days] (today). */
    val endDate: LocalDate,
)

/** Trends: 7 or 30 days of screen time and unlocks, plus average sleep. Averages count only days with data. */
class TrendsViewModel(private val graph: AppGraph, private val features: FeatureGraph) : ViewModel() {

    private val _range = MutableStateFlow(TrendRange.WEEK)
    val range: StateFlow<TrendRange> = _range.asStateFlow()
    private val retryTrigger = MutableStateFlow(0)

    val resolver: AppInfoResolver get() = features.appInfoResolver

    private val _selectedDay = MutableStateFlow<LocalDate?>(null)

    /** The day picked in the day strip; null means today. */
    val selectedDay: StateFlow<LocalDate?> = _selectedDay.asStateFlow()
    private val appsRetry = MutableStateFlow(0)

    fun selectDay(day: LocalDate) {
        _selectedDay.value = day
    }

    fun retryApps() {
        appsRetry.update { it + 1 }
    }

    /** The top apps of the selected day (three rows on Trends). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val apps: StateFlow<AppListUi> = combine(dateTicker(), _selectedDay, appsRetry) { today, picked, _ -> picked ?: today }
        .flatMapLatest { day -> features.appUsageRepository.observeDay(day).toAppList(day, features.appInfoResolver, TOP_APPS) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppListUi.loading(LocalDate.now()))

    /** Insights over the last 30 days; a hint with progress is shown until there are 7 days of data. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val insights: StateFlow<InsightsUi> = dateTicker()
        .flatMapLatest { today ->
            features.insightsRepository.observeInsights(today).map { report ->
                val packages = report.insights.filterIsInstance<Insight.FollowingApp>().map { it.packageName }
                val labels = if (packages.isEmpty()) {
                    emptyMap()
                } else {
                    features.appInfoResolver.resolve(packages).mapValues { it.value.label }
                }
                InsightsUi(LoadPhase.Content, report, labels)
            }
        }
        .catch { e ->
            Log.e(TAG, "insights flow failed: ${e.javaClass.simpleName}")
            emit(InsightsUi(LoadPhase.Failed, null, emptyMap()))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUi.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<TrendsUi> = combine(_range, dateTicker(), retryTrigger) { range, today, _ -> range to today }
        .flatMapLatest { (range, today) -> build(range, today) }
        .flowOn(Dispatchers.Default)
        .catch { e ->
            Log.e(TAG, "trends flow failed: ${e.javaClass.simpleName}")
            emit(placeholder(TrendsPhase.Failed, _range.value))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), placeholder(TrendsPhase.Loading, TrendRange.WEEK))

    fun selectRange(range: TrendRange) {
        _range.value = range
    }

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    private fun build(range: TrendRange, today: LocalDate): Flow<TrendsUi> {
        val start = today.minusDays(range.days - 1L)
        return combine(
            graph.usageRepository.observeRange(start, today),
            graph.sleepRepository.observeSleepRange(start, today),
        ) { stats, sleep -> buildUi(range, today, stats, sleep) }
    }

    private fun buildUi(range: TrendRange, today: LocalDate, stats: List<DailyStats>, sleep: List<SleepWindow>): TrendsUi {
        val locale = Locale.getDefault()
        val weekdayNarrow = TextStyle.NARROW
        val full = DateTimeFormatter.ofPattern("EEE d MMM", locale)
        val monthLabel = DateTimeFormatter.ofPattern("d MMM", locale)
        val byDate = stats.associateBy { it.date }
        val points = List(range.days) { index ->
            val date = today.minusDays((range.days - 1 - index).toLong())
            val day = byDate[date] ?: DailyStats.empty(date)
            val axis = when {
                range == TrendRange.WEEK -> date.dayOfWeek.getDisplayName(weekdayNarrow, locale)
                (range.days - 1 - index) % 7 == 0 -> monthLabel.format(date)
                else -> ""
            }
            DayPoint(
                screenMs = day.screenTimeMs,
                unlocks = day.unlockCount,
                hasData = day.hasData,
                complete = day.isComplete,
                isToday = date == today,
                axisLabel = axis,
                fullLabel = full.format(date),
            )
        }
        val withData = points.filter { it.hasData }
        return TrendsUi(
            phase = TrendsPhase.Content,
            range = range,
            days = points,
            averageScreenMs = if (withData.isEmpty()) 0L else withData.sumOf { it.screenMs } / withData.size,
            averageUnlocks = if (withData.isEmpty()) 0 else withData.sumOf { it.unlocks } / withData.size,
            averageSleepMs = if (sleep.isEmpty()) null else sleep.sumOf { it.durationMs } / sleep.size,
            hasData = withData.isNotEmpty(),
            highestScreenIndex = points.indices.filter { points[it].hasData }.maxByOrNull { points[it].screenMs } ?: -1,
            highestUnlockIndex = points.indices.filter { points[it].hasData }.maxByOrNull { points[it].unlocks } ?: -1,
            endDate = today,
        )
    }

    private fun placeholder(phase: TrendsPhase, range: TrendRange) = TrendsUi(
        phase = phase,
        range = range,
        days = emptyList(),
        averageScreenMs = 0L,
        averageUnlocks = 0,
        averageSleepMs = null,
        hasData = false,
        highestScreenIndex = -1,
        highestUnlockIndex = -1,
        endDate = LocalDate.now(),
    )

    private fun dateTicker(): Flow<LocalDate> = flow {
        while (true) {
            val now = ZonedDateTime.now()
            emit(now.toLocalDate())
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, nextMidnight).toMillis() + 500L)
        }
    }.distinctUntilChanged()

    companion object {
        private const val TAG = "ClarityTrends"
        private const val TOP_APPS = 3

        fun factory(graph: AppGraph, features: FeatureGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { TrendsViewModel(graph, features) }
        }
    }
}
