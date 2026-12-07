package com.kritarth.clarity.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.theme.ClarityColors
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// ---------------------------------------------------------------------------------------------
// UI models (immutable, so composables using them can skip recomposition)
// ---------------------------------------------------------------------------------------------

@Immutable
class HourlyUi(
    /** Screen-on milliseconds for hours 0..23. */
    val screenMs: List<Long>,
    /** Unlocks for hours 0..23. */
    val unlocks: List<Int>,
    /** Hours after this one have not happened yet (23 for past days). */
    val currentHour: Int,
)

@Immutable
data class DayPoint(
    val screenMs: Long,
    val unlocks: Int,
    val hasData: Boolean,
    val complete: Boolean,
    val isToday: Boolean,
    /** Short x-axis label; empty for days that get no label. */
    val axisLabel: String,
    /** Spoken/tooltip label such as "Thu 27 Nov". */
    val fullLabel: String,
)

@Immutable
data class TimeSpan(val startMs: Long, val endMs: Long)

// ---------------------------------------------------------------------------------------------
// Hero ring
// ---------------------------------------------------------------------------------------------

/**
 * Hero ring: [fraction] 0..2 (second lap drawn in the overlap colours). The sweep is a single Animatable
 * read only in the draw lambda, so value updates spring without recomposition or layout.
 */
