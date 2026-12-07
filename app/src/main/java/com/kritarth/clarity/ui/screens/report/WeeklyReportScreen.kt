package com.kritarth.clarity.ui.screens.report

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.DayHighlight
import com.kritarth.clarity.domain.model.GoalStreak
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.ui.RootUi
import com.kritarth.clarity.ui.components.BackHeader
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.EmptyState
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.Formatters
import com.kritarth.clarity.ui.components.GlassBanner
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.IconAction
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.RollingText
import com.kritarth.clarity.ui.components.SharedGlassState
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.Sparkline
import com.kritarth.clarity.ui.components.cardEnter
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.components.sharedDestination
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Weekly report: a calm summary of one Monday..Sunday week. Every figure says what it is based on. */
@Composable
fun WeeklyReportScreen(
    viewModel: WeeklyReportViewModel,
    root: RootUi,
    shared: SharedGlassState,
    onBack: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val formatters = rememberFormatters()
    val dim = if (root.hasUsageAccess) 1f else 0.6f
    val locale = remember { Locale.getDefault() }
    val rangeText = remember(ui.weekStart, ui.weekEnd) { weekRangeText(ui.weekStart, ui.weekEnd, locale) }
    val dayFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", locale) }

    // Week switch: the content slides 24 dp from the side we came from and fades in (graphicsLayer only).
    val slide = remember { Animatable(1f) }
    LaunchedEffect(ui.weekEnd) {
        if (ui.direction != 0) {
            slide.snapTo(0f)
            slide.animateTo(1f, motion.reportWeekSwitch)
        }
    }
    val slideModifier = Modifier.graphicsLayer {
        val p = slide.value
        translationX = (1f - p) * -ui.direction * 24.dp.toPx()
        alpha = p.coerceIn(0f, 1f)
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "header", contentType = "header") {
            BackHeader(stringResource(R.string.report_title), onBack, Modifier.contentWidth())
        }
        if (!root.hasUsageAccess) {
            item(key = "banner", contentType = "banner") {
                Box(Modifier.contentWidth()) {
                    GlassBanner(
                        icon = CIcon.Key,
                        text = stringResource(R.string.usage_access_missing_banner),
                        tone = c.warning,
                        actionLabel = stringResource(R.string.usage_access_open_settings),
                        onAction = onOpenUsageSettings,
                    )
                }
            }
        }
        item(key = "week-switch", contentType = "week-switch") {
            Row(Modifier.contentWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconAction(
                    CIcon.ChevronLeft,
                    stringResource(R.string.report_previous_week),
                    onClick = {
                        haptics.tabSelect()
                        viewModel.previousWeek()
                    },
                    enabled = ui.canPrevious,
                )
                Text(
                    rangeText,
                    style = ClarityType.title,
                    color = c.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconAction(
                    CIcon.Chevron,
                    stringResource(R.string.report_next_week),
                    onClick = {
                        haptics.tabSelect()
                        viewModel.nextWeek()
                    },
                    enabled = ui.canNext,
                )
            }
        }

        val report = ui.report
        when {
            ui.phase == LoadPhase.Failed -> item(key = "error", contentType = "error") {
                ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
            }
            ui.phase == LoadPhase.Loading -> item(key = "loading", contentType = "loading") {
                GlassSurface(Modifier.contentWidth().sharedDestination(shared), radius = Dim.radiusXl) {
                    Column(Modifier.fillMaxWidth().padding(Dim.heroPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ShimmerBox(Modifier.size(120.dp, 14.dp))
                        ShimmerBox(Modifier.size(180.dp, 44.dp))
                        ShimmerBox(Modifier.fillMaxWidth().height(76.dp), radius = 8.dp)
                    }
                }
            }
            report == null -> item(key = "empty", contentType = "empty") {
                GlassSurface(Modifier.contentWidth().sharedDestination(shared), radius = Dim.radiusXl) {
                    Column(Modifier.fillMaxWidth().padding(Dim.heroPadding)) {
                        EmptyState(CIcon.EmptyDay, stringResource(R.string.report_empty))
                    }
                }
            }
            else -> {
                item(key = "hero", contentType = "hero") {
                    Box(slideModifier.contentWidth().alpha(dim)) {
                        HeroCard(ui, report, formatters, Modifier.sharedDestination(shared))
                    }
                }
                item(key = "tiles", contentType = "tiles") {
                    Row(
                        slideModifier.contentWidth().alpha(dim).height(IntrinsicSize.Min).cardEnter(40, key = ui.weekEnd),
                        horizontalArrangement = Arrangement.spacedBy(Dim.cardGap),
                    ) {
                        MetricTile(
                            icon = CIcon.Unlocks,
                            label = stringResource(R.string.report_average_unlocks),
                            value = report.totals.averageUnlocks.toString(),
                            change = report.unlocksChangePercent,
                            moreText = { stringResource(R.string.report_change_unlocks_more, it) },
                            lessText = { stringResource(R.string.report_change_unlocks_less, it) },
                            sameText = stringResource(R.string.report_change_unlocks_same),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        MetricTile(
                            icon = CIcon.Sessions,
                            label = stringResource(R.string.report_total_unlocks),
                            value = report.totals.totalUnlocks.toString(),
                            change = null,
                            moreText = { "" },
                            lessText = { "" },
                            sameText = "",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                val best = report.bestDay
                val worst = report.worstDay
                if (best != null && worst != null) {
                    item(key = "days", contentType = "days") {
                        GlassSurface(slideModifier.contentWidth().alpha(dim).cardEnter(80, key = ui.weekEnd), radius = Dim.radiusL) {
                            Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                DayRow(stringResource(R.string.report_best_day), best, c.good, dayFormat, formatters)
                                DayRow(stringResource(R.string.report_worst_day), worst, c.accent, dayFormat, formatters)
                            }
                        }
                    }
                }
                item(key = "sleep", contentType = "sleep") {
                    GlassSurface(slideModifier.contentWidth().alpha(dim).cardEnter(120, key = ui.weekEnd), radius = Dim.radiusL) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(Dim.cardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ClarityIcon(CIcon.Sleep, c.sleep, size = 24.dp)
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.report_sleep_average), style = ClarityType.label, color = c.inkSecondary)
                                val sleep = report.averageSleepMs
                                if (sleep != null) {
                                    Text(formatters.duration(sleep), style = ClarityType.statValue, color = c.ink)
                                } else {
                                    Text(stringResource(R.string.sleep_no_data), style = ClarityType.body, color = c.inkSecondary)
                                }
                            }
                        }
                    }
                }
                val streaks = report.goalStreaks
                if (streaks.screenTime != null || streaks.unlocks != null) {
                    item(key = "streaks", contentType = "streaks") {
                        GlassSurface(slideModifier.contentWidth().alpha(dim).cardEnter(160, key = ui.weekEnd), radius = Dim.radiusL) {
                            Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ClarityIcon(CIcon.Streak, c.accent, size = 20.dp)
                                    Text(
                                        stringResource(R.string.report_streaks_title),
                                        style = ClarityType.title,
                                        color = c.ink,
                                        modifier = Modifier.semantics { heading() },
                                    )
                                }
                                streaks.screenTime?.let { StreakRow(stringResource(R.string.report_streak_screen), it) }
                                streaks.unlocks?.let { StreakRow(stringResource(R.string.report_streak_unlocks), it) }
                            }
                        }
                    }
                }
                item(key = "footer", contentType = "footer") {
                    Text(
                        stringResource(R.string.report_footer),
                        style = ClarityType.label,
                        color = c.inkTertiary,
                        modifier = Modifier.contentWidth().padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCard(ui: ReportUi, report: WeeklyReport, formatters: Formatters, modifier: Modifier) {
    val c = LocalClarityColors.current
    val totals = report.totals
    val average = formatters.duration(totals.averageScreenMs)
    val total = formatters.duration(totals.totalScreenMs)
    val summary = stringResource(R.string.report_hero_summary, average, total, totals.daysWithData)
    GlassSurface(modifier.fillMaxWidth().cardEnter(0, key = ui.weekEnd), radius = Dim.radiusXl) {
        Column(Modifier.fillMaxWidth().padding(Dim.heroPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.report_average_screen), style = ClarityType.label, color = c.inkSecondary)
            RollingText(average, ClarityType.display, c.ink)
            report.screenTimeChangePercent?.let { percent ->
                ChangeChip(
                    percent = percent,
                    moreText = stringResource(R.string.report_change_screen_more, abs(percent)),
                    lessText = stringResource(R.string.report_change_screen_less, abs(percent)),
                    sameText = stringResource(R.string.report_change_screen_same),
                )
            } ?: Text(stringResource(R.string.report_no_previous), style = ClarityType.label, color = c.inkSecondary)
            ui.spark?.let { Sparkline(it, summary) }
            Text(
                stringResource(R.string.report_total_line, total, totals.daysWithData),
                style = ClarityType.label,
                color = c.inkSecondary,
            )
            if (totals.daysWithData < 7) {
                Text(stringResource(R.string.report_partial, totals.daysWithData), style = ClarityType.label, color = c.inkSecondary)
            }
        }
    }
}

/** Up = more screen time = warning; down = less = good. Sign and trend icon always accompany the colour. */
@Composable
private fun ChangeChip(percent: Int, moreText: String, lessText: String, sameText: String) {
    val c = LocalClarityColors.current
    val tone = when {
        percent > 0 -> c.warning
        percent < 0 -> c.good
        else -> c.inkSecondary
    }
    val text = when {
        percent > 0 -> moreText
        percent < 0 -> lessText
        else -> sameText
    }
    Row(
        Modifier
            .heightIn(min = 32.dp)
            .background(tone.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (percent != 0) ClarityIcon(if (percent > 0) CIcon.TrendUp else CIcon.TrendDown, tone, size = 16.dp)
        Text(text, style = ClarityType.label, color = tone)
    }
}

@Composable
private fun MetricTile(
    icon: CIcon,
    label: String,
    value: String,
    change: Int?,
    moreText: @Composable (Int) -> String,
    lessText: @Composable (Int) -> String,
    sameText: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    GlassSurface(
        modifier.clearAndSetSemantics { contentDescription = "$label $value" },
        radius = Dim.radiusM,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ClarityIcon(icon, c.accent, size = 22.dp)
            RollingText(value, ClarityType.statValue, c.ink)
            Text(label, style = ClarityType.label, color = c.inkSecondary, maxLines = 2)
            if (change != null) {
                ChangeChip(change, moreText(abs(change)), lessText(abs(change)), sameText)
            }
        }
    }
}

@Composable
private fun DayRow(label: String, day: DayHighlight, tone: Color, format: DateTimeFormatter, formatters: Formatters) {
    val c = LocalClarityColors.current
    val value = stringResource(
        R.string.report_day_value,
        format.format(day.date),
        formatters.duration(day.screenTimeMs),
        formatters.unlocks(day.unlockCount),
    )
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label: $value" }) {
        Text(label, style = ClarityType.label, color = tone)
        Text(value, style = ClarityType.bodyLarge, color = c.ink)
    }
}

@Composable
private fun StreakRow(label: String, streak: GoalStreak) {
    val c = LocalClarityColors.current
    val current = if (streak.currentDays > 0) {
        pluralStringResource(R.plurals.goals_streak_days, streak.currentDays, streak.currentDays)
    } else {
        stringResource(R.string.report_streak_zero)
    }
    val value = "$current · " + stringResource(R.string.goals_streak_best, streak.bestDays)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$label: $value" }) {
        Text(label, style = ClarityType.label, color = c.inkSecondary)
        Text(value, style = ClarityType.bodyLarge, color = c.ink)
    }
}

private fun weekRangeText(start: LocalDate, end: LocalDate, locale: Locale): String {
    val startFormat = if (start.month == end.month) "EEE d" else "EEE d MMM"
    val from = DateTimeFormatter.ofPattern(startFormat, locale).format(start)
    val to = DateTimeFormatter.ofPattern("EEE d MMM", locale).format(end)
    return "$from – $to"
}
