package com.kritarth.clarity.ui.screens.trends

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.TrendRange
import com.kritarth.clarity.ui.RootUi
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.DayChipUi
import com.kritarth.clarity.ui.components.DayPoint
import com.kritarth.clarity.ui.components.DayStrip
import com.kritarth.clarity.ui.components.InsightsSection
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.TopAppsCard
import com.kritarth.clarity.ui.components.EmptyState
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.Formatters
import com.kritarth.clarity.ui.components.GlassBanner
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.SegmentedControl
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.TrendBars
import com.kritarth.clarity.ui.components.UnlockLine
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TrendsScreen(
    viewModel: TrendsViewModel,
    root: RootUi,
    onOpenUsageSettings: () -> Unit,
    onOpenApps: (epochDay: Long) -> Unit,
    onOpenApp: (packageName: String, epochDay: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val selectedRange by viewModel.range.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val pickedDay by viewModel.selectedDay.collectAsStateWithLifecycle()
    val shownDay = pickedDay ?: ui.endDate
    val dayChips = remember(ui.days, ui.endDate) {
        val last = ui.days.takeLast(7)
        last.mapIndexed { i, p -> DayChipUi(ui.endDate.minusDays((last.size - 1 - i).toLong()), p.hasData) }
    }
    val appsDateLabel = remember(shownDay) { DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()).format(shownDay) }
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val formatters = rememberFormatters()
    val dim = if (root.hasUsageAccess) 1f else 0.6f
    val rangeLabels = listOf(stringResource(R.string.trends_range_7), stringResource(R.string.trends_range_30))
    val isMonth = ui.range == TrendRange.MONTH
    val screenSummary = rememberScreenSummary(ui, formatters)
    val unlockSummary = rememberUnlockSummary(ui)

    LazyColumn(
        modifier = modifier,
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "header", contentType = "header") {
            Text(
                stringResource(R.string.trends_title),
                style = ClarityType.headlineLarge,
                color = c.ink,
                modifier = Modifier.contentWidth().padding(bottom = 4.dp).semantics { heading() },
            )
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
        item(key = "range", contentType = "range") {
            SegmentedControl(
                options = rangeLabels,
                selectedIndex = selectedRange.ordinal,
                onSelect = { index ->
                    val target = TrendRange.entries[index]
                    if (target != selectedRange) {
                        haptics.segment()
                        viewModel.selectRange(target)
                    }
                },
                modifier = Modifier.contentWidth(),
            )
        }

        if (ui.phase == TrendsPhase.Failed) {
            item(key = "error", contentType = "error") {
                ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
            }
        } else {
            item(key = "summary", contentType = "summary") {
                val loading = ui.phase == TrendsPhase.Loading
                val dash = stringResource(R.string.today_empty_value)
                Row(
                    Modifier.contentWidth().height(IntrinsicSize.Min).alpha(dim),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SummaryTile(
                        label = stringResource(R.string.trends_avg_screen_time),
                        value = if (ui.hasData) formatters.duration(ui.averageScreenMs) else dash,
                        loading = loading,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    SummaryTile(
                        label = stringResource(R.string.trends_avg_unlocks),
                        value = if (ui.hasData) ui.averageUnlocks.toString() else dash,
                        loading = loading,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    SummaryTile(
                        label = stringResource(R.string.trends_avg_sleep),
                        value = ui.averageSleepMs?.let { formatters.duration(it) } ?: dash,
                        loading = loading,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            if (!isMonth && dayChips.isNotEmpty()) {
                item(key = "day-strip", contentType = "strip") {
                    DayStrip(
                        days = dayChips,
                        selected = shownDay,
                        onSelect = {
                            if (it != shownDay) {
                                haptics.segment()
                                viewModel.selectDay(it)
                            }
                        },
                        modifier = Modifier.contentWidth(),
                    )
                }
            }
            item(key = "top-apps", contentType = "top-apps") {
                TopAppsCard(
                    list = apps,
                    resolver = viewModel.resolver,
                    formatters = formatters,
                    dateLabel = appsDateLabel,
                    maxRows = 3,
                    onOpenApp = { onOpenApp(it, shownDay.toEpochDay()) },
                    onSeeAll = { onOpenApps(shownDay.toEpochDay()) },
                    onRetry = viewModel::retryApps,
                    modifier = Modifier.contentWidth().alpha(dim),
                )
            }
            item(key = "screen-chart", contentType = "chart") {
                ChartCard(
                    title = stringResource(R.string.trends_screen_time_chart),
                    phase = ui.phase,
                    hasData = ui.hasData,
                    dim = dim,
                ) {
                    TrendBars(ui.days, isMonth, formatters, screenSummary)
                }
            }
            item(key = "unlock-chart", contentType = "chart") {
                ChartCard(
                    title = stringResource(R.string.trends_unlocks_chart),
                    phase = ui.phase,
                    hasData = ui.hasData,
                    dim = dim,
                ) {
                    UnlockLine(ui.days, isMonth, unlockSummary)
                }
            }
            if (insights.phase == LoadPhase.Content && insights.report != null) {
                item(key = "insights", contentType = "insights") {
                    InsightsSection(insights, formatters, showNeedsData = true, modifier = Modifier.contentWidth().alpha(dim))
                }
            }
        }
    }
}

@Composable
private fun rememberScreenSummary(ui: TrendsUi, formatters: Formatters): String {
    if (!ui.hasData || ui.highestScreenIndex !in ui.days.indices) return stringResource(R.string.trends_summary_empty)
    val top = ui.days[ui.highestScreenIndex]
    val base = stringResource(
        R.string.trends_summary_screen,
        formatters.duration(ui.averageScreenMs),
        formatters.duration(top.screenMs),
        top.fullLabel,
    )
    if (ui.range != TrendRange.WEEK) return base
    // Seven days are short enough to read out in full, so every bar is reachable with a screen reader.
    val context = LocalContext.current
    val dash = stringResource(R.string.today_empty_value)
    val perDay = ui.days.joinToString(" ") { day ->
        context.getString(
            R.string.trends_day_item,
            day.fullLabel,
            if (day.hasData) formatters.duration(day.screenMs) else dash,
        ) + "."
    }
    return "$base $perDay"
}

@Composable
private fun rememberUnlockSummary(ui: TrendsUi): String {
    if (!ui.hasData || ui.highestUnlockIndex !in ui.days.indices) return stringResource(R.string.trends_summary_empty)
    val top = ui.days[ui.highestUnlockIndex]
    return stringResource(R.string.trends_summary_unlocks, ui.averageUnlocks, top.unlocks, top.fullLabel)
}

@Composable
private fun ChartCard(
    title: String,
    phase: TrendsPhase,
    hasData: Boolean,
    dim: Float,
    content: @Composable () -> Unit,
) {
    val c = LocalClarityColors.current
    GlassSurface(Modifier.contentWidth().alpha(dim), radius = Dim.radiusL) {
        Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = ClarityType.title, color = c.ink, modifier = Modifier.semantics { heading() })
            Crossfade(
                targetState = when {
                    phase == TrendsPhase.Loading -> 0
                    !hasData -> 1
                    else -> 2
                },
                animationSpec = tween(250, easing = ClarityEasing.Standard),
                label = "chartState",
            ) { state ->
                when (state) {
                    0 -> Row(
                        Modifier.fillMaxWidth().height(200.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        for (i in 0 until 7) {
                            ShimmerBox(Modifier.weight(1f).height((60 + (i * 41) % 120).dp), radius = 6.dp)
                        }
                    }
                    1 -> EmptyState(CIcon.EmptyDay, stringResource(R.string.today_no_data))
                    else -> content()
                }
            }
        }
    }
}

@Composable
private fun SummaryTile(label: String, value: String, loading: Boolean, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    GlassSurface(
        modifier.clearAndSetSemantics { contentDescription = if (loading) label else "$label $value" },
        radius = Dim.radiusM,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (loading) {
                ShimmerBox(Modifier.size(56.dp, 22.dp))
                ShimmerBox(Modifier.size(64.dp, 14.dp))
            } else {
                Text(value, style = ClarityType.title, color = c.ink, maxLines = 1)
                Text(label, style = ClarityType.label, color = c.inkSecondary, maxLines = 2)
            }
        }
    }
}
