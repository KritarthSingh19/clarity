package com.kritarth.clarity.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.kritarth.clarity.appGraph

/**
 * Asks WorkManager for a one-off sync + widget refresh. Enqueuing is cheap and non-blocking, so it is safe on the
 * receiver's main thread. Used when a widget is first placed and whenever the system asks widgets to update
 * (including right after the app was updated).
 */
private fun requestFreshData(context: Context) {
    context.appGraph.scheduler.requestSyncNow()
}

/** Receiver for the small (2x2) widget. Exported in the manifest with the APPWIDGET_UPDATE filter. */
class ClaritySmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClaritySmallWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        requestFreshData(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        requestFreshData(context)
    }
}

/** Receiver for the medium (4x2) widget. Exported in the manifest with the APPWIDGET_UPDATE filter. */
class ClarityMediumWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClarityMediumWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        requestFreshData(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        requestFreshData(context)
    }
}
