package com.kritarth.clarity.work

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kritarth.clarity.appGraph
import com.kritarth.clarity.featureGraph
import com.kritarth.clarity.tile.ClarityTileService
import java.time.LocalDate

/**
 * Background refresh: incremental sync, per-app sync, retention pruning, the goal nudge, ledger clean-up, widget and
 * tile refresh. All data stays on the device.
 *
 * Failure policy: only a transient "database locked" error is retried (a few attempts); every other exception is
 * logged (class and message only, never usage data) and rethrown, so WorkManager records the failure. Each step
 * after the core usage sync still runs when an earlier one failed (so a broken per-app read cannot leave the
 * widgets stale); the first failure is rethrown at the end, nothing is swallowed.
 * Without Usage Access there is nothing to read: the run succeeds without touching the database.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.appGraph
        val features = applicationContext.featureGraph
        var failure: Exception? = null

        suspend fun step(block: suspend () -> Unit) {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (failure == null) failure = e
            }
        }

        if (!graph.usageEventSource.hasUsageAccess()) {
            graph.widgetRefresher.updateAll() // lets widgets show the "grant access" state
            return Result.success()
        }

        step { graph.usageRepository.sync() }
        step { features.appUsageRepository.sync() }
        step { graph.dataRepository.applyRetention() }
        step { features.goalsRepository.notifyIfExceeded() }
        step { features.notificationLedger.prune(LocalDate.now().minusDays(LEDGER_KEEP_DAYS)) }
        step { graph.widgetRefresher.updateAll() }
        step {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, ClarityTileService::class.java),
            )
        }

        val error = failure ?: return Result.success()
        if (isTransientLock(error) && runAttemptCount < MAX_ATTEMPTS) return Result.retry()
        Log.e(TAG, "Sync failed: ${error.javaClass.name}: ${error.message}")
        throw error
    }

    private fun isTransientLock(error: Throwable): Boolean {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            if (current.javaClass.simpleName == LOCKED_EXCEPTION_NAME) return true
            current = current.cause
            depth++
        }
        return false
    }

    private companion object {
        const val TAG = "ClaritySync"
        const val MAX_ATTEMPTS = 4
        const val MAX_CAUSE_DEPTH = 8
        const val LEDGER_KEEP_DAYS = 14L

        /** Matches both android.database.sqlite and SQLCipher's SQLiteDatabaseLockedException. */
        const val LOCKED_EXCEPTION_NAME = "SQLiteDatabaseLockedException"
    }
}
