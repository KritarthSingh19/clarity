package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.WidgetSnapshot
import com.kritarth.clarity.domain.repository.GoalsRepository
import com.kritarth.clarity.domain.repository.SleepRepository
import com.kritarth.clarity.domain.repository.UsageEventSource
import com.kritarth.clarity.domain.repository.UsageRepository
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/** Builds the compact snapshot shown by the home-screen widgets from stored data. */
class WidgetSnapshotProvider(
    private val usage: UsageRepository,
    private val sleep: SleepRepository,
    private val eventSource: UsageEventSource,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    /** v1.1: when given, today's goal progress is added to the snapshot (empty while both goals are off). */
    private val goals: GoalsRepository? = null,
) {

    suspend fun snapshot(): WidgetSnapshot {
        val now = nowMs()
        val z = zone()
        val zonedNow = Instant.ofEpochMilli(now).atZone(z)
        val today = zonedNow.toLocalDate()

        val stats = usage.observeDay(today).first()

        var lastNight: SleepWindow? = sleep.observeSleep(today).first()
        // Before 11:00 tonight's range is not over, so "last night" may still be the night that ended yesterday.
        if (lastNight == null && zonedNow.hour < SleepEstimator.RANGE_END_HOUR) {
            lastNight = sleep.observeSleep(today.minusDays(1)).first()
        }

        return WidgetSnapshot(
            date = today,
            screenTimeMs = stats.screenTimeMs,
            unlockCount = stats.unlockCount,
            lastNightSleep = lastNight,
            updatedAtMs = now,
            hasUsageAccess = eventSource.hasUsageAccess(),
            goalProgress = goals?.observeProgress(today)?.first()?.progress.orEmpty(),
        )
    }
}
