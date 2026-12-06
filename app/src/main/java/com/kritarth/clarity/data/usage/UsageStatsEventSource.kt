package com.kritarth.clarity.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.UsageEventType
import com.kritarth.clarity.domain.repository.UsageEventSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads screen and keyguard events from the public [UsageStatsManager] API (Usage Access special permission).
 * Everything stays on the device; nothing is sent anywhere. All reads run on [Dispatchers.IO].
 */
class UsageStatsEventSource(context: Context) : UsageEventSource {

    private val appContext: Context = context.applicationContext

    override fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override suspend fun readEvents(fromMs: Long, toMs: Long): List<RawUsageEvent> {
        if (toMs <= fromMs) return emptyList()
        return withContext(Dispatchers.IO) {
            val manager = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val usageEvents: UsageEvents = manager.queryEvents(fromMs, toMs)
                ?: throw IllegalStateException("UsageStatsManager.queryEvents returned null")
            val scratch = UsageEvents.Event()
            val out = ArrayList<RawUsageEvent>()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(scratch)
                val type = map(scratch.eventType) ?: continue
                val timestamp = scratch.timeStamp
                if (timestamp < fromMs || timestamp >= toMs) continue
                out.add(RawUsageEvent(type, timestamp))
            }
            out.sortBy { it.timestampMs }
            out
        }
    }

    private fun map(eventType: Int): UsageEventType? = when (eventType) {
        UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventType.SCREEN_INTERACTIVE
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventType.SCREEN_NON_INTERACTIVE
        UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventType.KEYGUARD_HIDDEN
        UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventType.KEYGUARD_SHOWN
        UsageEvents.Event.DEVICE_STARTUP -> UsageEventType.DEVICE_STARTUP
        UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventType.DEVICE_SHUTDOWN
        else -> null
    }
}
