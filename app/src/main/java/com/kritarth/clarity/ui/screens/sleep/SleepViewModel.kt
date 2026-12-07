package com.kritarth.clarity.ui.screens.sleep

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.BedtimeSettings
import com.kritarth.clarity.domain.model.SleepInsights
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.WellbeingSettings
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.ui.components.AfterBedtimeUi
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.SleepInsightsUi
import com.kritarth.clarity.ui.components.TimeSpan
import com.kritarth.clarity.ui.components.ToastUi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class SleepPhase { Loading, Content, Failed }

@Immutable
data class NightRow(
    val night: LocalDate,
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val corrected: Boolean,
)

@Immutable
data class SleepUi(
    val phase: SleepPhase,
    val night: LocalDate,
    val isLastNight: Boolean,
    /** Timeline axis: 21:00 on the previous day to 11:00 on [night]. */
    val axisStartMs: Long,
    val axisEndMs: Long,
    val windowStartMs: Long?,
    val windowEndMs: Long?,
    val corrected: Boolean,
    val sessions: List<TimeSpan>,
    /** Up to seven nights ending today or earlier, newest first. */
    val previous: List<NightRow>,
)

@Immutable
data class WindDownUi(val settings: BedtimeSettings, val loaded: Boolean)

/** Sleep screen: one selected night (default: the night that ended this morning), edit and reset. */
class SleepViewModel(private val graph: AppGraph, private val features: FeatureGraph) : ViewModel() {

    private val selected = MutableStateFlow<LocalDate?>(null)
    private val retryTrigger = MutableStateFlow(0)
    private val insightsRetry = MutableStateFlow(0)

