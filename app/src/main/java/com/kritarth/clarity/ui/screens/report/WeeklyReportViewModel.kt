package com.kritarth.clarity.ui.screens.report

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.SparkUi
import com.kritarth.clarity.ui.readyReportWeekEnd
import com.kritarth.clarity.ui.todayFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Immutable
data class ReportUi(
    val phase: LoadPhase,
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    /** Null when the week has no data at all. */
    val report: WeeklyReport?,
    val spark: SparkUi?,
    val canPrevious: Boolean,
    val canNext: Boolean,
    /** -1 when the user moved to an older week, +1 to a newer one, 0 for the first load. */
    val direction: Int,
)

private data class Selection(val weekEnd: LocalDate, val direction: Int)

private const val TAG = "ClarityReport"

/** Weekly report for one Monday..Sunday week, with previous/next navigation inside the weeks that have data. */
class WeeklyReportViewModel(
    private val graph: AppGraph,
    private val features: FeatureGraph,
    initialWeekEnd: LocalDate?,
) : ViewModel() {

    private val selected = MutableStateFlow(
        Selection(WeeklyReport.latestWeekEnd(initialWeekEnd ?: readyReportWeekEnd()), 0),
    )
    private val retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ReportUi> = combine(
        selected,
        retryTrigger,
        todayFlow(),
        graph.usageRepository.observeEarliestDate(),
    ) { sel, _, _, earliest ->
        val latest = maxOf(readyReportWeekEnd(), sel.weekEnd)
        val oldest = earliest?.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)) ?: latest
        Triple(sel, latest, oldest)
    }
        .flatMapLatest { (sel, latest, oldest) ->
            val weekStart = sel.weekEnd.minusDays(6)
            combine(
                features.weeklyReportRepository.observeReport(sel.weekEnd),
                graph.usageRepository.observeRange(weekStart, sel.weekEnd),
            ) { report, days ->
                ReportUi(
                    phase = LoadPhase.Content,
                    weekStart = weekStart,
                    weekEnd = sel.weekEnd,
                    report = report,
                    spark = report?.let { spark(weekStart, it, days) },
                    canPrevious = sel.weekEnd.isAfter(oldest),
                    canNext = sel.weekEnd.isBefore(latest),
                    direction = sel.direction,
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "report flow failed: ${e.javaClass.simpleName}")
            val end = selected.value.weekEnd
            emit(ReportUi(LoadPhase.Failed, end.minusDays(6), end, null, null, false, false, 0))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            selected.value.weekEnd.let { ReportUi(LoadPhase.Loading, it.minusDays(6), it, null, null, false, false, 0) },
        )

    fun previousWeek() {
        val current = state.value
        if (current.canPrevious) selected.value = Selection(current.weekEnd.minusDays(7), -1)
    }

    fun nextWeek() {
        val current = state.value
        if (current.canNext) selected.value = Selection(current.weekEnd.plusDays(7), 1)
    }

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    private fun spark(weekStart: LocalDate, report: WeeklyReport, days: List<DailyStats>): SparkUi {
        val locale = Locale.getDefault()
        val byDate = days.associateBy { it.date }
        val values = ArrayList<Long>(7)
        val hasData = ArrayList<Boolean>(7)
        val labels = ArrayList<String>(7)
        for (i in 0 until 7) {
            val date = weekStart.plusDays(i.toLong())
            val day = byDate[date]
            values += day?.screenTimeMs ?: 0L
            hasData += day?.hasData ?: false
            labels += date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
        }
        fun index(date: LocalDate?): Int = date?.let { ChronoUnit.DAYS.between(weekStart, it).toInt() }?.takeIf { it in 0..6 } ?: -1
        return SparkUi(values, hasData, labels, index(report.bestDay?.date), index(report.worstDay?.date))
    }

    companion object {
        fun factory(graph: AppGraph, features: FeatureGraph, initialWeekEnd: LocalDate?): ViewModelProvider.Factory =
            viewModelFactory { initializer { WeeklyReportViewModel(graph, features, initialWeekEnd) } }
    }
}
