// This file lives in work/ but declares package com.kritarth.clarity.tile, the package the manifest and
// docs/ARCHITECTURE.md section 20 fix for the service (the backend agent may only write under work/, data/,
// security/, di/ and domain/usecase/). Kotlin does not require the directory to match the package.
package com.kritarth.clarity.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import com.kritarth.clarity.MainActivity
import com.kritarth.clarity.R
import com.kritarth.clarity.appGraph
import com.kritarth.clarity.featureGraph
import com.kritarth.clarity.domain.model.AppLinks
import com.kritarth.clarity.domain.usecase.WidgetSnapshotProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile with today's screen time and unlocks; tapping it opens Clarity. The tile is an
 * ACTIVE_TILE: it refreshes when the system starts listening and when SyncWorker calls
 * `TileService.requestListeningState`. Data is read from the local repositories on their IO dispatchers; the main
 * thread only sets the tile fields. It shows the same totals the widgets already show; opening Clarity still
 * requires the app lock.
 */
class ClarityTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refreshJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        refreshJob?.cancel()
        refreshJob = scope.launch { refresh() }
    }

    // The PendingIntent overload only exists from API 34 (used below); minSdk is 31, so the Intent overload
    // is the only option on API 31-33.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(AppLinks.EXTRA_DESTINATION, AppLinks.DEST_TODAY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION") // the PendingIntent overload only exists from API 34; minSdk is 31
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun refresh() {
        val tile = qsTile ?: return
        val graph = applicationContext.appGraph
        try {
            if (!graph.usageEventSource.hasUsageAccess()) {
                tile.label = getString(R.string.tile_label)
                tile.subtitle = getString(R.string.tile_needs_access)
                tile.state = Tile.STATE_INACTIVE
                tile.updateTile()
                return
            }
            val snapshot = WidgetSnapshotProvider(
                usage = graph.usageRepository,
                sleep = graph.sleepRepository,
                eventSource = graph.usageEventSource,
                goals = applicationContext.featureGraph.goalsRepository,
            ).snapshot()
            tile.label = getString(R.string.tile_label)
            tile.subtitle = getString(
                R.string.tile_subtitle,
                duration(snapshot.screenTimeMs),
                resources.getQuantityString(R.plurals.unlocks_count, snapshot.unlockCount, snapshot.unlockCount),
            )
            tile.state = Tile.STATE_ACTIVE
            tile.updateTile()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing is known: show the tile as inactive without numbers instead of stale or invented ones.
            Log.e(TAG, "Tile refresh failed: ${e.javaClass.name}: ${e.message}")
            tile.label = getString(R.string.tile_label)
            tile.subtitle = null
            tile.state = Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    private fun duration(ms: Long): String {
        val totalMinutes = (ms.coerceAtLeast(0L) / 60_000L).toInt()
        return if (totalMinutes < 60) {
            getString(R.string.duration_minutes, totalMinutes)
        } else {
            getString(R.string.duration_hours_minutes, totalMinutes / 60, totalMinutes % 60)
        }
    }

    private companion object {
        const val TAG = "ClarityTile"
    }
}