@Composable
fun HeroRing(
    fraction: Float,
    centerText: String,
    subtitle: String,
    description: String,
    modifier: Modifier = Modifier,
    /** Where the screen-time goal falls on the ring (0..2, 1 = a full lap); null when no goal is set. Decorative. */
    goalTick: Float? = null,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val sweep = remember { Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(fraction) {
        sweep.animateTo(fraction.coerceIn(0f, 2f), if (first) motion.ringFirst else motion.ringUpdate)
        first = false
    }
    Box(
        modifier
            .size(Dim.ringDiameter)
            .semantics { contentDescription = description }
            .drawWithCache {
                val stroke = Dim.ringStroke.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                val style = Stroke(width = stroke, cap = StrokeCap.Round)
                val center = Offset(size.width / 2f, size.height / 2f)
                val track = c.ink.copy(alpha = 0.14f)
                val ringBrush = Brush.sweepGradient(listOf(c.ringStart, c.ringEnd), center)
                val overlapBrush = Brush.sweepGradient(listOf(c.ringOverlapStart, c.ringOverlapEnd), center)
                val tickRadius = (size.width - stroke) / 2f
                val tickOverhang = stroke / 2f + 2.dp.toPx()
                val tickWidth = 4.dp.toPx()
                val tickAngle = goalTick?.let { (it.coerceIn(0f, 2f) % 1f).let { f -> if (f == 0f) 1f else f } * 360f }
                onDrawBehind {
                    drawArc(track, 0f, 360f, false, topLeft, arcSize, style = style)
                    val v = sweep.value
                    rotate(-90f, center) {
                        if (v > 0.002f) {
                            drawArc(ringBrush, 0f, min(v, 1f) * 360f, false, topLeft, arcSize, style = style)
                        }
                        if (v > 1.002f) {
                            drawArc(overlapBrush, 0f, (min(v, 2f) - 1f) * 360f, false, topLeft, arcSize, style = style)
                        }
                        if (tickAngle != null) {
                            rotate(tickAngle, center) {
                                drawLine(
                                    c.ink.copy(alpha = 0.85f),
                                    Offset(center.x + tickRadius - tickOverhang, center.y),
                                    Offset(center.x + tickRadius + tickOverhang, center.y),
                                    tickWidth,
                                )
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RollingText(
                text = centerText,
                style = ClarityType.displayHero,
                color = c.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 168.dp),
            )
            Text(subtitle, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Hourly timeline (Today)
// ---------------------------------------------------------------------------------------------

@Composable
fun HourChart(
    data: HourlyUi,
    formatters: Formatters,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val measurer = rememberTextMeasurer()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, motion.barGrow) }
    var selected by remember { mutableIntStateOf(-1) }

    val busiest = remember(data) {
        var best = -1
        var bestMs = 0L
        for (i in 0 until 24) {
            if (data.screenMs[i] > bestMs) {
                bestMs = data.screenMs[i]
                best = i
            }
        }
        best
    }
    val summary = if (busiest < 0) {
        stringResource(R.string.today_hour_summary_empty)
    } else {
        stringResource(
            R.string.today_hour_summary,
            hourLabel(busiest),
            formatters.duration(data.screenMs[busiest]),
        )
    }
    val caption = if (selected in 0..23) {
        stringResource(
            R.string.today_hour_tooltip,
            hourLabel(selected),
            formatters.duration(data.screenMs[selected]),
            formatters.unlocks(data.unlocks[selected]),
        )
    } else {
        stringResource(R.string.today_hour_hint)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(154.dp)
                .semantics { contentDescription = summary }
                .then(
                    if (interactive) {
                        Modifier.scrubGestures(24, { selected }) { index ->
                            if (index != selected) {
                                selected = index
                                if (index >= 0) haptics.scrub()
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .drawWithCache {
                    val gap = 3.dp.toPx()
                    val band = 14.dp.toPx()
                    val plotH = 120.dp.toPx()
                    val minBar = 2.dp.toPx()
                    val barW = (size.width - gap * 23f) / 24f
                    val corner = CornerRadius(min(4.dp.toPx(), barW / 2f))
                    val dotR = 1.5.dp.toPx()
                    val labels = intArrayOf(0, 6, 12, 18).map { h ->
                        h to measurer.measure(hourLabelShort(h), ClarityType.label)
                    }
                    val labelTop = band + plotH + 4.dp.toPx()
                    onDrawBehind {
                        val progress = grow.value
                        val sel = selected
                        for (i in 0 until 24) {
                            if (i > data.currentHour) continue
                            val x = i * (barW + gap)
                            val dim = if (sel >= 0 && sel != i) 0.45f else 1f
                            val ms = data.screenMs[i]
                            val unlocks = data.unlocks[i]
                            if (ms <= 0L) {
                                drawCircle(
                                    c.ink.copy(alpha = 0.15f * dim),
                                    radius = 1.dp.toPx(),
                                    center = Offset(x + barW / 2f, band + plotH - 1.dp.toPx()),
                                )
                            } else {
                                val frac = (ms / 3_600_000f).coerceIn(0f, 1f)
                                val h = max(frac * plotH * progress, minBar)
                                drawRoundRect(
                                    color = heat(c, frac),
                                    topLeft = Offset(x, band + plotH - h),
                                    size = Size(barW, h),
                                    cornerRadius = corner,
                                    alpha = dim,
                                )
                            }
                            val dots = min(unlocks, 3)
                            for (d in 0 until dots) {
                                drawCircle(
                                    c.accentSecondary.copy(alpha = dim),
                                    radius = dotR,
                                    center = Offset(x + barW / 2f + (d - (dots - 1) / 2f) * 4.dp.toPx(), band / 2f),
                                )
                            }
                        }
                        for ((h, layout) in labels) {
                            val cx = h * (barW + gap) + barW / 2f
                            val lx = (cx - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                            drawText(layout, color = c.inkTertiary, topLeft = Offset(lx, labelTop))
                        }
                    }
                },
        )
    }
}

private fun heat(c: ClarityColors, frac: Float): Color = when {
    frac < 0.25f -> c.heat0
    frac < 0.50f -> c.heat1
    frac < 0.75f -> c.heat2
    else -> c.heat3
}

private fun hourLabel(h: Int): String = "%02d:00".format(h)

private fun hourLabelShort(h: Int): String = "%02d".format(h)

// ---------------------------------------------------------------------------------------------
// Trends: bar chart and unlocks line
// ---------------------------------------------------------------------------------------------

private fun niceHours(maxMs: Long): Int {
    var hours = ceil(maxMs / 3_600_000.0).toInt().coerceAtLeast(1)
    if (hours % 2 == 1) hours += 1
    return hours
}

private fun niceCount(max: Int): Int {
    if (max <= 5) return 6
    val pow = 10.0.pow(floor(log10(max.toDouble())))
    for (m in doubleArrayOf(1.0, 2.0, 5.0, 10.0)) {
        val candidate = (m * pow).toInt()
        if (candidate >= max) return if (candidate % 2 == 0) candidate else candidate + 1
    }
    return (10 * pow).toInt()
}

@Composable
fun TrendBars(
    days: List<DayPoint>,
    isMonth: Boolean,
    formatters: Formatters,
    summary: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val measurer = rememberTextMeasurer()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(days.size) {
        grow.snapTo(0f)
        grow.animateTo(1f, motion.barGrow)
    }
    var selected by remember(days.size) { mutableIntStateOf(-1) }
    val niceMax = remember(days) { niceHours(days.maxOfOrNull { it.screenMs } ?: 0L) }
    val axisFormat = stringResource(R.string.axis_hours)
    val caption = if (selected in days.indices) {
        stringResource(
            R.string.trends_tooltip,
            days[selected].fullLabel,
            if (days[selected].hasData) formatters.duration(days[selected].screenMs) else stringResource(R.string.today_empty_value),
        )
    } else {
        stringResource(R.string.trends_hint)
    }
    val average = remember(days) {
        val withData = days.filter { it.hasData }
        if (withData.isEmpty()) 0L else withData.sumOf { it.screenMs } / withData.size
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(224.dp)
                .semantics { contentDescription = summary }
                .scrubGestures(days.size, { selected }) { index ->
                    if (index != selected) {
                        selected = index
                        if (index >= 0) haptics.scrub()
                    }
                }
                .drawWithCache {
                    val plotH = 200.dp.toPx()
                    val yLabels = listOf(niceMax, niceMax / 2, 0).map {
                        measurer.measure(axisFormat.format(it), ClarityType.label)
                    }
                    val gutter = (yLabels.maxOf { it.size.width } + 8.dp.toPx())
                    val plotW = size.width - gutter
                    val n = max(days.size, 1)
                    val minW = if (isMonth) 6.dp.toPx() else 12.dp.toPx()
                    val prefGap = if (isMonth) 4.dp.toPx() else 10.dp.toPx()
                    val gap = if (n > 1) max(1.dp.toPx(), min(prefGap, (plotW - n * minW) / (n - 1))) else 0f
                    val barW = (plotW - gap * (n - 1)) / n
                    val corner = CornerRadius(min(if (isMonth) 2.dp.toPx() else 6.dp.toPx(), barW / 2f))
                    val stagger = (if (isMonth) 6f else 14f) / 600f
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val gridStroke = 1.dp.toPx()
                    val todayBrush = Brush.verticalGradient(listOf(c.ringOverlapStart, c.chartScreen), 0f, plotH)
                    val xLabels = days.mapIndexedNotNull { i, d ->
                        if (d.axisLabel.isEmpty()) null else i to measurer.measure(d.axisLabel, ClarityType.label)
                    }
                    val maxMs = niceMax * 3_600_000f
                    onDrawBehind {
                        for ((row, label) in yLabels.withIndex()) {
                            val y = plotH * row / 2f
                            drawLine(c.chartGrid, Offset(gutter, y), Offset(size.width, y), gridStroke, pathEffect = dash)
                            val ly = (y - label.size.height / 2f).coerceIn(0f, plotH - label.size.height)
                            drawText(label, color = c.inkTertiary, topLeft = Offset(gutter - 8.dp.toPx() - label.size.width, ly))
                        }
                        val progressNow = grow.value
                        val sel = selected
                        for (i in days.indices) {
                            val d = days[i]
                            val x = gutter + i * (barW + gap)
                            val dim = if (sel >= 0 && sel != i) 0.45f else 1f
                            if (!d.hasData) {
                                drawCircle(c.ink.copy(alpha = 0.18f * dim), 1.dp.toPx(), Offset(x + barW / 2f, plotH - 1.dp.toPx()))
                                continue
                            }
                            val p = ((progressNow - i * stagger) / (1f - (n - 1) * stagger)).coerceIn(0f, 1.04f)
                            val h = max(d.screenMs / maxMs * plotH * p, 2.dp.toPx())
                            val alpha = (if (d.complete) 1f else 0.6f) * dim
                            if (d.isToday) {
                                drawRoundRect(todayBrush, Offset(x, plotH - h), Size(barW, h), corner, alpha = alpha)
                            } else {
                                drawRoundRect(c.chartScreen, Offset(x, plotH - h), Size(barW, h), corner, alpha = alpha)
                            }
                        }
                        if (average > 0L) {
                            val y = plotH - average / maxMs * plotH
                            drawLine(c.chartAverage, Offset(gutter, y), Offset(size.width, y), gridStroke, pathEffect = dash)
                        }
                        for ((i, label) in xLabels) {
                            val cx = gutter + i * (barW + gap) + barW / 2f
                            val lx = (cx - label.size.width / 2f).coerceIn(gutter, size.width - label.size.width)
                            drawText(label, color = c.inkTertiary, topLeft = Offset(lx, plotH + 6.dp.toPx()))
                        }
                    }
                },
        )
    }
}

@Composable
fun UnlockLine(
    days: List<DayPoint>,
    isMonth: Boolean,
    summary: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val measurer = rememberTextMeasurer()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(days.size) {
        grow.snapTo(0f)
        grow.animateTo(1f, motion.barGrow)
    }
    var selected by remember(days.size) { mutableIntStateOf(-1) }
    val niceMax = remember(days) { niceCount(days.maxOfOrNull { it.unlocks } ?: 0) }
    val caption = if (selected in days.indices) {
        stringResource(
            R.string.trends_tooltip,
            days[selected].fullLabel,
            if (days[selected].hasData) {
                LocalFormattersPlural(days[selected].unlocks)
            } else {
                stringResource(R.string.today_empty_value)
            },
        )
    } else {
        stringResource(R.string.trends_hint)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .semantics { contentDescription = summary }
                .scrubGestures(days.size, { selected }) { index ->
                    if (index != selected) {
                        selected = index
                        if (index >= 0) haptics.scrub()
                    }
                }
                .drawWithCache {
                    val plotH = 150.dp.toPx()
                    val top = 8.dp.toPx()
                    val usable = plotH - top
                    val yLabels = listOf(niceMax, niceMax / 2, 0).map { measurer.measure(it.toString(), ClarityType.label) }
                    val gutter = yLabels.maxOf { it.size.width } + 8.dp.toPx()
                    val plotW = size.width - gutter
                    val n = max(days.size, 1)
                    val slot = plotW / n
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val gridStroke = 1.dp.toPx()
                    val lineStroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

                    val indices = days.indices.filter { days[it].hasData }
                    val xs = FloatArray(indices.size) { gutter + (indices[it] + 0.5f) * slot }
                    val ys = FloatArray(indices.size) { top + usable - days[indices[it]].unlocks / niceMax.toFloat() * usable }
                    val line = Path()
                    val area = Path()
                    if (xs.size >= 2) {
                        val m = monotoneTangents(xs, ys)
                        line.moveTo(xs[0], ys[0])
                        for (k in 0 until xs.size - 1) {
                            val h = xs[k + 1] - xs[k]
                            line.cubicTo(
                                xs[k] + h / 3f, ys[k] + m[k] * h / 3f,
                                xs[k + 1] - h / 3f, ys[k + 1] - m[k + 1] * h / 3f,
                                xs[k + 1], ys[k + 1],
                            )
                        }
                        area.addPath(line)
                        area.lineTo(xs.last(), top + usable)
                        area.lineTo(xs.first(), top + usable)
                        area.close()
                    }
                    val measure = PathMeasure()
                    measure.setPath(line, false)
                    val length = measure.length
                    val segment = Path()
                    val areaBrush = Brush.verticalGradient(
                        listOf(c.chartUnlocks.copy(alpha = 0.28f), c.chartUnlocks.copy(alpha = 0f)),
                        top,
                        top + usable,
                    )
                    val xLabels = days.mapIndexedNotNull { i, d ->
                        if (d.axisLabel.isEmpty()) null else i to measurer.measure(d.axisLabel, ClarityType.label)
                    }
                    val dotR = 3.dp.toPx()
                    onDrawBehind {
                        for ((row, label) in yLabels.withIndex()) {
                            val y = top + usable * row / 2f
                            drawLine(c.chartGrid, Offset(gutter, y), Offset(size.width, y), gridStroke, pathEffect = dash)
                            val ly = (y - label.size.height / 2f).coerceIn(0f, plotH - label.size.height)
                            drawText(label, color = c.inkTertiary, topLeft = Offset(gutter - 8.dp.toPx() - label.size.width, ly))
                        }
                        val p = grow.value.coerceIn(0f, 1f)
                        if (xs.size >= 2) {
                            clipRect(0f, 0f, gutter + plotW * p, size.height) { drawPath(area, areaBrush) }
                            segment.rewind()
                            measure.getSegment(0f, length * p, segment, true)
                            drawPath(segment, c.chartUnlocks, style = lineStroke)
                        }
                        val sel = selected
                        for (k in xs.indices) {
                            val isSel = indices[k] == sel
                            if (!isMonth || isSel) {
                                drawCircle(c.chartUnlocks, dotR, Offset(xs[k], ys[k]), alpha = if (sel >= 0 && !isSel) 0.45f else p)
                            }
                            if (isSel) {
                                drawLine(c.chartAverage, Offset(xs[k], top), Offset(xs[k], top + usable), gridStroke)
                            }
                        }
                        for ((i, label) in xLabels) {
                            val cx = gutter + (i + 0.5f) * slot
                            val lx = (cx - label.size.width / 2f).coerceIn(gutter, size.width - label.size.width)
                            drawText(label, color = c.inkTertiary, topLeft = Offset(lx, plotH + 6.dp.toPx()))
                        }
                    }
                },
        )
    }
}

@Composable
private fun LocalFormattersPlural(count: Int): String = rememberFormatters().unlocks(count)

/** Fritsch-Carlson monotone tangents for points (xs ascending). */
private fun monotoneTangents(xs: FloatArray, ys: FloatArray): FloatArray {
    val n = xs.size
    val d = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
    val m = FloatArray(n)
    m[0] = d[0]
    m[n - 1] = d[n - 2]
    for (k in 1 until n - 1) {
        m[k] = if (d[k - 1] * d[k] <= 0f) 0f else (d[k - 1] + d[k]) / 2f
    }
    for (k in 0 until n - 1) {
        if (d[k] == 0f) {
            m[k] = 0f
            m[k + 1] = 0f
        } else {
            val a = m[k] / d[k]
            val b = m[k + 1] / d[k]
            val s = a * a + b * b
            if (s > 9f) {
                val t = 3f / sqrt(s)
                m[k] = t * a * d[k]
                m[k + 1] = t * b * d[k]
            }
        }
    }
    return m
}

// ---------------------------------------------------------------------------------------------
// Night timeline (Sleep) and mini capsule
// ---------------------------------------------------------------------------------------------

/**
 * 21:00 to 11:00 axis with screen-on ticks and the sleep capsule. Capsule start/end are springs
 * ([sleepTimelineEdit]) read in draw, so editing previews without layout.
 */
@Composable
fun NightTimeline(
    axisStartMs: Long,
    axisEndMs: Long,
    windowStartMs: Long?,
    windowEndMs: Long?,
    sessions: List<TimeSpan>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val measurer = rememberTextMeasurer()
    val span = (axisEndMs - axisStartMs).coerceAtLeast(1L).toFloat()
    val startFrac = remember { Animatable(0f) }
    val endFrac = remember { Animatable(0f) }
    val presence = remember { Animatable(0f) }
    LaunchedEffect(windowStartMs, windowEndMs, axisStartMs, axisEndMs) {
        if (windowStartMs != null && windowEndMs != null) {
            val s = ((windowStartMs - axisStartMs) / span).coerceIn(0f, 1f)
            val e = ((windowEndMs - axisStartMs) / span).coerceIn(0f, 1f)
            if (presence.value == 0f) {
                startFrac.snapTo(s)
                endFrac.snapTo(s)
            }
            coroutineScope {
                launch { presence.animateTo(1f, motion.sleepTimelineEdit) }
                launch { startFrac.animateTo(s, motion.sleepTimelineEdit) }
                launch { endFrac.animateTo(e, motion.sleepTimelineEdit) }
            }
        } else {
            presence.animateTo(0f, motion.sleepTimelineEdit)
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics { contentDescription = description }
            .drawWithCache {
                val trackH = 72.dp.toPx()
                val radius = CornerRadius(20.dp.toPx())
                val tick = 2.dp.toPx()
                val inset = 4.dp.toPx()
                val capsuleRadius = CornerRadius(20.dp.toPx() - inset)
                val capsuleBrush = Brush.horizontalGradient(
                    listOf(c.sleep.copy(alpha = 0.9f), c.accentSecondary.copy(alpha = 0.7f)),
                    0f,
                    size.width,
                )
                val borderStroke = Stroke(1.dp.toPx())
                val hours = listOf(21, 23, 1, 3, 5, 7, 9, 11).mapIndexed { i, h ->
                    (i * 2f / 14f) to measurer.measure("%02d".format(h), ClarityType.label)
                }
                onDrawBehind {
                    drawRoundRect(c.ink.copy(alpha = 0.08f), Offset.Zero, Size(size.width, trackH), radius)
                    for (s in sessions) {
                        val a = ((s.startMs - axisStartMs) / span).coerceIn(0f, 1f)
                        val b = ((s.endMs - axisStartMs) / span).coerceIn(0f, 1f)
                        if (b <= 0f || a >= 1f) continue
                        val x = a * size.width
                        drawRect(c.inkTertiary, Offset(x, 0f), Size(max((b - a) * size.width, tick), trackH))
                    }
                    val presenceNow = presence.value.coerceIn(0f, 1f)
                    if (presenceNow > 0.01f) {
                        val x0 = min(startFrac.value, endFrac.value) * size.width
                        val x1 = max(startFrac.value, endFrac.value) * size.width
                        if (x1 - x0 > 1f) {
                            drawRoundRect(capsuleBrush, Offset(x0, inset), Size(x1 - x0, trackH - 2 * inset), capsuleRadius, alpha = presenceNow)
                            drawRoundRect(
                                c.ink.copy(alpha = 0.2f * presenceNow),
                                Offset(x0, inset),
                                Size(x1 - x0, trackH - 2 * inset),
                                capsuleRadius,
                                style = borderStroke,
                            )
                        }
                    }
                    for ((frac, label) in hours) {
                        val lx = (frac * size.width - label.size.width / 2f).coerceIn(0f, size.width - label.size.width)
                        drawText(label, color = c.inkTertiary, topLeft = Offset(lx, trackH + 6.dp.toPx()))
                    }
                }
            },
    )
}

/** Small static capsule over the 21:00 to 11:00 axis (Today card, previous-night rows). */
@Composable
fun MiniCapsule(
    axisStartMs: Long,
    axisEndMs: Long,
    startMs: Long?,
    endMs: Long?,
    barHeightDp: Int,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(barHeightDp.dp)
            .drawWithCache {
                val span = (axisEndMs - axisStartMs).coerceAtLeast(1L).toFloat()
                val r = CornerRadius(size.height / 2f)
                onDrawBehind {
                    drawRoundRect(c.ink.copy(alpha = 0.10f), Offset.Zero, size, r)
                    if (startMs != null && endMs != null) {
                        val a = ((startMs - axisStartMs) / span).coerceIn(0f, 1f) * size.width
                        val b = ((endMs - axisStartMs) / span).coerceIn(0f, 1f) * size.width
                        if (b - a > 1f) drawRoundRect(c.sleep, Offset(a, 0f), Size(b - a, size.height), r)
                    }
                }
            },
    )
}