    private val wellbeing: StateFlow<WellbeingSettings?> = features.wellbeingSettings.settings
        .map<WellbeingSettings, WellbeingSettings?> { it }
        .catch { e ->
            Log.e(TAG, "wellbeing settings failed: ${e.javaClass.simpleName}")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Bedtime wind-down settings for [WindDownSettingsCard]; `loaded` is false until DataStore answered. */
    val windDown: StateFlow<WindDownUi> = wellbeing
        .map { WindDownUi(it?.bedtime ?: BedtimeSettings(), loaded = it != null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WindDownUi(BedtimeSettings(), loaded = false))

    /** "Phone after bedtime" for the selected night and the last seven nights. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val afterBedtime: StateFlow<AfterBedtimeUi> = combine(dateTicker(), selected, wellbeing) { today, pick, settings ->
        Triple(today, pick ?: today, settings)
    }
        .flatMapLatest { (today, night, settings) ->
            if (settings == null) {
                flowOf(AfterBedtimeUi.Loading)
            } else {
                combine(
                    features.windDownRepository.observeAfterBedtime(night),
                    features.windDownRepository.observeAfterBedtimeRange(today.minusDays(6), today),
                ) { picked, recent -> AfterBedtimeUi(LoadPhase.Content, settings.bedtime.enabled, picked, recent) }
            }
        }
        .catch { e ->
            Log.e(TAG, "after bedtime failed: ${e.javaClass.simpleName}")
            emit(AfterBedtimeUi(LoadPhase.Content, false, null, emptyList()))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AfterBedtimeUi.Loading)

    /** Consistency, sleep debt and regularity (7 and 30 days ending today). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val insights: StateFlow<SleepInsightsUi> = combine(dateTicker(), insightsRetry) { today, _ -> today }
        .flatMapLatest { today ->
            combine(features.sleepInsightsRepository.observeInsights(today), wellbeing) { ins, settings ->
                SleepInsightsUi(
                    LoadPhase.Content,
                    ins,
                    settings?.sleepTargetMs ?: WellbeingSettings.DEFAULT_SLEEP_TARGET_MS,
                    today,
                )
            }
        }
        .catch { e ->
            Log.e(TAG, "sleep insights failed: ${e.javaClass.simpleName}")
            emit(SleepInsightsUi(LoadPhase.Failed, SleepInsights.EMPTY, WellbeingSettings.DEFAULT_SLEEP_TARGET_MS, LocalDate.now()))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SleepInsightsUi.loading(LocalDate.now()))

    fun retryInsights() {
        insightsRetry.update { it + 1 }
    }

    /** Writes the wind-down settings (enable, bedtime, reminder lead). */
    fun setBedtime(settings: BedtimeSettings) {
        viewModelScope.launch {
            try {
                features.wellbeingSettings.setBedtime(settings)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "set bedtime failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            }
        }
    }

    /** Writes the sleep target (the caller keeps it inside the allowed range and step). */
    fun setSleepTarget(targetMs: Long) {
        if (targetMs !in WellbeingSettings.MIN_SLEEP_TARGET_MS..WellbeingSettings.MAX_SLEEP_TARGET_MS) return
        viewModelScope.launch {
            try {
                features.wellbeingSettings.setSleepTarget(targetMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "set sleep target failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            }
        }
    }
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _toast = MutableStateFlow<ToastUi?>(null)
    val toast: StateFlow<ToastUi?> = _toast.asStateFlow()
    private var toastCounter = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<SleepUi> = combine(dateTicker(), selected, retryTrigger) { today, pick, _ -> today to (pick ?: today) }
        .flatMapLatest { (today, night) -> build(today, night) }
        .flowOn(Dispatchers.Default)
        .catch { e ->
            Log.e(TAG, "sleep flow failed: ${e.javaClass.simpleName}")
            emit(empty(SleepPhase.Failed, LocalDate.now(), LocalDate.now()))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), empty(SleepPhase.Loading, LocalDate.now(), LocalDate.now()))

    fun selectNight(night: LocalDate) {
        selected.value = night
    }

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    /** Stores a user correction for the selected night; [onSaved] runs on the main thread after success. */
    fun save(startMs: Long, endMs: Long, onSaved: () -> Unit) {
        if (_saving.value) return
        val night = selected.value ?: LocalDate.now()
        viewModelScope.launch {
            _saving.value = true
            try {
                graph.sleepRepository.setUserSleep(night, startMs, endMs)
                showToast(R.string.sleep_saved)
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "save failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            } finally {
                _saving.value = false
            }
            refreshWidgets()
        }
    }

    /** Drops the user correction of the selected night and goes back to the estimate. */
    fun reset() {
        val night = selected.value ?: LocalDate.now()
        viewModelScope.launch {
            try {
                graph.sleepRepository.clearUserSleep(night)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "reset failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
                return@launch
            }
            refreshWidgets()
        }
    }

    private suspend fun refreshWidgets() {
        try {
            graph.widgetRefresher.updateAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "widget refresh failed: ${e.javaClass.simpleName}")
        }
    }

    private fun showToast(res: Int) {
        val id = ++toastCounter
        _toast.value = ToastUi(id, res)
        viewModelScope.launch {
            delay(TOAST_MS)
            if (_toast.value?.id == id) _toast.value = null
        }
    }

    private fun build(today: LocalDate, night: LocalDate): Flow<SleepUi> = combine(
        graph.usageRepository.observeDay(night),
        graph.sleepRepository.observeSleep(night),
        graph.sleepRepository.observeSleepRange(today.minusDays(6), today),
    ) { _, window, previous ->
        val zone = ZoneId.systemDefault()
        val axisStart = axisStart(night, zone)
        val axisEnd = axisEnd(night, zone)
        val sessions = graph.usageRepository.getSessions(axisStart, axisEnd)
            .map { TimeSpan(it.startMs, it.endMs) }
        SleepUi(
            phase = SleepPhase.Content,
            night = night,
            isLastNight = night == today,
            axisStartMs = axisStart,
            axisEndMs = axisEnd,
            windowStartMs = window?.startMs,
            windowEndMs = window?.endMs,
            corrected = window?.source == SleepSource.USER,
            sessions = sessions,
            previous = previous.sortedByDescending { it.nightEndingOn }.map { it.toRow() },
        )
    }

    private fun SleepWindow.toRow() = NightRow(
        night = nightEndingOn,
        startMs = startMs,
        endMs = endMs,
        durationMs = durationMs,
        corrected = source == SleepSource.USER,
    )

    private fun empty(phase: SleepPhase, today: LocalDate, night: LocalDate): SleepUi {
        val zone = ZoneId.systemDefault()
        return SleepUi(
            phase = phase,
            night = night,
            isLastNight = night == today,
            axisStartMs = axisStart(night, zone),
            axisEndMs = axisEnd(night, zone),
            windowStartMs = null,
            windowEndMs = null,
            corrected = false,
            sessions = emptyList(),
            previous = emptyList(),
        )
    }

    private fun dateTicker(): Flow<LocalDate> = flow {
        while (true) {
            val now = ZonedDateTime.now()
            emit(now.toLocalDate())
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, nextMidnight).toMillis() + 500L)
        }
    }.distinctUntilChanged()

    companion object {
        private const val TAG = "ClaritySleep"
        private const val TOAST_MS = 2_500L
        private val MAX_SLEEP: Duration = Duration.ofHours(18)

        fun axisStart(night: LocalDate, zone: ZoneId): Long =
            night.minusDays(1).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()

        fun axisEnd(night: LocalDate, zone: ZoneId): Long =
            night.atTime(11, 0).atZone(zone).toInstant().toEpochMilli()

        /**
         * Turns two clock times into a sleep window for the night that ended on [night]: wake is on
         * [night]; bedtime at or after 12:00 belongs to the previous evening, earlier bedtimes to the
         * early hours of [night]. Returns null when wake is not after bedtime or the span exceeds 18 h.
         */
        fun resolveRange(
            night: LocalDate,
            bedHour: Int,
            bedMinute: Int,
            wakeHour: Int,
            wakeMinute: Int,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Pair<Long, Long>? {
            val wake = night.atTime(wakeHour, wakeMinute).atZone(zone)
            val bedDate = if (bedHour >= 12) night.minusDays(1) else night
            val bed = bedDate.atTime(bedHour, bedMinute).atZone(zone)
            if (!wake.isAfter(bed)) return null
            if (Duration.between(bed, wake) > MAX_SLEEP) return null
            return bed.toInstant().toEpochMilli() to wake.toInstant().toEpochMilli()
        }

        fun clockOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Int, Int> {
            val t = Instant.ofEpochMilli(epochMs).atZone(zone)
            return t.hour to t.minute
        }

        fun factory(graph: AppGraph, features: FeatureGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { SleepViewModel(graph, features) }
        }
    }
}
