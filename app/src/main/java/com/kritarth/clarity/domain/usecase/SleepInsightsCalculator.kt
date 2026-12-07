package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.SleepConsistency
import com.kritarth.clarity.domain.model.SleepDebt
import com.kritarth.clarity.domain.model.SleepInsights
import com.kritarth.clarity.domain.model.SleepRegularityPoint
import com.kritarth.clarity.domain.model.SleepWindow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Sleep consistency, sleep debt and the regularity series from stored sleep windows (estimates and user
 * corrections alike). Pure Kotlin. Formulas are documented on [SleepConsistency] and [SleepDebt].
 */
class SleepInsightsCalculator(
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {

    /**
     * @param windows any windows; only nights ending in the last 30 days up to [endInclusive] are used.
     * @param targetMs the user's nightly sleep target.
     */
    fun compute(windows: List<SleepWindow>, endInclusive: LocalDate, targetMs: Long): SleepInsights {
        val z = zone()
        val firstOfRegularity = endInclusive.minusDays((SleepInsights.REGULARITY_DAYS - 1).toLong())
        val inRange = windows
            .filter { !it.nightEndingOn.isBefore(firstOfRegularity) && !it.nightEndingOn.isAfter(endInclusive) }
            .sortedBy { it.nightEndingOn }
        val points = inRange.map { toPoint(it, z) }

        return SleepInsights(
            consistency7 = consistency(points, endInclusive, 7),
            consistency30 = consistency(points, endInclusive, 30),
            debt = debt(inRange, endInclusive, targetMs),
            regularity = points,
        )
    }

    fun toPoint(window: SleepWindow, z: ZoneId = zone()): SleepRegularityPoint = SleepRegularityPoint(
        nightEndingOn = window.nightEndingOn,
        bedtimeMinuteOfDay = minuteOfDay(window.startMs, z),
        wakeMinuteOfDay = minuteOfDay(window.endMs, z),
        source = window.source,
    )

    private fun consistency(points: List<SleepRegularityPoint>, end: LocalDate, days: Int): SleepConsistency? {
        val first = end.minusDays((days - 1).toLong())
        val window = points.filter { !it.nightEndingOn.isBefore(first) && !it.nightEndingOn.isAfter(end) }
        if (window.size < SleepConsistency.MIN_NIGHTS) return null
        val bedtimeSd = populationStdDev(window.map { it.bedtimeOffsetFrom18h.toDouble() })
        val wakeSd = populationStdDev(window.map { it.wakeMinuteOfDay.toDouble() })
        val spread = (bedtimeSd + wakeSd) / 2.0
        val score = (100.0 * (1.0 - min(1.0, spread / SleepConsistency.FULL_SPREAD_MINUTES))).roundToInt()
        return SleepConsistency(
            windowDays = days,
            nights = window.size,
            bedtimeVariationMinutes = bedtimeSd.roundToInt(),
            wakeVariationMinutes = wakeSd.roundToInt(),
            score = score.coerceIn(0, 100),
        )
    }

    private fun debt(windows: List<SleepWindow>, end: LocalDate, targetMs: Long): SleepDebt? {
        val first = end.minusDays((SleepDebt.WINDOW_DAYS - 1).toLong())
        val week = windows.filter { !it.nightEndingOn.isBefore(first) && !it.nightEndingOn.isAfter(end) }
        if (week.isEmpty()) return null
        return SleepDebt(targetMs = targetMs, nights = week.size, sleptMs = week.sumOf { it.durationMs })
    }

    private fun minuteOfDay(epochMs: Long, z: ZoneId): Int {
        val time = Instant.ofEpochMilli(epochMs).atZone(z).toLocalTime()
        return time.hour * 60 + time.minute
    }

    private fun populationStdDev(values: List<Double>): Double {
        val mean = values.sum() / values.size
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }
}
