package com.kritarth.clarity.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kritarth.clarity.domain.model.NotificationKind
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.featureGraph
import com.kritarth.clarity.recoverable
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/**
 * Reads the stored settings and (re)schedules the reminder and the weekly report. Enqueued once per app start by
 * `NudgeScheduler.ensureNudgesScheduled` so v1.1 schedules the weekly report even for users who never open the
 * new settings.
 */
class NudgeSetupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.featureGraph
        recoverable { graph.nudgeScheduler.apply(graph.wellbeingSettings.settings.first()) }
            .onFailure { e -> Log.e(TAG, "Nudge setup failed: ${e.javaClass.name}: ${e.message}") }
            .getOrThrow()
        return Result.success()
    }

    private companion object {
        const val TAG = "ClarityNudgeSetup"
    }
}

/**
 * Posts the single "time to wind down" note at the reminder time, then enqueues tomorrow's. A reminder that fires
 * after its bedtime has passed (the phone was off, Doze) is skipped instead of posted late. Claimed once per day
 * in the ledger, and only when notifications are allowed. If the work throws, the next occurrence is still
 * scheduled and the exception is rethrown.
 */
class BedtimeReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.featureGraph
        val settings = graph.wellbeingSettings.settings.first()
        if (!settings.bedtime.enabled) return Result.success() // turned off meanwhile: do not re-schedule
        val bedtime = settings.bedtime
        try {
            recoverable {
                val now = System.currentTimeMillis()
                val scheduledAt = inputData.getLong(NudgeWorkScheduler.KEY_SCHEDULED_AT_MS, UNKNOWN)
                val stillRelevant = scheduledAt == UNKNOWN || now - scheduledAt <= bedtime.reminderLeadMinutes * MINUTE_MS
                if (stillRelevant && graph.notifier.canPost()) {
                    val day = Instant.ofEpochMilli(if (scheduledAt == UNKNOWN) now else scheduledAt)
                        .atZone(ZoneId.systemDefault()).toLocalDate()
                    if (graph.notificationLedger.tryClaim(NotificationKind.BEDTIME_REMINDER, day)) {
                        graph.notifier.postBedtimeReminder(bedtime.bedtime)
                    }
                }
            }.onFailure { e -> Log.e(TAG, "Bedtime reminder failed: ${e.javaClass.name}: ${e.message}") }
                .getOrThrow()
            return Result.success()
        } finally {
            NudgeWorkScheduler(applicationContext).scheduleBedtimeReminder(bedtime)
        }
    }

    private companion object {
        const val TAG = "ClarityBedtime"
        const val UNKNOWN = -1L
        const val MINUTE_MS = 60_000L
    }
}

/**
 * Posts the single weekly-report note on Sunday evening (once per report week, via the ledger), only when the
 * setting is on, the week has data and notifications are allowed, then enqueues next week's. A run that is more
 * than a day late is skipped. If the work throws, the next occurrence is still scheduled and the exception is
 * rethrown.
 */
class WeeklyReportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = applicationContext.featureGraph
        val settings = graph.wellbeingSettings.settings.first()
        if (!settings.weeklyReportNotificationEnabled) return Result.success() // turned off: do not re-schedule
        try {
            recoverable {
                val now = System.currentTimeMillis()
                val scheduledAt = inputData.getLong(NudgeWorkScheduler.KEY_SCHEDULED_AT_MS, UNKNOWN)
                val onTime = scheduledAt == UNKNOWN || now - scheduledAt <= MAX_LATE_MS
                if (onTime && graph.notifier.canPost()) {
                    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
                    val weekEnd = WeeklyReport.latestWeekEnd(today)
                    val report = graph.weeklyReportRepository.observeReport(weekEnd).first()
                    if (report != null && graph.notificationLedger.tryClaim(NotificationKind.WEEKLY_REPORT, weekEnd)) {
                        graph.notifier.postWeeklyReport(weekEnd, report.totals.averageScreenMs)
                    }
                }
            }.onFailure { e -> Log.e(TAG, "Weekly report failed: ${e.javaClass.name}: ${e.message}") }
                .getOrThrow()
            return Result.success()
        } finally {
            NudgeWorkScheduler(applicationContext).scheduleWeeklyReport()
        }
    }

    private companion object {
        const val TAG = "ClarityWeekly"
        const val UNKNOWN = -1L
        const val MAX_LATE_MS = 24L * 60 * 60 * 1000
    }
}
