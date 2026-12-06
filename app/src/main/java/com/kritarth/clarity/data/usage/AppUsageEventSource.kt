package com.kritarth.clarity.data.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.kritarth.clarity.domain.model.RawAppEvent
import com.kritarth.clarity.domain.repository.AppEventSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads app foreground/background events from the public [UsageStatsManager] API (Usage Access permission).
 * Only the package name, the activity class (to tell activity switches apart) and the timestamp are read, and
 * only the package name and timestamp survive into [RawAppEvent]. Nothing leaves the device.
 */
class AppUsageEventSource(context: Context) : AppEventSource {

    private val appContext: Context = context.applicationContext

    override suspend fun readAppEvents(fromMs: Long, toMs: Long): List<RawAppEvent> {
        if (toMs <= fromMs) return emptyList()
        return withContext(Dispatchers.IO) {
            val manager = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val usageEvents: UsageEvents = manager.queryEvents(fromMs, toMs)
                ?: throw IllegalStateException("UsageStatsManager.queryEvents returned null")
            val scratch = UsageEvents.Event()
            val folder = ActivityLifecycleFolder()
            val out = ArrayList<RawAppEvent>()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(scratch)
                val timestamp = scratch.timeStamp
                if (timestamp < fromMs || timestamp >= toMs) continue
                val packageName = scratch.packageName
                if (packageName.isNullOrBlank()) continue
                val event = when (scratch.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> folder.onResumed(packageName, scratch.className, timestamp)
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED,
                    -> folder.onPausedOrStopped(packageName, scratch.className, timestamp)
                    else -> null
                }
                if (event != null) out.add(event)
            }
            out.sortBy { it.timestampMs }
            out
        }
    }

    override suspend fun launcherPackages(): Set<String> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val packageManager = appContext.packageManager
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION") // the typed-flags overload only exists from API 33; minSdk is 31
            packageManager.queryIntentActivities(intent, 0)
        }
        resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }
}
