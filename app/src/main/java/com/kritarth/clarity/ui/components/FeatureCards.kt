package com.kritarth.clarity.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.DailyGoalResult
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalProgress
import com.kritarth.clarity.domain.model.GoalStreaks
import com.kritarth.clarity.domain.model.Insight
import com.kritarth.clarity.domain.model.InsightsReport
import com.kritarth.clarity.domain.repository.AppInfoResolver
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

// ---------------------------------------------------------------------------------------------
// Shared UI models
// ---------------------------------------------------------------------------------------------

enum class LoadPhase { Loading, Content, Failed }

@Immutable
data class AppRowUi(
    val packageName: String,
    val label: String,
    val installed: Boolean,
    val foregroundMs: Long,
    val firstAfterUnlock: Int,
)

@Immutable
data class AppListUi(
    val phase: LoadPhase,
    val date: LocalDate,
    val rows: List<AppRowUi>,
    /** Time of the top app of the day (bars are proportional to it). */
    val maxMs: Long,
    val totalMs: Long,
    /** Unlocks attributed to an app (sum of "first app after unlock"). */
    val attributedUnlocks: Int,
    /** Apps that exist for the day but are not in [rows]. */
    val moreCount: Int,
) {
    companion object {
        fun loading(date: LocalDate) = AppListUi(LoadPhase.Loading, date, emptyList(), 0L, 0L, 0, 0)
        fun failed(date: LocalDate) = AppListUi(LoadPhase.Failed, date, emptyList(), 0L, 0L, 0, 0)
    }
}

@Immutable
data class GoalsUi(val result: DailyGoalResult?, val streaks: GoalStreaks?)

@Immutable
data class InsightsUi(
    val phase: LoadPhase,
    val report: InsightsReport?,
    /** Display names for packages used by insights. */
    val labels: Map<String, String>,
) {
    companion object {
        val Loading = InsightsUi(LoadPhase.Loading, null, emptyMap())
    }
}

@Immutable
data class ReportEntryUi(val weekStart: LocalDate, val weekEnd: LocalDate, val averageScreenMs: Long)

// ---------------------------------------------------------------------------------------------
// Goals card (Today)
// ---------------------------------------------------------------------------------------------

@Composable
fun GoalsCard(
    goals: GoalsUi,
    formatters: Formatters,
    notificationsBlocked: Boolean,
    onOpen: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val result = goals.result ?: return
    if (!result.hasActiveGoal) return
    val c = LocalClarityColors.current
    val streak = goals.streaks?.let { s -> listOfNotNull(s.screenTime?.currentDays, s.unlocks?.currentDays).minOrNull() } ?: 0
    GlassSurface(
        modifier.glassClickable(role = Role.Button, onClickLabel = stringResource(R.string.goals_title), onClick = onOpen),
        radius = Dim.radiusL,
    ) {
        Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClarityIcon(CIcon.Goals, c.accent, size = 20.dp)
                Text(
                    stringResource(R.string.goals_today_title),
                    style = ClarityType.title,
                    color = c.ink,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (streak > 0) {
                    Row(
                        Modifier
                            .background(c.accent.copy(alpha = 0.14f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ClarityIcon(CIcon.Streak, c.accent, size = 16.dp)
                        Text(
                            pluralStringResource(R.plurals.goals_streak_days, streak, streak),
                            style = ClarityType.label,
                            color = c.accent,
                            maxLines = 1,
                        )
                    }
                }
            }
            result.screenTime?.let { GoalRow(it, formatters) }
            result.unlocks?.let { GoalRow(it, formatters) }
            if (notificationsBlocked) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClarityIcon(CIcon.NotificationsOff, c.inkTertiary, size = 16.dp)
                    Text(
                        stringResource(R.string.notifications_off_inline),
                        style = ClarityType.label,
                        color = c.inkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    LinkButton(stringResource(R.string.notifications_open_settings), onOpenNotificationSettings)
                }
            }
        }
    }
}

