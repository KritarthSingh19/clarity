package com.kritarth.clarity.widget

import android.content.Context
import android.content.Intent
import androidx.glance.LocalContext
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.kritarth.clarity.MainActivity
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalProgress
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.WidgetSnapshot
import java.time.ZoneId
import java.util.Date

/** Day/night colours from docs/design (section 13.1). Glance resolves them against the current uiMode. */
internal object WidgetColors {
    /** Frosted fill (no blur): mid-point of the design gradient, alpha 0.96. */
    val fill = androidx.glance.color.ColorProvider(day = Color(0xF5EBEDFF), night = Color(0xF5191F4C))
    val ink = androidx.glance.color.ColorProvider(day = Color(0xFF15132B), night = Color(0xFFF6F5FF))
    val inkSecondary = androidx.glance.color.ColorProvider(day = Color(0xFF4A4668), night = Color(0xFFD6D3F0))
    val inkTertiary = androidx.glance.color.ColorProvider(day = Color(0xFF5B5778), night = Color(0xFFBDB9DE))
    val accent = androidx.glance.color.ColorProvider(day = Color(0xFF4328C8), night = Color(0xFFC0B5FF))
    val sleep = androidx.glance.color.ColorProvider(day = Color(0xFF3B3FB5), night = Color(0xFFB4C1FF))
    val warning = androidx.glance.color.ColorProvider(day = Color(0xFF8A4B00), night = Color(0xFFFFC266))
    val divider = androidx.glance.color.ColorProvider(day = Color(0x1A15132B), night = Color(0x1AF6F5FF))

    /** Goal bar fill (accentVivid) and the calm fill once a goal is passed (accentSecondary); never red. */
    val goalFill = androidx.glance.color.ColorProvider(day = Color(0xFF5B3FF0), night = Color(0xFFA090FF))
    val goalCalm = androidx.glance.color.ColorProvider(day = Color(0xFF0A8FB8), night = Color(0xFF3CD7F0))
}

internal val WidgetCornerRadius: Dp = 28.dp

/** Frosted (non-blurred) container: day/night fill, hairline border and top highlight, tap opens the app. */
@Composable
internal fun FrostedFrame(
    padding: Dp,
    description: String,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(WidgetCornerRadius)
            .background(WidgetColors.fill)
            .semantics { contentDescription = description }
            .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_overlay_frosted))
                .padding(padding),
        ) {
            content()
        }
    }
}

@Composable
internal fun WidgetIcon(@DrawableRes res: Int, tint: ColorProvider, size: Dp) {
    Image(
        provider = ImageProvider(res),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}

@Composable
internal fun WidgetText(
    text: String,
    size: TextUnit,
    color: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
    bold: Boolean = false,
    medium: Boolean = false,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = when {
                bold -> FontWeight.Bold
                medium -> FontWeight.Medium
                else -> FontWeight.Normal
            },
            textAlign = align,
        ),
    )
}

/** Icon + 12 sp label row, with an optional trailing goal percentage (12 sp bold; accent once exceeded). */
@Composable
internal fun LabelRow(
    @DrawableRes icon: Int,
    iconTint: ColorProvider,
    label: String,
    trailing: String? = null,
    trailingExceeded: Boolean = false,
) {
    Row(
        modifier = if (trailing != null) GlanceModifier.fillMaxWidth() else GlanceModifier,
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        WidgetIcon(icon, iconTint, 16.dp)
        Spacer(GlanceModifier.width(6.dp))
        WidgetText(label, 12.sp, WidgetColors.inkSecondary, medium = true)
        if (trailing != null) {
            Spacer(GlanceModifier.defaultWeight())
            WidgetText(
                text = trailing,
                size = 12.sp,
                color = if (trailingExceeded) WidgetColors.accent else WidgetColors.ink,
                bold = true,
            )
        }
    }
}

/** Thin goal bar drawn at the last synced fraction; full and calm once the goal is passed. */
@Composable
internal fun GoalBar(progress: GoalProgress, height: Dp) {
    LinearProgressIndicator(
        progress = progress.fraction.coerceIn(0f, 1f),
        modifier = GlanceModifier.fillMaxWidth().height(height),
        color = if (progress.isExceeded) WidgetColors.goalCalm else WidgetColors.goalFill,
        backgroundColor = WidgetColors.divider,
    )
}

/**
 * Today column (design 13.2 / 27): screen time, divider, unlocks; items are spread over the full height.
 * With no active goal this is exactly the v1.0 layout. With goals: [perGoal] = false (small widget) shows only the
 * goal with the highest fraction on the first row and as the divider bar; [perGoal] = true (medium widget) shows
 * each goal next to its own metric, with a 4 dp unlock bar under the unlock count.
 * [modifier] must provide a bounded size (fillMaxSize or weight + fillMaxHeight).
 */
