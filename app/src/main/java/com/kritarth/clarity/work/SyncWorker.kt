package com.kritarth.clarity.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kritarth.clarity.appGraph

/**
 * Background refresh: incremental sync, retention pruning, then widget refresh. All data stays on the device.
 *
 * Failure policy: only a transient "database locked" error is retried (a few attempts); every other exception is
 * logged (class and message only, never usage data) and rethrown, so WorkManager records the failure.
 * Without Usage Access there is nothing to read: the run succeeds without touching the database.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.appGraph
        try {
            if (!graph.usageEventSource.hasUsageAccess()) {
                graph.widgetRefresher.updateAll() // lets widgets show the "grant access" state
                return Result.success()
            }
            graph.usageRepository.sync()
            graph.dataRepository.applyRetention()
            graph.widgetRefresher.updateAll()
            return Result.success()
        } catch (e: Exception) {
            if (isTransientLock(e) && runAttemptCount < MAX_ATTEMPTS) return Result.retry()
            Log.e(TAG, "Sync failed: ${e.javaClass.name}: ${e.message}")
            throw e
        }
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

        /** Matches both android.database.sqlite and SQLCipher's SQLiteDatabaseLockedException. */
        const val LOCKED_EXCEPTION_NAME = "SQLiteDatabaseLockedException"
    }
}
