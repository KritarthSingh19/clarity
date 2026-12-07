package com.kritarth.clarity.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import com.kritarth.clarity.MainActivity
import com.kritarth.clarity.R
import com.kritarth.clarity.appGraph
import com.kritarth.clarity.domain.usecase.WidgetSnapshotProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile with today's screen time and unlocks; tapping opens Clarity. It is an ACTIVE_TILE: the system
 * binds it only when it needs an update (tile shown, or [TileService.requestListeningState] after a sync).
 * Data is read through the repositories (database work runs on their IO dispatcher), never on the main thread.
 */
class ClarityTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val graph = applicationContext.appGraph
                val snapshot = WidgetSnapshotProvider(
                    usage = graph.usageRepository,
                    sleep = graph.sleepRepository,
                    eventSource = graph.usageEventSource,
                ).snapshot()
                val tile = qsTile ?: return@launch
                tile.label = getString(R.string.tile_label)
                if (snapshot.hasUsageAccess) {
                    tile.state = Tile.STATE_ACTIVE
                    tile.subtitle = getString(
                        R.string.tile_subtitle,
                        shortDuration(snapshot.screenTimeMs),
                        getString(R.string.tile_unlocks_short, snapshot.unlockCount),
                    )
                } else {
                    tile.state = Tile.STATE_INACTIVE
                    tile.subtitle = getString(R.string.tile_needs_access)
                }
                tile.updateTile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Log only the class and message, never usage data; the previous tile contents stay.
                Log.e(TAG, "Tile update failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    override fun onStopListening() {
        loadJob?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            // The Intent overload is deprecated from API 34 but is the only one on API 31-33 (minSdk is 31).
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** "2h 14m" / "37m": short enough for a one-line tile subtitle. */
    private fun shortDuration(ms: Long): String {
        val minutes = (ms.coerceAtLeast(0L) / 60_000L).toInt()
        val h = minutes / 60
        val m = minutes % 60
        return if (h == 0) "${m}m" else "${h}h ${m}m"
    }

    private companion object {
        const val TAG = "ClarityTile"
    }
}
