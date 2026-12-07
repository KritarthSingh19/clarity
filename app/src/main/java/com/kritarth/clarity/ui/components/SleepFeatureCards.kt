package com.kritarth.clarity.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.AfterBedtimeUsage
import com.kritarth.clarity.domain.model.SleepConsistency
import com.kritarth.clarity.domain.model.SleepInsights
import com.kritarth.clarity.domain.model.SleepRegularityPoint
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.WellbeingSettings
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

// ---------------------------------------------------------------------------------------------
// Models
// ---------------------------------------------------------------------------------------------

@Immutable
data class AfterBedtimeUi(
    val phase: LoadPhase,
    /** Bedtime wind-down is switched on. Off shows the one-line explanation instead of numbers. */
    val enabled: Boolean,
    /** The night shown in the Sleep hero (null when there is no data for it). */
    val selected: AfterBedtimeUsage?,
    /** Nights ending in the last 7 days, oldest first; nights without data are omitted. */
    val recent: List<AfterBedtimeUsage>,
) {
    companion object {
        val Loading = AfterBedtimeUi(LoadPhase.Loading, false, null, emptyList())
    }
}

@Immutable
data class SleepInsightsUi(
    val phase: LoadPhase,
    val insights: SleepInsights,
    val targetMs: Long,
    val endDate: LocalDate,
) {
    companion object {
        fun loading(today: LocalDate) =
            SleepInsightsUi(LoadPhase.Loading, SleepInsights.EMPTY, WellbeingSettings.DEFAULT_SLEEP_TARGET_MS, today)
    }
}

// ---------------------------------------------------------------------------------------------
// After bedtime
// ---------------------------------------------------------------------------------------------

