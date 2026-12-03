package com.kritarth.clarity.ui.screens.today

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.ui.components.HourlyUi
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
class TodayViewModel(private val graph: AppGraph) : ViewModel() {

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

    companion object {
        private const val TAG = "ClarityToday"
        private const val HISTORY_DAYS = 30L
        private const val MIN_REFERENCE_DAYS = 3
        private const val FALLBACK_USUAL_MS = 6L * 60 * 60 * 1000

        fun factory(graph: AppGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { TodayViewModel(graph) }
        }
    }
}
