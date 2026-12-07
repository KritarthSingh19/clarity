package com.kritarth.clarity.ui.screens.apps

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.AppTrend
import com.kritarth.clarity.domain.repository.AppInfoResolver
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.ui.components.AppListUi
import com.kritarth.clarity.ui.components.AppRowUi
import com.kritarth.clarity.ui.components.DayChipUi
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.todayFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

private const val TAG = "ClarityApps"

/** Turns one day of per-app usage into rows. Names come from the resolver, only for the packages shown. */
internal suspend fun buildAppList(usage: AppDayUsage, resolver: AppInfoResolver, limit: Int): AppListUi {
    val shown = usage.apps.take(limit)
    val infos = resolver.resolve(shown.map { it.packageName })
    val rows = shown.map { entry ->
        val info = infos[entry.packageName]
        AppRowUi(
            packageName = entry.packageName,
            label = info?.label ?: entry.packageName,
            installed = info?.isInstalled ?: false,
            foregroundMs = entry.foregroundMs,
            firstAfterUnlock = entry.firstAfterUnlockCount,
        )
    }
    return AppListUi(
        phase = LoadPhase.Content,
        date = usage.date,
        rows = rows,
        maxMs = usage.apps.firstOrNull()?.foregroundMs ?: 0L,
        totalMs = usage.totalForegroundMs,
        attributedUnlocks = usage.apps.sumOf { it.firstAfterUnlockCount },
        moreCount = usage.apps.size - shown.size,
    )
}

/** Observes one day's apps as UI rows; a failing flow becomes a Failed list instead of crashing the screen. */
internal fun Flow<AppDayUsage>.toAppList(date: LocalDate, resolver: AppInfoResolver, limit: Int): Flow<AppListUi> =
    map { buildAppList(it, resolver, limit) }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "apps flow failed: ${e.javaClass.simpleName}")
            emit(AppListUi.failed(date))
        }

/** The Apps screen: every app of one selected day, a 14-day strip to move between days. */
class AppsViewModel(private val features: FeatureGraph, initialDay: LocalDate) : ViewModel() {

    val resolver: AppInfoResolver get() = features.appInfoResolver

    private val selected = MutableStateFlow(initialDay)
    val date: StateFlow<LocalDate> = selected.asStateFlow()
    private val retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<AppListUi> = combine(selected, retryTrigger) { day, _ -> day }
        .flatMapLatest { day -> features.appUsageRepository.observeDay(day).toAppList(day, features.appInfoResolver, MAX_ROWS) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppListUi.loading(initialDay))

    /** The last [STRIP_DAYS] days ending today, with whether each has per-app data. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val strip: StateFlow<List<DayChipUi>> = todayFlow()
        .flatMapLatest { today ->
            features.appUsageRepository.observeRange(today.minusDays(STRIP_DAYS - 1L), today).map { range ->
                range.map { DayChipUi(it.date, it.hasData) }
            }
        }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "day strip failed: ${e.javaClass.simpleName}")
            emit(emptyList())
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectDay(day: LocalDate) {
        selected.value = day
    }

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    companion object {
        const val MAX_ROWS = 100
        const val STRIP_DAYS = 14

        fun factory(features: FeatureGraph, initialDay: LocalDate): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppsViewModel(features, initialDay) }
        }
    }
}

@Immutable
data class AppDetailUi(
    val phase: LoadPhase,
    val label: String,
    val installed: Boolean,
    val trend: AppTrend?,
)

/** One app's 7-day trend, ending on the day the user came from. */
class AppDetailViewModel(
    private val features: FeatureGraph,
    val packageName: String,
    private val endDay: LocalDate,
) : ViewModel() {

    val resolver: AppInfoResolver get() = features.appInfoResolver
    private val retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<AppDetailUi> = retryTrigger
        .flatMapLatest {
            features.appUsageRepository.observeTrend(packageName, endDay).map { trend ->
                val info = features.appInfoResolver.resolve(listOf(packageName))[packageName]
                AppDetailUi(LoadPhase.Content, info?.label ?: packageName, info?.isInstalled ?: false, trend)
            }
        }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "trend flow failed: ${e.javaClass.simpleName}")
            emit(AppDetailUi(LoadPhase.Failed, packageName, false, null))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppDetailUi(LoadPhase.Loading, packageName, true, null))

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    companion object {
        fun factory(features: FeatureGraph, packageName: String, endDay: LocalDate): ViewModelProvider.Factory =
            viewModelFactory { initializer { AppDetailViewModel(features, packageName, endDay) } }
    }
}
