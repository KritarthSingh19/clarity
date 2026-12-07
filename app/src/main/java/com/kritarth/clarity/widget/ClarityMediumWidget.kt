package com.kritarth.clarity.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.WidgetSnapshot

/** Medium 4x2 widget: today on the left, last night's sleep on the right. */
class ClarityMediumWidget : GlanceAppWidget() {

    // Exact: the sleep mini bar needs real widths (Glance only supports equal weights).
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotLoader.load(context)
        provideContent {
            val description = if (snapshot.hasUsageAccess) {
                WidgetFormat.todaySummary(context, snapshot, allGoals = true) + ". " +
                    WidgetFormat.sleepSummary(context, snapshot.lastNightSleep)
            } else {
                context.getString(R.string.widget_needs_access)
            }
            FrostedFrame(padding = 14.dp, description = description) {
                if (snapshot.hasUsageAccess) {
                    MediumContent(context, snapshot)
                } else {
                    NeedsAccess(context)
                }
            }
        }
    }
}

@Composable
private fun MediumContent(context: Context, snapshot: WidgetSnapshot) {
    // Frame padding 14 dp on both sides, divider column 1 dp + 12 dp gaps on both sides of it.
    val halfWidth: Dp = ((LocalSize.current.width - 28.dp - 25.dp) / 2f).coerceAtLeast(0.dp)
    Row(modifier = GlanceModifier.fillMaxSize()) {
        TodayColumn(context, snapshot, GlanceModifier.defaultWeight().fillMaxHeight(), perGoal = true)
        Spacer(GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.fillMaxHeight().padding(vertical = 12.dp)) {
            Box(
                modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(WidgetColors.divider),
            ) {}
        }
        Spacer(GlanceModifier.width(12.dp))
        SleepColumn(context, snapshot.lastNightSleep, halfWidth, GlanceModifier.defaultWeight().fillMaxHeight())
    }
}

@Composable
private fun SleepColumn(context: Context, sleep: SleepWindow?, barWidth: Dp, modifier: GlanceModifier) {
    if (sleep == null) {
        Column(modifier = modifier) {
            LabelRow(R.drawable.ic_widget_bedtime, WidgetColors.inkTertiary, context.getString(R.string.widget_last_night))
            WidgetText("–", 24.sp, WidgetColors.ink, bold = true)
            WidgetText(context.getString(R.string.widget_no_sleep), 12.sp, WidgetColors.inkSecondary, maxLines = 2)
        }
        return
    }
    val longSleep = sleep.durationMs >= TEN_HOURS_MS
    Column(modifier = modifier) {
        LabelRow(R.drawable.ic_widget_bedtime, WidgetColors.sleep, context.getString(R.string.widget_last_night))
        WidgetText(
            text = WidgetFormat.duration(context, sleep.durationMs),
            size = if (longSleep) 20.sp else 24.sp,
            color = WidgetColors.ink,
            bold = true,
        )
        WidgetText(WidgetFormat.sleepRange(context, sleep), 12.sp, WidgetColors.inkSecondary)
        Spacer(GlanceModifier.defaultWeight())
        SleepBar(sleep, barWidth)
    }
}

/** 6 dp bar over the 21:00-11:00 axis: track / sleep / track, widths proportional to minutes. */
@Composable
private fun SleepBar(sleep: SleepWindow, width: Dp) {
    val (before, asleep, after) = WidgetFormat.sleepBarMinutes(sleep)
    val total = WidgetFormat.AXIS_MINUTES.toFloat()
    val usable = width.value
    Row(modifier = GlanceModifier.width(width).height(6.dp).cornerRadius(3.dp)) {
        Box(
            modifier = GlanceModifier.width((usable * before / total).dp).fillMaxHeight()
                .background(WidgetColors.divider),
        ) {}
        Box(
            modifier = GlanceModifier.width((usable * asleep / total).dp).fillMaxHeight()
                .background(WidgetColors.sleep),
        ) {}
        Box(
            modifier = GlanceModifier.width((usable * after / total).dp).fillMaxHeight()
                .background(WidgetColors.divider),
        ) {}
    }
}
