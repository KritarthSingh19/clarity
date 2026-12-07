package com.kritarth.clarity.widget

import android.content.Context
import com.kritarth.clarity.appGraph
import com.kritarth.clarity.domain.model.WidgetSnapshot
import com.kritarth.clarity.featureGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Reads what the widgets render from the repositories (encrypted database). Runs on [Dispatchers.IO]; it is only
 * ever called from Glance's background coroutine, never from the main thread.
 *
 * Failures are not swallowed: an exception propagates to the caller (the sync worker retries), and the launcher
 * keeps showing the last rendered widget.
 */
internal object WidgetSnapshotLoader {

    suspend fun load(context: Context): WidgetSnapshot = withContext(Dispatchers.IO) {
        val graph = context.appGraph
        val today = LocalDate.now()
        val hasAccess = graph.usageEventSource.hasUsageAccess()
        if (!hasAccess) {
            // Nothing to read without Usage Access: do not even open the database.
            return@withContext WidgetSnapshot(
                date = today,
                screenTimeMs = 0L,
                unlockCount = 0,
                lastNightSleep = null,
                updatedAtMs = System.currentTimeMillis(),
                hasUsageAccess = false,
            )
        }
        val stats = graph.usageRepository.observeDay(today).first()
        val sleep = graph.sleepRepository.observeSleep(today).first()
        // Active goals only (empty while both are off, which keeps the v1.0 layout).
        val goals = context.featureGraph.goalsRepository.observeProgress(today).first().progress
        WidgetSnapshot(
            date = today,
            screenTimeMs = stats.screenTimeMs,
            unlockCount = stats.unlockCount,
            lastNightSleep = sleep,
            updatedAtMs = System.currentTimeMillis(),
            hasUsageAccess = true,
            goalProgress = goals,
        )
    }
}
