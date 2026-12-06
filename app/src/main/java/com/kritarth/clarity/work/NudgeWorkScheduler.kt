package com.kritarth.clarity.work

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.kritarth.clarity.domain.model.BedtimeSettings
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.domain.model.WellbeingSettings
import com.kritarth.clarity.domain.repository.NudgeScheduler
import com.kritarth.clarity.domain.usecase.NudgeSchedule
import java.time.ZoneId

/**
 * Schedules the bedtime reminder and the weekly report with WorkManager: no exact alarms, no extra permissions,
 * no foreground service. Each is a unique one-off job with an initial delay to the next wall-clock occurrence
 * (DST-safe, computed in the device zone) that enqueues its successor when it finishes, so the time of day stays
 * right across clock changes. WorkManager is inexact: expect a delay of a few minutes, more in Doze.
 *
 * Unique names: `clarity_nudge_setup`, `clarity_bedtime_reminder`, `clarity_weekly_report`.
 */
class NudgeWorkScheduler(
    context: Context,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : NudgeScheduler {

    private val appContext: Context = context.applicationContext
    private val workManager: WorkManager get() = WorkManager.getInstance(appContext)

    override fun ensureNudgesScheduled() {
        // KEEP: a pending setup job is enough; a finished one is replaced by this new request.
        workManager.enqueueUniqueWork(
            SETUP_NAME,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<NudgeSetupWorker>().build(),
        )
    }

    override fun apply(settings: WellbeingSettings) {
        if (settings.bedtime.enabled) scheduleBedtimeReminder(settings.bedtime) else workManager.cancelUniqueWork(BEDTIME_NAME)
        if (settings.weeklyReportNotificationEnabled) scheduleWeeklyReport() else workManager.cancelUniqueWork(WEEKLY_NAME)
    }

    /** Enqueues the reminder for the next occurrence of [bedtime]'s reminder time, replacing a pending one. */
    fun scheduleBedtimeReminder(bedtime: BedtimeSettings) {
        val now = NudgeSchedule.zonedNow(nowMs(), zone())
        val target = NudgeSchedule.nextDaily(now, bedtime.reminderTime)
        enqueue(BEDTIME_NAME, BedtimeReminderWorker::class.java, now, target)
    }

    /** Enqueues the weekly report for the next Sunday 18:00 local time, replacing a pending one. */
    fun scheduleWeeklyReport() {
        val now = NudgeSchedule.zonedNow(nowMs(), zone())
        val target = NudgeSchedule.nextWeekly(now, WeeklyReport.NOTIFY_DAY, WeeklyReport.NOTIFY_TIME)
        enqueue(WEEKLY_NAME, WeeklyReportWorker::class.java, now, target)
    }

    private fun enqueue(
        name: String,
        worker: Class<out androidx.work.ListenableWorker>,
        now: java.time.ZonedDateTime,
        target: java.time.ZonedDateTime,
    ) {
        val request = androidx.work.OneTimeWorkRequest.Builder(worker)
            .setInitialDelay(NudgeSchedule.delayUntil(now, target))
            .setInputData(workDataOf(KEY_SCHEDULED_AT_MS to target.toInstant().toEpochMilli()))
            .build()
        // REPLACE also covers a changed bedtime or time zone. A worker that re-schedules itself is cancelled by
        // this call, which is fine: it has already finished its work and returns right after.
        workManager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        const val SETUP_NAME = "clarity_nudge_setup"
        const val BEDTIME_NAME = "clarity_bedtime_reminder"
        const val WEEKLY_NAME = "clarity_weekly_report"

        /** Input data: the epoch millis the job was scheduled to fire at. */
        const val KEY_SCHEDULED_AT_MS = "scheduled_at_ms"
    }
}