@Composable
fun AfterBedtimeCard(
    ui: AfterBedtimeUi,
    formatters: Formatters,
    dateFormat: DateTimeFormatter,
    onTurnOn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    val shown = ui.recent.firstOrNull { it.nightEndingOn == picked } ?: ui.selected ?: ui.recent.lastOrNull()
    GlassSurface(modifier, radius = Dim.radiusL) {
        Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClarityIcon(CIcon.AfterBedtime, c.sleep, size = 20.dp)
                Text(
                    stringResource(R.string.wind_down_after_title),
                    style = ClarityType.title,
                    color = c.ink,
                    modifier = Modifier.semantics { heading() },
                )
            }
            when {
                !ui.enabled -> {
                    Text(stringResource(R.string.wind_down_after_off), style = ClarityType.body, color = c.inkSecondary)
                    LinkButton(stringResource(R.string.wind_down_turn_on), onTurnOn)
                }
                ui.phase == LoadPhase.Loading -> Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    ShimmerBox(Modifier.size(96.dp, 48.dp))
                    ShimmerBox(Modifier.size(96.dp, 48.dp))
                }
                shown == null -> EmptyState(CIcon.Sleep, stringResource(R.string.wind_down_after_empty))
                else -> {
                    val minutes = (shown.screenMs / 60_000L).toInt()
                    val bedtimeClock = formatters.clock(shown.bedtimeMs)
                    val summary = if (shown.hasUsage) {
                        stringResource(
                            R.string.wind_down_after_summary,
                            stringResource(R.string.wind_down_after_minutes, minutes),
                            formatters.unlocks(shown.unlockCount),
                            bedtimeClock,
                        )
                    } else {
                        stringResource(R.string.wind_down_after_none, bedtimeClock)
                    }
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = summary },
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                    ) {
                        Figure(formatters.duration(shown.screenMs), stringResource(R.string.today_screen_time))
                        Figure(shown.unlockCount.toString(), stringResource(R.string.today_unlocks))
                    }
                    Text(summary, style = ClarityType.label, color = c.inkSecondary)
                    Text(stringResource(R.string.wind_down_after_note), style = ClarityType.label, color = c.inkTertiary)
                    if (ui.recent.size > 1) {
                        Text(
                            stringResource(R.string.wind_down_recent_title),
                            style = ClarityType.label,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(top = 4.dp).semantics { heading() },
                        )
                        val rows = remember(ui.recent) { ui.recent.sortedByDescending { it.nightEndingOn }.take(7) }
                        val maxMs = remember(rows) { rows.maxOfOrNull { it.screenMs } ?: 0L }
                        rows.forEach { night ->
                            androidx.compose.runtime.key(night.nightEndingOn) {
                                RecentNightRow(
                                    night = night,
                                    selected = night.nightEndingOn == shown.nightEndingOn,
                                    maxMs = maxMs,
                                    formatters = formatters,
                                    label = dateFormat.format(night.nightEndingOn),
                                    onClick = { picked = night.nightEndingOn },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Figure(value: String, label: String) {
    val c = LocalClarityColors.current
    Column {
        RollingText(value, ClarityType.statValue, c.ink)
        Text(label, style = ClarityType.label, color = c.inkSecondary)
    }
}

@Composable
private fun RecentNightRow(
    night: AfterBedtimeUsage,
    selected: Boolean,
    maxMs: Long,
    formatters: Formatters,
    label: String,
    onClick: () -> Unit,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val grow = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (grow.value < 1f) grow.animateTo(1f, motion.appBarGrow) }
    val none = stringResource(R.string.wind_down_none_short)
    val value = if (night.hasUsage) {
        stringResource(R.string.wind_down_night_row, label, formatters.duration(night.screenMs), formatters.unlocks(night.unlockCount))
    } else {
        stringResource(R.string.wind_down_night_row, label, none, none)
    }
    val fraction = if (maxMs > 0L) night.screenMs.toFloat() / maxMs else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = value }
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            value,
            style = ClarityType.label,
            color = if (selected) c.accent else c.ink,
            maxLines = 2,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .drawWithCache {
                    val track = c.ink.copy(alpha = 0.08f)
                    val corner = CornerRadius(size.height / 2f)
                    onDrawBehind {
                        drawRoundRect(track, cornerRadius = corner)
                        val w = size.width * fraction.coerceIn(0f, 1f) * grow.value
                        if (w > 0f) drawRoundRect(c.sleep, size = Size(w, size.height), cornerRadius = corner)
                    }
                },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Consistency gauge
// ---------------------------------------------------------------------------------------------

/** 96 dp gauge, 270 degree sweep, 10 dp stroke. [score] null draws only the track. */
@Composable
fun ConsistencyGauge(score: Int?, levelText: String, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(score) { sweep.animateTo((score ?: 0) / 100f, motion.consistencyGauge) }
    val color = when {
        score == null -> c.inkTertiary
        score >= SleepConsistency.REGULAR_MIN_SCORE -> c.good
        score >= SleepConsistency.FAIRLY_REGULAR_MIN_SCORE -> c.accent
        else -> c.warning
    }
    Box(
        modifier
            .size(96.dp)
            .drawWithCache {
                val stroke = 10.dp.toPx()
                val style = Stroke(stroke, cap = StrokeCap.Round)
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                val track = c.ink.copy(alpha = 0.14f)
                onDrawBehind {
                    drawArc(track, 135f, 270f, false, topLeft, arcSize, style = style)
                    val v = sweep.value
                    if (score != null && v > 0.002f) drawArc(color, 135f, 270f * v.coerceIn(0f, 1f), false, topLeft, arcSize, style = style)
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = if (score != null) "$score, $levelText" else levelText
            },
        contentAlignment = Alignment.Center,
    ) {
        if (score != null) {
            Text(
                stringResource(R.string.sleep_consistency_score, score),
                style = ClarityType.title,
                color = c.ink,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sleep insights section
// ---------------------------------------------------------------------------------------------

@Composable
fun SleepInsightsSection(
    ui: SleepInsightsUi,
    formatters: Formatters,
    onTargetChange: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    var rangeIndex by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dim.cardGap)) {
        SectionHeader(CIcon.Consistency, stringResource(R.string.sleep_insights_title))
        when (ui.phase) {
            LoadPhase.Failed -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.error_generic), style = ClarityType.body, color = c.inkSecondary, modifier = Modifier.weight(1f))
                LinkButton(stringResource(R.string.action_retry), onRetry)
            }
            LoadPhase.Loading -> GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusL) {
                Row(
                    Modifier.fillMaxWidth().padding(Dim.cardPadding),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBox(Modifier.size(96.dp), radius = 48.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShimmerBox(Modifier.size(160.dp, 16.dp))
                        ShimmerBox(Modifier.size(120.dp, 16.dp))
                    }
                }
            }
            LoadPhase.Content -> {
                val insights = ui.insights
                val rangeLabels = listOf(stringResource(R.string.sleep_consistency_7), stringResource(R.string.sleep_consistency_30))
                val consistency = if (rangeIndex == 0) insights.consistency7 else insights.consistency30
                val days = if (rangeIndex == 0) 7 else 30

                // 1. Consistency
                GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.sleep_consistency_title),
                            style = ClarityType.title,
                            color = c.ink,
                            modifier = Modifier.semantics { heading() },
                        )
                        SegmentedControl(
                            options = rangeLabels,
                            selectedIndex = rangeIndex,
                            onSelect = {
                                if (it != rangeIndex) {
                                    haptics.segment()
                                    rangeIndex = it
                                }
                            },
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            val levelText = when (consistency?.level) {
                                SleepConsistency.Level.REGULAR -> stringResource(R.string.sleep_consistency_regular)
                                SleepConsistency.Level.FAIRLY_REGULAR -> stringResource(R.string.sleep_consistency_fairly)
                                SleepConsistency.Level.IRREGULAR -> stringResource(R.string.sleep_consistency_irregular)
                                null -> stringResource(R.string.sleep_consistency_title)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ConsistencyGauge(consistency?.score, levelText)
                                if (consistency != null) {
                                    Text(levelText, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
                                }
                            }
                            Text(
                                if (consistency != null) {
                                    stringResource(
                                        R.string.sleep_consistency_explain,
                                        consistency.bedtimeVariationMinutes,
                                        consistency.wakeVariationMinutes,
                                        consistency.nights,
                                    )
                                } else {
                                    stringResource(R.string.sleep_consistency_need_more, SleepConsistency.MIN_NIGHTS)
                                },
                                style = ClarityType.body,
                                color = c.ink,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 2. Sleep debt
                GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClarityIcon(CIcon.SleepDebt, c.sleep, size = 20.dp)
                            Text(
                                stringResource(R.string.sleep_debt_title),
                                style = ClarityType.title,
                                color = c.ink,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        val debt = insights.debt
                        if (debt == null) {
                            Text(stringResource(R.string.sleep_insights_empty), style = ClarityType.body, color = c.inkSecondary)
                        } else {
                            val figure = if (debt.debtMs > 0L) formatters.duration(debt.debtMs) else stringResource(R.string.sleep_debt_none)
                            RollingText(figure, ClarityType.display, c.ink)
                            val sentence = when {
                                debt.debtMs > 0L -> stringResource(R.string.sleep_debt_behind, formatters.duration(debt.debtMs))
                                debt.surplusMs > 0L -> stringResource(R.string.sleep_debt_ahead, formatters.duration(debt.surplusMs))
                                else -> stringResource(R.string.sleep_debt_even)
                            }
                            Text(
                                sentence,
                                style = ClarityType.body,
                                color = if (debt.debtMs == 0L && debt.surplusMs > 0L) c.good else c.ink,
                            )
                            Text(
                                stringResource(
                                    R.string.sleep_debt_explain,
                                    formatters.duration(debt.sleptMs),
                                    debt.nights,
                                    formatters.duration(debt.targetMs * debt.nights),
                                ),
                                style = ClarityType.label,
                                color = c.inkSecondary,
                            )
                        }
                        Text(
                            stringResource(R.string.sleep_target_title),
                            style = ClarityType.label,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        val target = ui.targetMs
                        val step = WellbeingSettings.SLEEP_TARGET_STEP_MS
                        val targetText = formatters.duration(target)
                        ValueStepper(
                            valueText = stringResource(R.string.sleep_target_value, targetText),
                            minusDescription = stringResource(R.string.sleep_target_decrease, targetText),
                            plusDescription = stringResource(R.string.sleep_target_increase, targetText),
                            canMinus = target - step >= WellbeingSettings.MIN_SLEEP_TARGET_MS,
                            canPlus = target + step <= WellbeingSettings.MAX_SLEEP_TARGET_MS,
                            onMinus = {
                                if (target - step >= WellbeingSettings.MIN_SLEEP_TARGET_MS) {
                                    haptics.scrub()
                                    onTargetChange(target - step)
                                }
                            },
                            onPlus = {
                                if (target + step <= WellbeingSettings.MAX_SLEEP_TARGET_MS) {
                                    haptics.scrub()
                                    onTargetChange(target + step)
                                }
                            },
                            valueStyle = ClarityType.title,
                        )
                    }
                }

                // 3. Regularity chart
                GlassSurface(Modifier.fillMaxWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.sleep_regularity_title),
                            style = ClarityType.title,
                            color = c.ink,
                            modifier = Modifier.semantics { heading() },
                        )
                        RegularityChart(
                            points = insights.regularity,
                            endDate = ui.endDate,
                            days = days,
                            formatters = formatters,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Regularity chart
// ---------------------------------------------------------------------------------------------

private const val BED_AXIS_MIN = 720f // 18:00 to 06:00 as minutes after 18:00
private const val WAKE_AXIS_START = 240f // 04:00
private const val WAKE_AXIS_SPAN = 600f // 04:00 to 14:00

/**
 * Two lanes on one Canvas: bedtime (18:00 to 06:00) and wake time (04:00 to 14:00) per night for the last [days]
 * days. Bedtime = filled circle, wake = diamond (so colour is never the only cue), corrected nights get a ring.
 * A median band (+-30 min) sits behind each lane. Touch/drag scrubs a night; the tooltip is printed above.
 */
@Composable
fun RegularityChart(
    points: List<SleepRegularityPoint>,
    endDate: LocalDate,
    days: Int,
    formatters: Formatters,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val locale = remember { Locale.getDefault() }
    val startDate = remember(endDate, days) { endDate.minusDays(days - 1L) }
    val visible = remember(points, startDate, endDate) {
        points.filter { !it.nightEndingOn.isBefore(startDate) && !it.nightEndingOn.isAfter(endDate) }
            .sortedBy { it.nightEndingOn }
    }
    val slots = remember(visible, startDate) { IntArray(visible.size) { (visible[it].nightEndingOn.toEpochDay() - startDate.toEpochDay()).toInt() } }
    val xLabels = remember(startDate, days) {
        val dayFormat = DateTimeFormatter.ofPattern("d MMM", locale)
        List(days) { i ->
            val date = startDate.plusDays(i.toLong())
            when {
                days <= 7 -> date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                (days - 1 - i) % 7 == 0 -> dayFormat.format(date)
                else -> ""
            }
        }
    }
    val tooltipFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    val tooltips = remember(visible) {
        visible.map {
            context.getString(
                R.string.sleep_regularity_tooltip,
                tooltipFormat.format(it.nightEndingOn),
                formatters.minuteOfDay(it.bedtimeMinuteOfDay),
                formatters.minuteOfDay(it.wakeMinuteOfDay),
            )
        }
    }
    val reveal = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(visible, days) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, motion.regularityReveal)
    }
    var selectedSlot by remember(days, visible) { mutableIntStateOf(-1) }
    val selectedPoint = visible.indices.firstOrNull { slots[it] == selectedSlot } ?: -1
    val hint = stringResource(R.string.trends_hint)
    val caption = if (selectedPoint >= 0) tooltips[selectedPoint] else hint
    val summary = if (visible.isEmpty()) {
        stringResource(R.string.sleep_regularity_empty)
    } else {
        val earliest = visible.minOf { it.bedtimeOffsetFrom18h }
        val latest = visible.maxOf { it.bedtimeOffsetFrom18h }
        val minuteOf = { offset: Int -> (offset + SleepRegularityPoint.CHART_ORIGIN_MINUTE) % SleepRegularityPoint.MINUTES_PER_DAY }
        stringResource(R.string.sleep_regularity_summary, visible.size, formatters.minuteOfDay(minuteOf(earliest)), formatters.minuteOfDay(minuteOf(latest)))
    }
    val bedTitle = stringResource(R.string.sleep_regularity_legend_bed)
    val wakeTitle = stringResource(R.string.sleep_regularity_legend_wake)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendMark(circle = true, label = bedTitle)
            LegendMark(circle = false, label = wakeTitle)
            Text(stringResource(R.string.sleep_regularity_legend_corrected), style = ClarityType.label, color = c.inkSecondary)
        }
        Text(caption, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .semantics {
                    contentDescription = summary
                    customActions = tooltips.map { text -> CustomAccessibilityAction(text) { true } }
                }
                .scrubGestures(days, { selectedSlot }) { index ->
                    if (index != selectedSlot) {
                        selectedSlot = index
                        if (index >= 0) haptics.scrub()
                    }
                }
                .drawWithCache {
                    val laneH = 84.dp.toPx()
                    val lane2Top = laneH + 16.dp.toPx()
                    val tickBed = listOf(0, 240, 480, 720) // minutes after 18:00: 18:00, 22:00, 02:00, 06:00
                    val tickWake = listOf(240, 480, 720) // minutes of day: 04:00, 08:00, 12:00
                    val bedLabels = tickBed.map {
                        measurer.measure(formatters.minuteOfDay((it + SleepRegularityPoint.CHART_ORIGIN_MINUTE) % 1440), ClarityType.label)
                    }
                    val wakeLabels = tickWake.map { measurer.measure(formatters.minuteOfDay(it), ClarityType.label) }
                    val gutter = max(bedLabels.maxOf { it.size.width }, wakeLabels.maxOf { it.size.width }) + 8.dp.toPx()
                    val plotW = size.width - gutter
                    val step = plotW / days
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val hair = 1.dp.toPx()
                    val laneTitleBed = measurer.measure(bedTitle, ClarityType.label)
                    val laneTitleWake = measurer.measure(wakeTitle, ClarityType.label)
                    val labelLayouts = xLabels.map { if (it.isEmpty()) null else measurer.measure(it, ClarityType.label) }
                    val bedY = FloatArray(visible.size) { laneH * (visible[it].bedtimeOffsetFrom18h.toFloat().coerceIn(0f, BED_AXIS_MIN) / BED_AXIS_MIN) }
                    val wakeY = FloatArray(visible.size) {
                        lane2Top + laneH * ((visible[it].wakeMinuteOfDay - WAKE_AXIS_START).coerceIn(0f, WAKE_AXIS_SPAN) / WAKE_AXIS_SPAN)
                    }
                    val xs = FloatArray(visible.size) { gutter + (slots[it] + 0.5f) * step }
                    val bedMedian = median(visible.map { it.bedtimeOffsetFrom18h.toFloat() })
                    val wakeMedian = median(visible.map { it.wakeMinuteOfDay.toFloat() })
                    val bandHalf = 30f
                    val ringStroke = Stroke(1.5.dp.toPx())
                    val lineStroke = 2.dp.toPx()
                    onDrawBehind {
                        // Grid and axis labels
                        for ((i, t) in tickBed.withIndex()) {
                            val y = laneH * t / BED_AXIS_MIN
                            drawLine(c.chartGrid, Offset(gutter, y), Offset(size.width, y), hair, pathEffect = dash)
                            val l = bedLabels[i]
                            drawText(l, color = c.inkTertiary, topLeft = Offset(gutter - 8.dp.toPx() - l.size.width, (y - l.size.height / 2f).coerceIn(0f, laneH - l.size.height)))
                        }
                        for ((i, t) in tickWake.withIndex()) {
                            val y = lane2Top + laneH * (t - WAKE_AXIS_START) / WAKE_AXIS_SPAN
                            drawLine(c.chartGrid, Offset(gutter, y), Offset(size.width, y), hair, pathEffect = dash)
                            val l = wakeLabels[i]
                            drawText(l, color = c.inkTertiary, topLeft = Offset(gutter - 8.dp.toPx() - l.size.width, (y - l.size.height / 2f).coerceIn(lane2Top, lane2Top + laneH - l.size.height)))
                        }
                        drawText(laneTitleBed, color = c.inkSecondary, topLeft = Offset(gutter + 4.dp.toPx(), 0f))
                        drawText(laneTitleWake, color = c.inkSecondary, topLeft = Offset(gutter + 4.dp.toPx(), lane2Top))
                        // Median bands
                        if (visible.isNotEmpty()) {
                            val bandBedTop = laneH * ((bedMedian - bandHalf).coerceIn(0f, BED_AXIS_MIN) / BED_AXIS_MIN)
                            val bandBedBottom = laneH * ((bedMedian + bandHalf).coerceIn(0f, BED_AXIS_MIN) / BED_AXIS_MIN)
                            drawRect(c.accentVivid.copy(alpha = 0.10f), Offset(gutter, bandBedTop), Size(plotW, max(bandBedBottom - bandBedTop, 2.dp.toPx())))
                            val bandWakeTop = lane2Top + laneH * ((wakeMedian - bandHalf - WAKE_AXIS_START).coerceIn(0f, WAKE_AXIS_SPAN) / WAKE_AXIS_SPAN)
                            val bandWakeBottom = lane2Top + laneH * ((wakeMedian + bandHalf - WAKE_AXIS_START).coerceIn(0f, WAKE_AXIS_SPAN) / WAKE_AXIS_SPAN)
                            drawRect(c.accentVivid.copy(alpha = 0.10f), Offset(gutter, bandWakeTop), Size(plotW, max(bandWakeBottom - bandWakeTop, 2.dp.toPx())))
                        }
                        // X labels under the second lane
                        val labelTop = lane2Top + laneH + 6.dp.toPx()
                        for ((i, l) in labelLayouts.withIndex()) {
                            if (l == null) continue
                            val cx = gutter + (i + 0.5f) * step
                            drawText(l, color = c.inkTertiary, topLeft = Offset((cx - l.size.width / 2f).coerceIn(gutter, size.width - l.size.width), labelTop))
                        }
                        val sel = selectedPoint
                        if (sel >= 0) drawLine(c.chartAverage, Offset(xs[sel], 0f), Offset(xs[sel], lane2Top + laneH), hair)
                        clipRect(right = gutter + plotW * reveal.value) {
                            // Polylines between consecutive nights only (missing nights leave a gap)
                            for (i in 1 until visible.size) {
                                if (slots[i] - slots[i - 1] != 1) continue
                                drawLine(c.sleep.copy(alpha = 0.5f), Offset(xs[i - 1], bedY[i - 1]), Offset(xs[i], bedY[i]), lineStroke, StrokeCap.Round)
                                drawLine(c.accentSecondary.copy(alpha = 0.5f), Offset(xs[i - 1], wakeY[i - 1]), Offset(xs[i], wakeY[i]), lineStroke, StrokeCap.Round)
                            }
                            for (i in visible.indices) {
                                val dim = if (sel >= 0 && sel != i) 0.45f else 1f
                                drawCircle(c.sleep.copy(alpha = dim), 3.dp.toPx(), Offset(xs[i], bedY[i]))
                                val center = Offset(xs[i], wakeY[i])
                                val d = 7.dp.toPx() / 1.4142f
                                rotate(45f, center) {
                                    drawRect(c.accentSecondary.copy(alpha = dim), Offset(center.x - d / 2f, center.y - d / 2f), Size(d, d))
                                }
                                if (visible[i].source == SleepSource.USER) {
                                    drawCircle(c.sleep.copy(alpha = 0.7f * dim), 6.dp.toPx(), Offset(xs[i], bedY[i]), style = ringStroke)
                                    drawCircle(c.accentSecondary.copy(alpha = 0.7f * dim), 6.dp.toPx(), center, style = ringStroke)
                                }
                            }
                        }
                        if (visible.isEmpty()) {
                            // Missing nights are shown as ghost dots on each lane baseline.
                            for (i in 0 until days) {
                                val cx = gutter + (i + 0.5f) * step
                                drawCircle(c.ink.copy(alpha = 0.18f), 1.dp.toPx(), Offset(cx, laneH))
                                drawCircle(c.ink.copy(alpha = 0.18f), 1.dp.toPx(), Offset(cx, lane2Top + laneH))
                            }
                        }
                    }
                },
        )
        if (visible.isEmpty()) {
            Text(stringResource(R.string.sleep_regularity_empty), style = ClarityType.label, color = c.inkSecondary)
        }
    }
}

@Composable
private fun LegendMark(circle: Boolean, label: String) {
    val c = LocalClarityColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (circle) {
            Box(Modifier.size(8.dp).background(c.sleep, CircleShape))
        } else {
            Box(Modifier.size(7.dp).graphicsLayer { rotationZ = 45f }.background(c.accentSecondary))
        }
        Text(label, style = ClarityType.label, color = c.inkSecondary)
    }
}

private fun median(values: List<Float>): Float {
    if (values.isEmpty()) return 0f
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
}