@Composable
fun GoalRow(progress: GoalProgress, formatters: Formatters, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val isTime = progress.kind == GoalKind.SCREEN_TIME
    val name = stringResource(if (isTime) R.string.today_screen_time else R.string.today_unlocks)
    val value = if (isTime) {
        stringResource(R.string.goals_progress_screen_time, formatters.duration(progress.current), formatters.duration(progress.limit))
    } else {
        stringResource(R.string.goals_progress_unlocks, progress.current.toInt(), progress.limit.toInt())
    }
    val status = when {
        progress.isExceeded -> stringResource(
            R.string.goals_over_by,
            if (isTime) formatters.duration(progress.over) else progress.over.toString(),
        )
        else -> stringResource(
            R.string.goals_remaining,
            if (isTime) formatters.duration(progress.remaining) else progress.remaining.toString(),
        )
    }
    val percent = (progress.fraction * 100f).toInt()
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$name: $value. $status"
                progressBarRangeInfo = ProgressBarRangeInfo(progress.fraction.coerceIn(0f, 1f), 0f..1f)
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = ClarityType.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
            Text(value, style = ClarityType.body, color = c.inkSecondary, textAlign = TextAlign.End)
        }
        GoalBar(fraction = progress.fraction, exceeded = progress.isExceeded)
        Text(
            status,
            style = ClarityType.label,
            color = if (progress.isExceeded) c.accent else c.inkSecondary,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Top apps
// ---------------------------------------------------------------------------------------------

/** Proportional bar (4 dp). Grows with a spring from the left; staggered by 30 ms for the first rows. */
@Composable
private fun AppBar(fraction: Float, index: Int, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val grow = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (grow.value < 1f) {
            delay(index.coerceIn(0, 8) * 30L)
            grow.animateTo(1f, motion.appBarGrow)
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .drawWithCache {
                val track = c.ink.copy(alpha = 0.08f)
                val corner = CornerRadius(size.height / 2f)
                onDrawBehind {
                    drawRoundRect(track, cornerRadius = corner)
                    val w = size.width * fraction.coerceIn(0f, 1f) * grow.value
                    if (w > 0f) drawRoundRect(c.accentVivid, size = Size(w, size.height), cornerRadius = corner)
                }
            },
    )
}

@Composable
fun AppRow(
    row: AppRowUi,
    index: Int,
    maxMs: Long,
    resolver: AppInfoResolver,
    formatters: Formatters,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null,
) {
    val c = LocalClarityColors.current
    val name = if (row.installed) row.label else stringResource(R.string.app_uninstalled_suffix, row.label)
    val time = formatters.duration(row.foregroundMs)
    val fraction = if (maxMs > 0L) row.foregroundMs.toFloat() / maxMs else 0f
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .listEnter(index, key = row.packageName)
            .glassClickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dim.cardPadding, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${name}, $time"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rank != null) {
            Text(
                "%d".format(rank),
                style = ClarityType.label,
                color = c.inkTertiary,
                modifier = Modifier.width(24.dp),
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
        AppIcon(row.packageName, row.label, resolver, installed = row.installed)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                name,
                style = ClarityType.bodyLarge,
                color = c.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.firstAfterUnlock > 0) {
                Text(
                    pluralStringResource(R.plurals.apps_first_after_unlock_count, row.firstAfterUnlock, row.firstAfterUnlock),
                    style = ClarityType.label,
                    color = c.inkSecondary,
                )
            }
            Spacer(Modifier.height(2.dp))
            AppBar(fraction, index)
        }
        Text(time, style = ClarityType.title, color = c.ink, maxLines = 1)
    }
}

@Composable
private fun AppRowSkeleton() {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Dim.cardPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShimmerBox(Modifier.size(40.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ShimmerBox(Modifier.size(120.dp, 16.dp))
            ShimmerBox(Modifier.size(80.dp, 12.dp))
        }
        ShimmerBox(Modifier.size(48.dp, 18.dp))
    }
}

