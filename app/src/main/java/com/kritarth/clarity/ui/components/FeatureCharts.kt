package com.kritarth.clarity.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.AppDayPoint
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Seven bars of one app's foreground time (week mode of the trend bars, one series). Days without use draw a 2 dp
 * ghost dot. Touch/drag scrubs a day (tooltip above the chart, one haptic tick per step); the average is a dashed line.
 */
@Composable
fun AppTrendChart(
    days: List<AppDayPoint>,
    averageMs: Long,
    formatters: Formatters,
    summary: String,
    modifier: Modifier = Modifier,
) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val locale = remember { Locale.getDefault() }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(days) {
        grow.snapTo(0f)
        grow.animateTo(1f, motion.barGrow)
    }
    var selected by remember(days) { mutableIntStateOf(-1) }
    val niceMax = remember(days) {
        val top = days.maxOfOrNull { it.foregroundMs } ?: 0L
        max(1_800_000L, ceil(top / 1_800_000.0).toLong() * 1_800_000L)
    }
    val axisLabels = remember(days) { days.map { it.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) } }
    val fullFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    val tooltips = remember(days) {
        days.map { context.getString(R.string.app_detail_tooltip, fullFormat.format(it.date), formatters.duration(it.foregroundMs)) }
    }
    val caption = if (selected in days.indices) tooltips[selected] else stringResource(R.string.trends_hint)
    val tickLabels = remember(niceMax) { listOf(niceMax, niceMax / 2, 0L).map { formatters.duration(it) } }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, style = ClarityType.label, color = c.inkSecondary, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(184.dp)
                .semantics {
                    contentDescription = summary
                    customActions = tooltips.map { text -> CustomAccessibilityAction(text) { true } }
                }
                .scrubGestures(days.size, { selected }) { index ->
                    if (index != selected) {
                        selected = index
                        if (index >= 0) haptics.scrub()
                    }
                }
                .drawWithCache {
                    val plotH = 160.dp.toPx()
                    val yLabels = tickLabels.map { measurer.measure(it, ClarityType.label) }
                    val gutter = yLabels.maxOf { it.size.width } + 8.dp.toPx()
                    val plotW = size.width - gutter
                    val n = max(days.size, 1)
                    val gap = 10.dp.toPx()
                    val barW = (plotW - gap * (n - 1)) / n
                    val corner = CornerRadius(min(6.dp.toPx(), barW / 2f))
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                    val hair = 1.dp.toPx()
                    val stagger = 14f / 600f
                    val xLabels = axisLabels.map { measurer.measure(it, ClarityType.label) }
                    onDrawBehind {
                        for ((row, label) in yLabels.withIndex()) {
                            val y = plotH * row / 2f
                            drawLine(c.chartGrid, Offset(gutter, y), Offset(size.width, y), hair, pathEffect = dash)
                            val ly = (y - label.size.height / 2f).coerceIn(0f, plotH - label.size.height)
                            drawText(label, color = c.inkTertiary, topLeft = Offset(gutter - 8.dp.toPx() - label.size.width, ly))
                        }
                        val progress = grow.value
                        val sel = selected
                        for (i in days.indices) {
                            val d = days[i]
                            val x = gutter + i * (barW + gap)
                            val dim = if (sel >= 0 && sel != i) 0.45f else 1f
                            if (d.foregroundMs <= 0L) {
                                drawCircle(c.ink.copy(alpha = 0.18f * dim), 1.dp.toPx(), Offset(x + barW / 2f, plotH - 1.dp.toPx()))
                            } else {
                                val p = ((progress - i * stagger) / (1f - (n - 1) * stagger)).coerceIn(0f, 1.04f)
                                val h = max(d.foregroundMs.toFloat() / niceMax * plotH * p, 2.dp.toPx())
                                drawRoundRect(c.accentVivid, Offset(x, plotH - h), Size(barW, h), corner, alpha = dim)
                            }
                            val l = xLabels[i]
                            drawText(l, color = c.inkTertiary, topLeft = Offset(x + (barW - l.size.width) / 2f, plotH + 6.dp.toPx()))
                        }
                        if (averageMs > 0L) {
                            val y = plotH - averageMs.toFloat() / niceMax * plotH
                            drawLine(c.chartAverage, Offset(gutter, y), Offset(size.width, y), hair, pathEffect = dash)
                        }
                    }
                },
        )
    }
}

/** Data of the weekly report sparkline. Index [best] is the calmest day, [worst] the busiest (or -1). */
@Immutable
data class SparkUi(
    val values: List<Long>,
    val hasData: List<Boolean>,
    val labels: List<String>,
    val best: Int,
    val worst: Int,
)

/** Compact seven-bar screen-time sparkline: no axes; best day ringed in `good`, worst in `accent`. */
@Composable
fun Sparkline(spark: SparkUi, summary: String, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val measurer = rememberTextMeasurer()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(spark) {
        grow.snapTo(0f)
        grow.animateTo(1f, motion.barGrow)
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(76.dp)
            .semantics { contentDescription = summary }
            .drawWithCache {
                val plotH = 56.dp.toPx()
                val n = max(spark.values.size, 1)
                val gap = 10.dp.toPx()
                val barW = (size.width - gap * (n - 1)) / n
                val corner = CornerRadius(min(6.dp.toPx(), barW / 2f))
                val top = (spark.values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
                val ring = Stroke(2.dp.toPx())
                val labels = spark.labels.map { measurer.measure(it, ClarityType.label) }
                onDrawBehind {
                    val progress = grow.value
                    for (i in spark.values.indices) {
                        val x = i * (barW + gap)
                        if (!spark.hasData[i]) {
                            drawCircle(c.ink.copy(alpha = 0.18f), 1.dp.toPx(), Offset(x + barW / 2f, plotH - 1.dp.toPx()))
                        } else {
                            val h = max(spark.values[i] / top * (plotH - 8.dp.toPx()) * progress, 2.dp.toPx())
                            drawRoundRect(c.chartScreen, Offset(x, plotH - h), Size(barW, h), corner)
                            val ringColor = when (i) {
                                spark.best -> c.good
                                spark.worst -> c.accent
                                else -> null
                            }
                            if (ringColor != null) {
                                drawCircle(ringColor, 4.dp.toPx(), Offset(x + barW / 2f, plotH - h - 6.dp.toPx()), style = ring)
                            }
                        }
                        val l = labels[i]
                        drawText(l, color = c.inkTertiary, topLeft = Offset(x + (barW - l.size.width) / 2f, plotH + 4.dp.toPx()))
                    }
                }
            },
    )
}
