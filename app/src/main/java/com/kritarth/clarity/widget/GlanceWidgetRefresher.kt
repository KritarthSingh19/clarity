package com.kritarth.clarity.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.kritarth.clarity.domain.repository.WidgetRefresher

/**
 * Re-renders every placed Clarity widget. Called by the sync worker after each sync/retention pass. Glance does the
 * rendering on its own background coroutine; widgets that are not placed are skipped by [updateAll].
 */
class GlanceWidgetRefresher(context: Context) : WidgetRefresher {

    private val appContext: Context = context.applicationContext

    override suspend fun updateAll() {
        ClaritySmallWidget().updateAll(appContext)
        ClarityMediumWidget().updateAll(appContext)
    }
}
