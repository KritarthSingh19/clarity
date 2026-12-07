package com.kritarth.clarity.ui

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.model.AppLinks
import com.kritarth.clarity.domain.model.SyncResult
import com.kritarth.clarity.domain.repository.AppGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the root of the app shows. */
enum class Stage { Splash, Lock, Onboarding, Main, Failed }

@Immutable
data class RootUi(
    val settingsLoaded: Boolean = false,
    val lockEnabled: Boolean = false,
    val locked: Boolean = false,
    val accessChecked: Boolean = false,
    val hasUsageAccess: Boolean = false,
    /** Null until the database answered. */
    val hasStoredData: Boolean? = null,
    val backfilling: Boolean = false,
    val syncFailed: Boolean = false,
    val startFailed: Boolean = false,
) {
    val stage: Stage
        get() = when {
            startFailed -> Stage.Failed
            !settingsLoaded || !accessChecked || hasStoredData == null -> Stage.Splash
            locked -> Stage.Lock
            !hasUsageAccess && hasStoredData == false -> Stage.Onboarding
            else -> Stage.Main
        }
}

/** A screen requested by a notification or the Quick Settings tile ([AppLinks]); applied once the app is unlocked. */
@Immutable
data class DeepLink(val destination: String, val weekEndEpochDay: Long?)

/**
 * App-wide state: lock, Usage Access permission, backfill on open. All blocking work runs on
 * dispatchers inside the repositories; the one non-suspend permission check is moved to IO here.
 */
class RootViewModel(private val graph: AppGraph) : ViewModel() {

    private val _state = MutableStateFlow(RootUi())
    val state: StateFlow<RootUi> = _state.asStateFlow()

    private val _pendingLink = MutableStateFlow<DeepLink?>(null)

    /** The destination waiting to be shown; stays set while the app lock is up and is cleared by [consumeLink]. */
    val pendingLink: StateFlow<DeepLink?> = _pendingLink.asStateFlow()

    /** Reads [AppLinks] extras from a launch or new intent. Intents without a destination are plain launches. */
    fun handleIntent(intent: Intent?) {
        val destination = intent?.getStringExtra(AppLinks.EXTRA_DESTINATION) ?: return
        val week = intent.getLongExtra(AppLinks.EXTRA_WEEK_END_EPOCH_DAY, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
        // Remove the extras so a re-delivered intent (rotation, process restore) does not navigate again.
        intent.removeExtra(AppLinks.EXTRA_DESTINATION)
        intent.removeExtra(AppLinks.EXTRA_WEEK_END_EPOCH_DAY)
        _pendingLink.value = DeepLink(destination, week)
    }

    fun consumeLink() {
        _pendingLink.value = null
    }

    private var collectors: List<Job> = emptyList()
    private var backfillJob: Job? = null
    private var backfilledOnce = false
    private var backgroundedAtMs = 0L

    init {
        start()
    }

    /** (Re)starts every collector; also used by the retry button of the fatal error screen. */
    fun start() {
        collectors.forEach { it.cancel() }
        _state.update { it.copy(startFailed = false) }
        collectors = listOf(
            viewModelScope.launch {
                guarded("settings") {
                    graph.settingsRepository.settings.collect { settings ->
                        if (!_state.value.settingsLoaded) graph.appLock.lockIfEnabled(settings.appLockEnabled)
                        _state.update {
                            it.copy(
                                settingsLoaded = true,
                                lockEnabled = settings.appLockEnabled,
                                locked = graph.appLock.isLocked.value,
                            )
                        }
                    }
                }
            },
            viewModelScope.launch {
                guarded("lock") {
                    graph.appLock.isLocked.collect { locked -> _state.update { it.copy(locked = locked) } }
                }
            },
            viewModelScope.launch {
                guarded("data") {
                    graph.usageRepository.observeEarliestDate()
                        .map { it != null }
                        .distinctUntilChanged()
                        .collect { has -> _state.update { it.copy(hasStoredData = has) } }
                }
            },
        )
        refreshPermission()
    }

    /** Re-reads the Usage Access permission; starts the backfill the first time it is granted. */
    fun refreshPermission() {
        viewModelScope.launch {
            guarded("permission") {
                val granted = withContext(Dispatchers.IO) { graph.usageEventSource.hasUsageAccess() }
                _state.update { it.copy(accessChecked = true, hasUsageAccess = granted) }
                if (granted) startBackfill()
            }
        }
    }

    fun retrySync() {
        backfilledOnce = false
        startBackfill()
    }

    fun onBackgrounded() {
        backgroundedAtMs = SystemClock.elapsedRealtime()
    }

    /** Called on every resume: re-locks after 30 s in the background and re-checks the permission. */
    fun onForegrounded() {
        val left = backgroundedAtMs
        backgroundedAtMs = 0L
        if (left != 0L && SystemClock.elapsedRealtime() - left > LOCK_AFTER_MS) {
            graph.appLock.lockIfEnabled(_state.value.lockEnabled)
        }
        refreshPermission()
    }

    private fun startBackfill() {
        if (backfillJob?.isActive == true) return
        if (backfilledOnce) {
            graph.scheduler.requestSyncNow()
            return
        }
        backfillJob = viewModelScope.launch {
            _state.update { it.copy(backfilling = true, syncFailed = false) }
            try {
                when (graph.usageRepository.backfill()) {
                    is SyncResult.Updated -> backfilledOnce = true
                    SyncResult.PermissionMissing -> _state.update { it.copy(hasUsageAccess = false) }
                }
                graph.widgetRefresher.updateAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "backfill failed: ${e.javaClass.simpleName}")
                _state.update { it.copy(syncFailed = true) }
            } finally {
                _state.update { it.copy(backfilling = false) }
            }
        }
    }

    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$what failed: ${e.javaClass.simpleName}")
            _state.update { it.copy(startFailed = true) }
        }
    }

    companion object {
        private const val TAG = "ClarityRoot"
        private const val LOCK_AFTER_MS = 30_000L

        fun factory(graph: AppGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { RootViewModel(graph) }
        }
    }
}
