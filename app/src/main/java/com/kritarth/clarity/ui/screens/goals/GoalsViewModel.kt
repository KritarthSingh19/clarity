package com.kritarth.clarity.ui.screens.goals

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.GoalSettings
import com.kritarth.clarity.domain.repository.FeatureGraph
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.ToastUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class GoalsEditUi(
    val phase: LoadPhase,
    /** Null = goal off (the default). */
    val screenLimitMs: Long?,
    val unlockLimit: Int?,
)

/** Wrapper so "pending: off (null)" differs from "nothing pending". */
private class Pending<T>(val value: T?)

/** Daily goals: settings read from [FeatureGraph.wellbeingSettings]; every change is written at once (optimistic). */
class GoalsViewModel(private val features: FeatureGraph) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)
    private val pendingScreen = MutableStateFlow<Pending<Long>?>(null)
    private val pendingUnlocks = MutableStateFlow<Pending<Int>?>(null)
    private val _toast = MutableStateFlow<ToastUi?>(null)
    val toast: StateFlow<ToastUi?> = _toast.asStateFlow()
    private var toastCounter = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<GoalsEditUi> = retryTrigger
        .flatMapLatest {
            combine(features.wellbeingSettings.settings, pendingScreen, pendingUnlocks) { settings, ps, pu ->
                GoalsEditUi(
                    phase = LoadPhase.Content,
                    screenLimitMs = if (ps != null) ps.value else settings.goals.screenTimeLimitMs,
                    unlockLimit = if (pu != null) pu.value else settings.goals.unlockLimit,
                )
            }
        }
        .catch { e ->
            Log.e(TAG, "goals flow failed: ${e.javaClass.simpleName}")
            emit(GoalsEditUi(LoadPhase.Failed, null, null))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsEditUi(LoadPhase.Loading, null, null))

    fun retry() {
        retryTrigger.update { it + 1 }
    }

    /** [limitMs] null turns the goal off; out-of-range values are ignored. */
    fun setScreenTimeLimit(limitMs: Long?) {
        if (limitMs != null && limitMs !in GoalSettings.MIN_SCREEN_TIME_LIMIT_MS..GoalSettings.MAX_SCREEN_TIME_LIMIT_MS) return
        val mine = Pending(limitMs)
        pendingScreen.value = mine
        viewModelScope.launch {
            try {
                features.wellbeingSettings.setScreenTimeLimit(limitMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "set screen limit failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            } finally {
                if (pendingScreen.value === mine) pendingScreen.value = null
            }
        }
    }

    /** [limit] null turns the goal off; out-of-range values are ignored. */
    fun setUnlockLimit(limit: Int?) {
        if (limit != null && limit !in GoalSettings.MIN_UNLOCK_LIMIT..GoalSettings.MAX_UNLOCK_LIMIT) return
        val mine = Pending(limit)
        pendingUnlocks.value = mine
        viewModelScope.launch {
            try {
                features.wellbeingSettings.setUnlockLimit(limit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "set unlock limit failed: ${e.javaClass.simpleName}")
                showToast(R.string.error_generic)
            } finally {
                if (pendingUnlocks.value === mine) pendingUnlocks.value = null
            }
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

    companion object {
        private const val TAG = "ClarityGoals"
        private const val TOAST_MS = 2_500L

        /** Step of the screen time goal. */
        const val SCREEN_STEP_MS: Long = 15L * 60 * 1000

        /** Step of the unlock goal. */
        const val UNLOCK_STEP = 5

        const val DEFAULT_SCREEN_LIMIT_MS: Long = 2L * 60 * 60 * 1000
        const val DEFAULT_UNLOCK_LIMIT = 60

        fun factory(features: FeatureGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { GoalsViewModel(features) }
        }
    }
}
