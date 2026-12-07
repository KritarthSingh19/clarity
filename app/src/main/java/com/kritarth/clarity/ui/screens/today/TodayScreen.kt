package com.kritarth.clarity.ui.screens.today

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.RootUi
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.EmptyState
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GoalsCard
import com.kritarth.clarity.ui.components.InsightsSection
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.ReportEntryCard
import com.kritarth.clarity.ui.components.TopAppsCard
import com.kritarth.clarity.ui.components.rememberNotificationAccess
import com.kritarth.clarity.ui.components.GlassBanner
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.HeroRing
import com.kritarth.clarity.ui.components.HourChart
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.MiniCapsule
import com.kritarth.clarity.ui.components.RollingText
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.SharedGlassState
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.glassClickable
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    root: RootUi,
    shared: SharedGlassState,
    onOpenUsageSettings: () -> Unit,
    onRetrySync: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenApps: (epochDay: Long) -> Unit,
    onOpenApp: (packageName: String, epochDay: Long) -> Unit,
    onOpenReport: (weekEndEpochDay: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val topApps by viewModel.topApps.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val reportEntry by viewModel.report.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess()
    val c = LocalClarityColors.current
    val formatters = rememberFormatters()
    val haptics = LocalHaptics.current
    val dateText = remember(ui.date) {
        DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()).format(ui.date)
    }
    val reportDateFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()) }
    val interactive = root.hasUsageAccess
    val dim = if (root.hasUsageAccess) 1f else 0.6f
    val phaseSpec = tween<Float>(250, easing = ClarityEasing.Standard)
    val sourceRect = remember { RectHolder() }

    LazyColumn(
        modifier = modifier,
        state = rememberLazyListState(),
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "header", contentType = "header") {
            Column(Modifier.contentWidth().padding(bottom = 4.dp)) {
                Text(
                    stringResource(R.string.today_title),
                    style = ClarityType.headlineLarge,
                    color = c.ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(dateText, style = ClarityType.label, color = c.inkSecondary)
            }
        }

        if (!root.hasUsageAccess || root.syncFailed || root.backfilling) {
            item(key = "banner", contentType = "banner") {
                Box(Modifier.contentWidth()) {
                    when {
                        !root.hasUsageAccess -> GlassBanner(
                            icon = CIcon.Key,
                            text = stringResource(R.string.usage_access_missing_banner),
                            tone = c.warning,
                            actionLabel = stringResource(R.string.usage_access_open_settings),
                            onAction = onOpenUsageSettings,
                        )
                        root.syncFailed -> GlassBanner(
                            icon = CIcon.Error,
                            text = stringResource(R.string.today_sync_failed_banner),
                            tone = c.error,
                            actionLabel = stringResource(R.string.action_retry),
                            onAction = onRetrySync,
                        )
                        else -> BackfillStrip()
                    }
                }
            }
        }

        item(key = "hero", contentType = "hero") {
            Crossfade(
                targetState = ui.phase,
                animationSpec = phaseSpec,
                modifier = Modifier.contentWidth().alpha(dim),
                label = "todayPhase",
            ) { phase ->
                when (phase) {
                    TodayPhase.Loading -> HeroSkeleton()
                    TodayPhase.Failed -> ErrorCard(onRetry = viewModel::retry)
                    TodayPhase.Content -> {
                        val usualLabel = ui.vsUsualPercent
                        val screenText = formatters.duration(ui.screenTimeMs)
                        val percent = (ui.ringFraction * 100f).toInt()
                        val goalLimit = goals.result?.screenTime?.limit
                        val goalTick = if (goalLimit != null && ui.usualMs > 0L) goalLimit.toFloat() / ui.usualMs else null
                        val ringSummary = stringResource(R.string.a11y_ring_summary, screenText, percent)
                        val ringDescription = if (goalLimit != null) {
                            ringSummary + ". " + stringResource(R.string.a11y_ring_goal, formatters.duration(goalLimit))
                        } else {
                            ringSummary
                        }
                        GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusXl) {
                            Column(
                                Modifier.fillMaxWidth().padding(Dim.heroPadding),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                HeroRing(
                                    fraction = ui.ringFraction,
                                    centerText = screenText,
                                    subtitle = stringResource(R.string.today_screen_time),
                                    description = ringDescription,
                                    goalTick = goalTick,
                                )
                                if (usualLabel != null) {
                                    Spacer(Modifier.height(16.dp))
                                    UsualChip(usualLabel)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (goals.result?.hasActiveGoal == true) {
            item(key = "goals", contentType = "goals") {
                GoalsCard(
                    goals = goals,
                    formatters = formatters,
                    notificationsBlocked = !notificationAccess.enabled,
                    onOpen = onOpenGoals,
                    onOpenNotificationSettings = notificationAccess.openSettings,
                    modifier = Modifier.contentWidth().alpha(dim),
                )
            }
        }

        item(key = "stats-1", contentType = "stat-row") {
            Row(
                Modifier.contentWidth().height(IntrinsicSize.Min).alpha(dim),
                horizontalArrangement = Arrangement.spacedBy(Dim.cardGap),
            ) {
                StatTile(
                    icon = CIcon.Unlocks,
                    value = ui.unlockCount.toString(),
                    label = stringResource(R.string.today_unlocks),
                    loading = ui.phase == TodayPhase.Loading,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                StatTile(
                    icon = CIcon.Sessions,
                    value = ui.sessionCount.toString(),
                    label = stringResource(R.string.today_sessions),
                    loading = ui.phase == TodayPhase.Loading,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        item(key = "stats-2", contentType = "stat-row") {
            Row(
                Modifier.contentWidth().height(IntrinsicSize.Min).alpha(dim),
                horizontalArrangement = Arrangement.spacedBy(Dim.cardGap),
            ) {
                StatTile(
                    icon = CIcon.Longest,
                    value = if (ui.longestSessionMs > 0L) formatters.duration(ui.longestSessionMs) else stringResource(R.string.today_empty_value),
                    label = stringResource(R.string.today_longest_session),
                    loading = ui.phase == TodayPhase.Loading,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                StatTile(
                    icon = CIcon.Wake,
                    value = ui.wakeTimeMs?.let { formatters.clock(it) } ?: stringResource(R.string.today_empty_value),
                    label = stringResource(R.string.today_wake_time),
                    loading = ui.phase == TodayPhase.Loading,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }

        item(key = "top-apps", contentType = "top-apps") {
            TopAppsCard(
                list = topApps,
                resolver = viewModel.resolver,
                formatters = formatters,
                dateLabel = dateText,
                maxRows = 5,
                onOpenApp = { onOpenApp(it, ui.date.toEpochDay()) },
                onSeeAll = { onOpenApps(ui.date.toEpochDay()) },
                onRetry = viewModel::retryApps,
                modifier = Modifier.contentWidth().alpha(dim),
                shared = shared,
            )
        }

        val insightsReport = insights.report
        if (insights.phase == LoadPhase.Content && insightsReport != null && insightsReport.isAvailable && insightsReport.insights.isNotEmpty()) {
            item(key = "insights", contentType = "insights") {
                InsightsSection(insights, formatters, showNeedsData = false, modifier = Modifier.contentWidth().alpha(dim))
            }
        }

        item(key = "last-night", contentType = "last-night") {
            val night = ui.lastNight
            val range = night?.let { "${formatters.clock(it.startMs)} – ${formatters.clock(it.endMs)}" }
            val spoken = if (night != null && range != null) {
                stringResource(R.string.sleep_summary, formatters.clock(night.startMs), formatters.clock(night.endMs), formatters.duration(night.durationMs))
            } else {
                stringResource(R.string.sleep_no_data)
            }
            val openLabel = stringResource(R.string.nav_sleep)
            val cardTitle = stringResource(R.string.sleep_last_night)
            GlassSurface(
                Modifier
                    .contentWidth()
                    .alpha(dim)
                    .onGloballyPositioned { sourceRect.rect = it.boundsInRoot() }
                    .glassClickable(enabled = interactive && ui.phase == TodayPhase.Content, role = Role.Button, onClickLabel = openLabel) {
                        val rect = sourceRect.rect
                        if (rect != null) shared.begin(rect)
                        haptics.gestureStart()
                        onOpenSleep()
                    }
                    .semantics(mergeDescendants = true) { contentDescription = "$cardTitle: $spoken" },
                radius = Dim.radiusL,
            ) {
                Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.sleep_last_night), style = ClarityType.title, color = c.ink)
                            if (night != null && range != null) {
                                Text(formatters.duration(night.durationMs), style = ClarityType.headline, color = c.sleep)
                                Text(range, style = ClarityType.body, color = c.inkSecondary)
                            } else {
                                Text(stringResource(R.string.sleep_no_data), style = ClarityType.body, color = c.inkSecondary)
                            }
                        }
                        ClarityIcon(CIcon.Chevron, c.inkTertiary, size = 24.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    MiniCapsule(ui.axisStartMs, ui.axisEndMs, night?.startMs, night?.endMs, barHeightDp = 12)
                }
            }
        }

        item(key = "hourly", contentType = "hourly") {
            GlassSurface(Modifier.contentWidth().alpha(dim), radius = Dim.radiusL) {
                Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.today_hourly_title),
                        style = ClarityType.title,
                        color = c.ink,
                        modifier = Modifier.semantics { heading() },
                    )
                    when {
                        ui.phase == TodayPhase.Loading -> HourSkeleton()
                        !ui.hasData -> EmptyState(CIcon.EmptyDay, stringResource(R.string.today_no_data))
                        else -> HourChart(ui.hourly, formatters, interactive = interactive)
                    }
                }
            }
        }

        val entry = reportEntry
        if (entry != null) {
            item(key = "report-entry", contentType = "report-entry") {
                ReportEntryCard(
                    entry = entry,
                    formatters = formatters,
                    dateFormat = reportDateFormat,
                    onOpen = { rect ->
                        if (rect != null) {
                            shared.begin(rect)
                            haptics.gestureStart()
                        }
                        onOpenReport(entry.weekEnd.toEpochDay())
                    },
                    modifier = Modifier.contentWidth().alpha(dim),
                )
            }
        }
    }
}

private class RectHolder {
    var rect: Rect? = null
}

@Composable
private fun UsualChip(percent: Int) {
    val c = LocalClarityColors.current
    val above = percent >= 0
    val tone = if (above) c.warning else c.good
    val text = if (above) {
        stringResource(R.string.today_vs_usual_above, abs(percent))
    } else {
        stringResource(R.string.today_vs_usual_below, abs(percent))
    }
    Row(
        Modifier
            .heightIn(min = 32.dp)
            .background(tone.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ClarityIcon(if (above) CIcon.TrendUp else CIcon.TrendDown, tone, size = 16.dp)
        Text(text, style = ClarityType.label, color = tone)
    }
}

@Composable
private fun StatTile(
    icon: CIcon,
    value: String,
    label: String,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    GlassSurface(
        modifier.clearAndSetSemantics { contentDescription = if (loading) label else "$label $value" },
        radius = Dim.radiusM,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.size(40.dp).background(c.accentVivid.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ClarityIcon(icon, c.accent, size = 22.dp)
            }
            Spacer(Modifier.height(12.dp))
            Column {
                if (loading) {
                    ShimmerBox(Modifier.size(72.dp, 28.dp))
                    Spacer(Modifier.height(6.dp))
                    ShimmerBox(Modifier.size(56.dp, 14.dp))
                } else {
                    RollingText(value, ClarityType.statValue, c.ink, textAlign = TextAlign.Start)
                    Text(label, style = ClarityType.label, color = c.inkSecondary, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun HeroSkeleton() {
    val c = LocalClarityColors.current
    GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusXl) {
        Box(Modifier.fillMaxWidth().padding(Dim.heroPadding), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(Dim.ringDiameter)
                    .drawWithCache {
                        val stroke = Dim.ringStroke.toPx()
                        val style = Stroke(stroke)
                        val track = c.ink.copy(alpha = 0.14f)
                        onDrawBehind {
                            drawArc(
                                track, 0f, 360f, false,
                                Offset(stroke / 2f, stroke / 2f),
                                Size(size.width - stroke, size.height - stroke),
                                style = style,
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                ShimmerBox(Modifier.size(96.dp, 40.dp))
            }
        }
    }
}

@Composable
private fun HourSkeleton() {
    Row(
        Modifier.fillMaxWidth().height(154.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (i in 0 until 24) {
            ShimmerBox(Modifier.weight(1f).height((24 + (i * 37) % 70).dp), radius = 4.dp)
        }
    }
}

@Composable
private fun BackfillStrip() {
    val c = LocalClarityColors.current
    GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusS) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = c.accentVivid,
                trackColor = Color.Transparent,
            )
            Text(stringResource(R.string.backfill_in_progress), style = ClarityType.label, color = c.inkSecondary)
        }
    }
}
