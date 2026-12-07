package com.kritarth.clarity.ui.screens.today

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.Insight
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.AppInfoResolver
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.ui.components.AppListUi
import com.kritarth.clarity.ui.components.GoalsUi
import com.kritarth.clarity.ui.components.HourlyUi
import com.kritarth.clarity.ui.components.InsightsUi
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.ReportEntryUi
import com.kritarth.clarity.ui.readyReportWeekEndFlow
import com.kritarth.clarity.ui.screens.apps.toAppList
import com.kritarth.clarity.ui.todayFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

enum class TodayPhase { Loading, Content, Failed }

@Immutable
data class LastNightUi(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val corrected: Boolean,
)

@Immutable
data class TodayUi(
    val phase: TodayPhase,
    val date: LocalDate,
    val screenTimeMs: Long,
    val unlockCount: Int,
    val sessionCount: Int,
    val longestSessionMs: Long,
    val wakeTimeMs: Long?,
    val hourly: HourlyUi,
    /** Screen time relative to the usual day, 0..2 (1 = usual). */
    val ringFraction: Float,
    /** Percent above (positive) or below (negative) the usual day; null without a reference or data. */
    val vsUsualPercent: Int?,
    /** The "usual day" the ring is measured against (average of recent complete days, or a fixed 6 h). */
    val usualMs: Long,
    val lastNight: LastNightUi?,
    val axisStartMs: Long,
    val axisEndMs: Long,
    val hasData: Boolean,
) {
    companion object {
        fun placeholder(phase: TodayPhase): TodayUi {
            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()
            return TodayUi(
                phase = phase,
                date = today,
                screenTimeMs = 0L,
                unlockCount = 0,
                sessionCount = 0,
                longestSessionMs = 0L,
                wakeTimeMs = null,
                hourly = HourlyUi(List(24) { 0L }, List(24) { 0 }, 23),
                ringFraction = 0f,
                vsUsualPercent = null,
                usualMs = 6L * 60 * 60 * 1000,
                lastNight = null,
                axisStartMs = axisStart(today, zone),
                axisEndMs = axisEnd(today, zone),
                hasData = false,
            )
        }

        fun axisStart(today: LocalDate, zone: ZoneId): Long =
            today.minusDays(1).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()

        fun axisEnd(today: LocalDate, zone: ZoneId): Long =
            today.atTime(11, 0).atZone(zone).toInstant().toEpochMilli()
    }
}

/** Today screen state: today's stats, the usual-day reference and last night's sleep. */
class TodayViewModel(private val graph: AppGraph, private val features: FeatureGraph) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<TodayUi> = retryTrigger
        .flatMapLatest { build() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi.placeholder(TodayPhase.Loading))

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun build(): Flow<TodayUi> = dateTicker()
        .flatMapLatest { today ->
            combine(
                graph.usageRepository.observeDay(today),
                graph.usageRepository.observeRange(today.minusDays(HISTORY_DAYS), today.minusDays(1)),
                graph.sleepRepository.observeSleep(today),
            ) { day, history, sleep -> buildUi(today, day, history, sleep) }
        }
        .flowOn(Dispatchers.Default)
        .catch { e ->
            Log.e(TAG, "today flow failed: ${e.javaClass.simpleName}")
            emit(TodayUi.placeholder(TodayPhase.Failed))
        }

    private fun buildUi(
        today: LocalDate,
        day: DailyStats,
        history: List<DailyStats>,
        sleep: SleepWindow?,
    ): TodayUi {
        val zone = ZoneId.systemDefault()
        val reference = history.filter { it.isComplete && it.hasData }
        val hasReference = reference.size >= MIN_REFERENCE_DAYS
        val usualMs = if (hasReference) reference.sumOf { it.screenTimeMs } / reference.size else FALLBACK_USUAL_MS
        val fraction = if (usualMs > 0L) (day.screenTimeMs.toFloat() / usualMs).coerceIn(0f, 2f) else 0f
        val vs = if (hasReference && usualMs > 0L && day.hasData) {
            ((day.screenTimeMs.toDouble() / usualMs - 1.0) * 100.0).roundToInt()
        } else {
            null
        }
        return TodayUi(
            phase = TodayPhase.Content,
            date = today,
            screenTimeMs = day.screenTimeMs,
            unlockCount = day.unlockCount,
            sessionCount = day.sessionCount,
            longestSessionMs = day.longestSessionMs,
            wakeTimeMs = day.wakeTimeMs,
            hourly = HourlyUi(day.hourlyScreenMs, day.hourlyUnlocks, LocalTime.now(zone).hour),
            ringFraction = fraction,
            vsUsualPercent = vs,
            usualMs = usualMs,
            lastNight = sleep?.let {
                LastNightUi(it.startMs, it.endMs, it.durationMs, it.source == SleepSource.USER)
            },
            axisStartMs = TodayUi.axisStart(today, zone),
            axisEndMs = TodayUi.axisEnd(today, zone),
            hasData = day.hasData,
        )
    }

    /** Emits the current date now and again right after every local midnight. */
    private fun dateTicker(): Flow<LocalDate> = flow {
        while (true) {
            val now = ZonedDateTime.now()
            emit(now.toLocalDate())
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, nextMidnight).toMillis() + 500L)
        }
    }.distinctUntilChanged()

    // ---- v1.1: each extra section has its own flow, so a problem in one never blanks the v1.0 screen ----

    val resolver: AppInfoResolver get() = features.appInfoResolver

    /** Goal progress and streaks for today; both null while no goal exists (the card is then absent). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val goals: StateFlow<GoalsUi> = todayFlow()
        .flatMapLatest { today ->
            combine(
                features.goalsRepository.observeProgress(today),
                features.goalsRepository.observeStreaks(today),
            ) { progress, streaks -> GoalsUi(progress, streaks) }
        }
        .catch { e ->
            Log.e(TAG, "goals flow failed: ${e.javaClass.simpleName}")
            emit(GoalsUi(null, null))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsUi(null, null))

    private val appsRetry = MutableStateFlow(0)

    /** Top five apps of today. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val topApps: StateFlow<AppListUi> = combine(todayFlow(), appsRetry) { today, _ -> today }
        .flatMapLatest { today -> features.appUsageRepository.observeDay(today).toAppList(today, features.appInfoResolver, TOP_APPS) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppListUi.loading(LocalDate.now()))

    fun retryApps() {
        appsRetry.update { it + 1 }
    }

    /** Insights over the last 30 days (shown only with at least 7 days of data). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val insights: StateFlow<InsightsUi> = todayFlow()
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

    /** The weekly report entry card; null when the newest report has no data. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val report: StateFlow<ReportEntryUi?> = readyReportWeekEndFlow()
        .flatMapLatest { weekEnd ->
            features.weeklyReportRepository.observeReport(weekEnd).map { r ->
                r?.let { ReportEntryUi(it.weekStart, it.weekEnd, it.totals.averageScreenMs) }
            }
        }
        .catch { e ->
            Log.e(TAG, "report flow failed: ${e.javaClass.simpleName}")
            emit(null)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        private const val TAG = "ClarityToday"
        private const val HISTORY_DAYS = 30L
        private const val MIN_REFERENCE_DAYS = 3
        private const val FALLBACK_USUAL_MS = 6L * 60 * 60 * 1000
        private const val TOP_APPS = 5

        fun factory(graph: AppGraph, features: FeatureGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { TodayViewModel(graph, features) }
        }
    }
}
