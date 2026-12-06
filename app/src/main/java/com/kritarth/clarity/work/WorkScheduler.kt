package com.kritarth.clarity.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.kritarth.clarity.domain.repository.BackgroundScheduler
import java.util.concurrent.TimeUnit

/**
 * WorkManager scheduling. The periodic job is the platform minimum (15 min), only runs while the battery is not
 * low and is a plain background job: no foreground service, no wake locks, no network.
 */
class WorkScheduler(context: Context) : BackgroundScheduler {

    private val appContext: Context = context.applicationContext

    override fun ensurePeriodicSync() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun requestSyncNow() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(ONE_OFF_NAME, ExistingWorkPolicy.KEEP, request)
    }

    companion object {
        const val PERIODIC_NAME = "clarity_sync"
        const val ONE_OFF_NAME = "clarity_sync_now"
        private const val PERIOD_MINUTES = 15L
    }
}