@Composable
internal fun TodayColumn(
    context: Context,
    snapshot: WidgetSnapshot,
    modifier: GlanceModifier,
    perGoal: Boolean = false,
) {
    val longScreenTime = snapshot.screenTimeMs >= TEN_HOURS_MS
    val screenGoal = snapshot.goalProgress.firstOrNull { it.kind == GoalKind.SCREEN_TIME }
    val unlockGoal = snapshot.goalProgress.firstOrNull { it.kind == GoalKind.UNLOCKS }
    // Small widget: the single most advanced goal (ties prefer screen time, which comes first in the list).
    val headline = if (perGoal) screenGoal else snapshot.goalProgress.maxByOrNull { it.fraction }
    val unlockRowGoal = if (perGoal) unlockGoal else null
    Column(modifier = modifier) {
        LabelRow(
            icon = R.drawable.ic_widget_smartphone,
            iconTint = WidgetColors.accent,
            label = context.getString(R.string.widget_screen_time),
            trailing = headline?.let { WidgetFormat.percent(it) },
            trailingExceeded = headline?.isExceeded == true,
        )
        WidgetText(
            text = WidgetFormat.duration(context, snapshot.screenTimeMs),
            size = if (longScreenTime) 20.sp else 24.sp,
            color = WidgetColors.ink,
            bold = true,
        )
        Spacer(GlanceModifier.defaultWeight())
        if (headline != null) {
            GoalBar(headline, 6.dp)
        } else {
            Box(
                modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(WidgetColors.divider),
            ) {}
        }
        Spacer(GlanceModifier.defaultWeight())
        LabelRow(
            icon = R.drawable.ic_widget_lock_open,
            iconTint = WidgetColors.accent,
            label = context.getString(R.string.widget_unlocks),
            trailing = unlockRowGoal?.let { WidgetFormat.percent(it) },
            trailingExceeded = unlockRowGoal?.isExceeded == true,
        )
        WidgetText(
            text = snapshot.unlockCount.toString(),
            size = 24.sp,
            color = WidgetColors.ink,
            bold = true,
        )
        if (unlockRowGoal != null) {
            Spacer(GlanceModifier.height(2.dp))
            GoalBar(unlockRowGoal, 4.dp)
        }
    }
}

/** Shown instead of the numbers while Usage Access is off. */
@Composable
internal fun NeedsAccess(context: Context) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        WidgetIcon(R.drawable.ic_widget_key, WidgetColors.warning, 24.dp)
        Spacer(GlanceModifier.height(6.dp))
        WidgetText(
            text = context.getString(R.string.widget_needs_access),
            size = 12.sp,
            color = WidgetColors.ink,
            modifier = GlanceModifier.fillMaxWidth(),
            align = TextAlign.Center,
            maxLines = 3,
        )
    }
}

internal const val TEN_HOURS_MS: Long = 10L * 60 * 60 * 1000

/** Text formatting shared by both widgets (uses string resources and the system 12/24 h preference). */
internal object WidgetFormat {

    fun duration(context: Context, ms: Long): String {
        val totalMinutes = (ms.coerceAtLeast(0L) / 60_000L)
        val hours = (totalMinutes / 60).toInt()
        val minutes = (totalMinutes % 60).toInt()
        return if (hours == 0) {
            context.getString(R.string.duration_minutes, minutes)
        } else {
            context.getString(R.string.duration_hours_minutes, hours, minutes)
        }
    }

    fun sleepRange(context: Context, sleep: SleepWindow): String {
        val format = DateFormat.getTimeFormat(context)
        return format.format(Date(sleep.startMs)) + " – " + format.format(Date(sleep.endMs))
    }

    /** "42%" for a goal, "100%+" once it is passed. */
    fun percent(progress: GoalProgress): String =
        if (progress.isExceeded) "100%+" else "${(progress.fraction * 100f).toInt().coerceIn(0, 100)}%"

    private fun goalSpoken(context: Context, progress: GoalProgress): String {
        val label = context.getString(
            if (progress.kind == GoalKind.SCREEN_TIME) R.string.widget_screen_time else R.string.widget_unlocks,
        )
        return context.getString(R.string.goals_a11y_progress, label, (progress.fraction * 100f).toInt())
    }

    /**
     * Spoken summary for the small widget (and the left half of the medium one). Goals are appended only when active:
     * the small widget names the one it shows, the medium widget ([allGoals]) names both.
     */
    fun todaySummary(context: Context, snapshot: WidgetSnapshot, allGoals: Boolean = false): String {
        val base = context.getString(R.string.widget_screen_time) + " " + duration(context, snapshot.screenTimeMs) + ", " +
            context.getString(R.string.widget_unlocks) + " " + snapshot.unlockCount
        val goals = if (allGoals) snapshot.goalProgress else listOfNotNull(snapshot.goalProgress.maxByOrNull { it.fraction })
        return if (goals.isEmpty()) base else base + ". " + goals.joinToString(", ") { goalSpoken(context, it) }
    }

    fun sleepSummary(context: Context, sleep: SleepWindow?): String =
        if (sleep == null) {
            context.getString(R.string.widget_last_night) + ": " + context.getString(R.string.widget_no_sleep)
        } else {
            context.getString(R.string.widget_last_night) + " " + duration(context, sleep.durationMs) + ", " +
                sleepRange(context, sleep)
        }

    /** Bar axis: 21:00 the evening before to 11:00 on the wake-up day (14 h). */
    const val AXIS_MINUTES: Long = 14L * 60

    /**
     * Splits the 21:00-11:00 axis into (before sleep, asleep, after sleep) minutes; sleep outside the axis is
     * clamped. The three values always sum to [AXIS_MINUTES].
     */
    fun sleepBarMinutes(sleep: SleepWindow): Triple<Long, Long, Long> {
        val zone = ZoneId.systemDefault()
        val axisStartMs = sleep.nightEndingOn.minusDays(1).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        val before = ((sleep.startMs - axisStartMs) / 60_000L).coerceIn(0L, AXIS_MINUTES)
        val endOffset = ((sleep.endMs - axisStartMs) / 60_000L).coerceIn(before, AXIS_MINUTES)
        return Triple(before, endOffset - before, AXIS_MINUTES - endOffset)
    }
}