/** Top apps of one day (Today: 5 rows, Trends: 3). Tapping a row opens the app; the footer opens all apps. */
@Composable
fun TopAppsCard(
    list: AppListUi,
    resolver: AppInfoResolver,
    formatters: Formatters,
    dateLabel: String,
    maxRows: Int,
    onOpenApp: (String) -> Unit,
    onSeeAll: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    shared: SharedGlassState? = null,
) {
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    GlassSurface(
        modifier.onGloballyPositioned { bounds = it.boundsInRoot() },
        radius = Dim.radiusL,
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = Dim.cardPadding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dim.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClarityIcon(CIcon.Apps, c.accent, size = 20.dp)
                Text(
                    stringResource(R.string.apps_top_title),
                    style = ClarityType.title,
                    color = c.ink,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Text(dateLabel, style = ClarityType.label, color = c.inkSecondary)
            }
            Spacer(Modifier.height(4.dp))
            Crossfade(
                targetState = list.phase to list.rows.isEmpty(),
                animationSpec = tween(250, easing = ClarityEasing.Standard),
                label = "topAppsState",
            ) { (phase, empty) ->
                when {
                    phase == LoadPhase.Loading -> Column { repeat(maxRows.coerceAtMost(5)) { AppRowSkeleton() } }
                    phase == LoadPhase.Failed -> Row(
                        Modifier.fillMaxWidth().padding(horizontal = Dim.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.error_generic), style = ClarityType.body, color = c.inkSecondary, modifier = Modifier.weight(1f))
                        LinkButton(stringResource(R.string.action_retry), onRetry)
                    }
                    empty -> Column(Modifier.padding(horizontal = Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        EmptyState(CIcon.Apps, stringResource(R.string.apps_empty))
                        Text(
                            stringResource(R.string.apps_empty_hint),
                            style = ClarityType.label,
                            color = c.inkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> Column {
                        list.rows.take(maxRows).forEachIndexed { index, row ->
                            key(row.packageName) {
                                AppRow(
                                    row = row,
                                    index = index,
                                    maxMs = list.maxMs,
                                    resolver = resolver,
                                    formatters = formatters,
                                    onClick = { onOpenApp(row.packageName) },
                                )
                            }
                        }
                    }
                }
            }
            if (list.phase == LoadPhase.Content && list.rows.isNotEmpty()) {
                LinkButton(
                    stringResource(R.string.apps_see_all),
                    onClick = {
                        val rect = bounds
                        if (shared != null && rect != null) {
                            shared.begin(rect)
                            haptics.gestureStart()
                        }
                        onSeeAll()
                    },
                    modifier = Modifier.padding(horizontal = Dim.cardPadding),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Weekly report entry (Today)
// ---------------------------------------------------------------------------------------------

@Composable
fun ReportEntryCard(
    entry: ReportEntryUi,
    formatters: Formatters,
    dateFormat: java.time.format.DateTimeFormatter,
    onOpen: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val range = stringResource(R.string.report_week_range, dateFormat.format(entry.weekStart), dateFormat.format(entry.weekEnd))
    val subtitle = stringResource(R.string.report_entry_subtitle, range, formatters.duration(entry.averageScreenMs))
    val title = stringResource(R.string.report_entry_title)
    GlassSurface(
        modifier
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .glassClickable(role = Role.Button, onClickLabel = stringResource(R.string.report_open)) { onOpen(bounds) }
            .semantics(mergeDescendants = true) { contentDescription = "$title. $subtitle" },
        radius = Dim.radiusL,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(Dim.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ClarityIcon(CIcon.Report, c.accent, size = 24.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = ClarityType.title, color = c.ink)
                Text(subtitle, style = ClarityType.label, color = c.inkSecondary)
            }
            ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Insights (Today and Trends)
// ---------------------------------------------------------------------------------------------

private class InsightBar(val label: String, val fraction: Float, val value: String)

private class InsightText(val title: String, val body: String, val detail: String, val bars: List<InsightBar>)

@Composable
private fun insightText(insight: Insight, labels: Map<String, String>, formatters: Formatters): InsightText = when (insight) {
    is Insight.PeakUnlockHour -> {
        val hourText = formatters.time(LocalTime.of(insight.hour.coerceIn(0, 23), 0))
        val total = insight.totalUnlocks.coerceAtLeast(1)
        InsightText(
            title = stringResource(R.string.insight_peak_hour_title),
            body = stringResource(R.string.insight_peak_hour_body, hourText),
            detail = stringResource(
                R.string.insight_peak_hour_detail,
                insight.unlocksInHour,
                insight.totalUnlocks,
                insight.unlocksInHour * 100 / total,
                insight.days,
            ),
            bars = listOf(
                InsightBar(hourText, insight.unlocksInHour.toFloat() / total, insight.unlocksInHour.toString()),
                InsightBar(
                    stringResource(R.string.insight_other_hours),
                    (insight.totalUnlocks - insight.unlocksInHour).toFloat() / total,
                    (insight.totalUnlocks - insight.unlocksInHour).toString(),
                ),
            ),
        )
    }
    is Insight.WeekdayVsWeekend -> {
        val diff = insight.weekendAverageMs - insight.weekdayAverageMs
        val base = insight.weekdayAverageMs.coerceAtLeast(1L)
        val body = when {
            abs(diff) * 10L < base -> stringResource(R.string.insight_weekend_same)
            diff > 0 -> stringResource(R.string.insight_weekend_more, formatters.duration(diff))
            else -> stringResource(R.string.insight_weekend_less, formatters.duration(-diff))
        }
        val top = maxOf(insight.weekdayAverageMs, insight.weekendAverageMs).coerceAtLeast(1L).toFloat()
        InsightText(
            title = stringResource(R.string.insight_weekend_title),
            body = body,
            detail = stringResource(
                R.string.insight_weekend_detail,
                formatters.duration(insight.weekdayAverageMs),
                insight.weekdayDays,
                formatters.duration(insight.weekendAverageMs),
                insight.weekendDays,
            ),
            bars = listOf(
                InsightBar(stringResource(R.string.insight_weekdays), insight.weekdayAverageMs / top, formatters.duration(insight.weekdayAverageMs)),
                InsightBar(stringResource(R.string.insight_weekends), insight.weekendAverageMs / top, formatters.duration(insight.weekendAverageMs)),
            ),
        )
    }
    is Insight.FollowingApp -> {
        val name = labels[insight.packageName] ?: insight.packageName
        val total = insight.totalUnlocksWithApp.coerceAtLeast(1)
        InsightText(
            title = stringResource(R.string.insight_following_title),
            body = stringResource(R.string.insight_following_body, name),
            detail = stringResource(
                R.string.insight_following_detail,
                insight.count,
                insight.totalUnlocksWithApp,
                insight.count * 100 / total,
                insight.days,
            ),
            bars = listOf(
                InsightBar(name, insight.count.toFloat() / total, insight.count.toString()),
                InsightBar(
                    stringResource(R.string.insight_other_apps),
                    (insight.totalUnlocksWithApp - insight.count).toFloat() / total,
                    (insight.totalUnlocksWithApp - insight.count).toString(),
                ),
            ),
        )
    }
}

@Composable
private fun InsightCard(insight: Insight, labels: Map<String, String>, formatters: Formatters, index: Int) {
    val c = LocalClarityColors.current
    val text = insightText(insight, labels, formatters)
    var expanded by remember(insight.id) { mutableStateOf(false) }
    GlassSurface(
        Modifier.fillMaxWidth().cardEnter(delayMs = index * 60L, rise = 0.dp, scaleFrom = 0.98f, key = insight.id),
        radius = Dim.radiusL,
    ) {
        Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(40.dp).background(c.accentVivid.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { ClarityIcon(CIcon.Insight, c.accent, size = 22.dp) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text.title, style = ClarityType.label, color = c.inkSecondary)
                    Text(text.body, style = ClarityType.bodyLarge, color = c.ink)
                }
            }
            Text(text.detail, style = ClarityType.label, color = c.inkSecondary)
            // Two pre-defined states cross-faded; the card is not animated in height.
            Crossfade(targetState = expanded, animationSpec = tween(150, easing = ClarityEasing.Standard), label = "insightDetails") { open ->
                if (open) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        text.bars.forEach { bar -> InsightBarRow(bar) }
                    }
                } else {
                    Spacer(Modifier.height(0.dp))
                }
            }
            LinkButton(
                text = stringResource(if (expanded) R.string.insights_hide_details else R.string.insights_show_details),
                onClick = { expanded = !expanded },
            )
        }
    }
}

@Composable
private fun InsightBarRow(bar: InsightBar) {
    val c = LocalClarityColors.current
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${bar.label}: ${bar.value}" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row {
            Text(bar.label, style = ClarityType.label, color = c.inkSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(bar.value, style = ClarityType.label, color = c.ink, maxLines = 1)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .drawWithCache {
                    val track = c.ink.copy(alpha = 0.08f)
                    val corner = CornerRadius(size.height / 2f)
                    onDrawBehind {
                        drawRoundRect(track, cornerRadius = corner)
                        val w = size.width * bar.fraction.coerceIn(0f, 1f)
                        if (w > 0f) drawRoundRect(c.accentVivid, size = Size(w, size.height), cornerRadius = corner)
                    }
                },
        )
    }
}

/**
 * Plain-language observations. Shows nothing while loading or when there are no insights and [showNeedsData] is
 * false (Today); on Trends [showNeedsData] adds the quiet "after 7 days" hint with its progress.
 */
@Composable
fun InsightsSection(
    ui: InsightsUi,
    formatters: Formatters,
    showNeedsData: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val report = ui.report
    if (ui.phase != LoadPhase.Content || report == null) return
    if (!report.isAvailable) {
        if (!showNeedsData) return
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.insights_needs_data, InsightsReport.MIN_DAYS_OF_DATA, report.daysOfData),
                style = ClarityType.label,
                color = c.inkSecondary,
            )
            ThinProgress(report.daysOfData.toFloat() / InsightsReport.MIN_DAYS_OF_DATA)
        }
        return
    }
    if (report.insights.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dim.cardGap)) {
        SectionHeader(CIcon.Insight, stringResource(R.string.insights_title))
        report.insights.forEachIndexed { index, insight ->
            key(insight.id) { InsightCard(insight, ui.labels, formatters, index) }
        }
        Text(
            stringResource(R.string.insights_based_on, report.windowDays),
            style = ClarityType.label,
            color = c.inkTertiary,
        )
    }
}
