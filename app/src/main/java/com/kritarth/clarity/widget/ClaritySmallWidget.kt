package com.kritarth.clarity.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.fillMaxSize
import androidx.glance.GlanceModifier
import com.kritarth.clarity.R

/** Small 2x2 widget: screen time and unlocks today, frosted treatment, tap opens the app. */
class ClaritySmallWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Data is read before composing so the launcher keeps the loading layout until real numbers exist.
        val snapshot = WidgetSnapshotLoader.load(context)
        provideContent {
            val description = if (snapshot.hasUsageAccess) {
                WidgetFormat.todaySummary(context, snapshot)
            } else {
                context.getString(R.string.widget_needs_access)
            }
            FrostedFrame(padding = 12.dp, description = description) {
                if (snapshot.hasUsageAccess) {
                    TodayColumn(context, snapshot, GlanceModifier.fillMaxSize())
                } else {
                    NeedsAccess(context)
                }
            }
        }
    }
}
