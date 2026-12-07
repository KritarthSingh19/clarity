package com.kritarth.clarity.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class WellbeingModelsTest {

    private val hour = 60L * 60 * 1000
    private val date = LocalDate.of(2025, 1, 2)

    // ---- BedtimeSettings ----

    @Test
    fun bedtime_defaultsAreOffWithAnElevenPmBedtimeAndHalfHourLead() {
        val s = BedtimeSettings()
        assertFalse(s.enabled)
        assertEquals(LocalTime.of(23, 0), s.bedtime)
        assertEquals(30, s.reminderLeadMinutes)
        assertEquals(LocalTime.of(22, 30), s.reminderTime)
    }

    @Test
    fun bedtime_reminderWrapsPastMidnight() {
        assertEquals(LocalTime.of(23, 45), BedtimeSettings(bedtime = LocalTime.of(0, 15)).reminderTime)
        assertEquals(LocalTime.of(22, 30), BedtimeSettings(bedtime = LocalTime.of(0, 0), reminderLeadMinutes = 90).reminderTime)
    }

    @Test
    fun bedtime_acceptsOnlyTheOfferedLeadTimes() {
        for (lead in BedtimeSettings.REMINDER_LEAD_OPTIONS_MINUTES) {
            assertEquals(lead, BedtimeSettings(reminderLeadMinutes = lead).reminderLeadMinutes)
        }
        for (bad in listOf(-15, 0, 10, 20, 100)) {
            assertThrows(IllegalArgumentException::class.java) { BedtimeSettings(reminderLeadMinutes = bad) }
        }
        assertTrue(BedtimeSettings.DEFAULT_REMINDER_LEAD_MINUTES in BedtimeSettings.REMINDER_LEAD_OPTIONS_MINUTES)
    }

    // ---- WellbeingSettings ----

    @Test
    fun wellbeing_defaultsKeepGoalsOff_targetEightHours_reportNotificationOn() {
        val s = WellbeingSettings()
        assertFalse(s.goals.isAnyActive)
        assertFalse(s.bedtime.enabled)
        assertEquals(8 * hour, s.sleepTargetMs)
        assertTrue(s.weeklyReportNotificationEnabled)
    }

    @Test
    fun wellbeing_sleepTargetBounds() {
        WellbeingSettings(sleepTargetMs = 5 * hour)
        WellbeingSettings(sleepTargetMs = 12 * hour)
        assertThrows(IllegalArgumentException::class.java) { WellbeingSettings(sleepTargetMs = 5 * hour - 1) }
        assertThrows(IllegalArgumentException::class.java) { WellbeingSettings(sleepTargetMs = 12 * hour + 1) }
        assertEquals(0L, WellbeingSettings.DEFAULT_SLEEP_TARGET_MS % WellbeingSettings.SLEEP_TARGET_STEP_MS)
    }

    // ---- AfterBedtimeUsage ----

    @Test
    fun afterBedtimeUsage_validation() {
        assertThrows(IllegalArgumentException::class.java) { AfterBedtimeUsage(date, 10L, 10L, 0L, 0) }
        assertThrows(IllegalArgumentException::class.java) { AfterBedtimeUsage(date, 10L, 20L, -1L, 0) }
        assertThrows(IllegalArgumentException::class.java) { AfterBedtimeUsage(date, 10L, 20L, 0L, -1) }
        assertFalse(AfterBedtimeUsage(date, 10L, 20L, 0L, 0).hasUsage)
        assertTrue(AfterBedtimeUsage(date, 10L, 20L, 1L, 0).hasUsage)
        assertTrue(AfterBedtimeUsage(date, 10L, 20L, 0L, 1).hasUsage)
    }

    // ---- SleepRegularityPoint ----

    @Test
    fun regularityPoint_bedtimeOffsetsRunContinuouslyFromSixPm() {
        fun offset(minuteOfDay: Int) = SleepRegularityPoint(date, minuteOfDay, 420, SleepSource.ESTIMATED).bedtimeOffsetFrom18h
        assertEquals(0, offset(18 * 60))
        assertEquals(270, offset(22 * 60 + 30))
        assertEquals(360, offset(0))
        assertEquals(390, offset(30))
        assertEquals(480, offset(120))
        assertEquals(1439, offset(18 * 60 - 1))
    }

    @Test
    fun regularityPoint_minutesMustBeInsideTheDay() {
        assertThrows(IllegalArgumentException::class.java) { SleepRegularityPoint(date, 1440, 0, SleepSource.USER) }
        assertThrows(IllegalArgumentException::class.java) { SleepRegularityPoint(date, 0, -1, SleepSource.USER) }
        SleepRegularityPoint(date, 1439, 1439, SleepSource.USER)
    }

    // ---- SleepConsistency / SleepDebt ----

    @Test
    fun consistency_levelBoundaries() {
        fun level(score: Int) = SleepConsistency(7, 5, 0, 0, score).level
        assertEquals(SleepConsistency.Level.REGULAR, level(100))
        assertEquals(SleepConsistency.Level.REGULAR, level(80))
        assertEquals(SleepConsistency.Level.FAIRLY_REGULAR, level(79))
        assertEquals(SleepConsistency.Level.FAIRLY_REGULAR, level(60))
        assertEquals(SleepConsistency.Level.IRREGULAR, level(59))
        assertEquals(SleepConsistency.Level.IRREGULAR, level(0))
    }

    @Test
    fun consistency_scoreMustBeAPercentage() {
        assertThrows(IllegalArgumentException::class.java) { SleepConsistency(7, 5, 0, 0, 101) }
        assertThrows(IllegalArgumentException::class.java) { SleepConsistency(7, 5, 0, 0, -1) }
    }

    @Test
    fun sleepDebt_isNeverNegative_andSurplusMirrorsIt() {
        val short = SleepDebt(targetMs = 8 * hour, nights = 3, sleptMs = 20 * hour)
        assertEquals(4 * hour, short.debtMs)
        assertEquals(0L, short.surplusMs)
        val long = SleepDebt(targetMs = 8 * hour, nights = 3, sleptMs = 30 * hour)
        assertEquals(0L, long.debtMs)
        assertEquals(6 * hour, long.surplusMs)
        val exact = SleepDebt(8 * hour, 2, 16 * hour)
        assertEquals(0L, exact.debtMs)
        assertEquals(0L, exact.surplusMs)
    }

    @Test
    fun sleepInsights_emptyHasNothing() {
        assertTrue(SleepInsights.EMPTY.regularity.isEmpty())
        assertEquals(null, SleepInsights.EMPTY.debt)
        assertEquals(30, SleepInsights.REGULARITY_DAYS)
    }

    // ---- app usage models ----

    @Test
    fun appUsageEntry_andRawAppEvent_rejectInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) { AppUsageEntry(" ", 0L, 0) }
        assertThrows(IllegalArgumentException::class.java) { AppUsageEntry("a", -1L, 0) }
        assertThrows(IllegalArgumentException::class.java) { AppUsageEntry("a", 0L, -1) }
        assertThrows(IllegalArgumentException::class.java) { RawAppEvent(AppEventType.FOREGROUND, 1L, "") }
    }

    @Test
    fun appDayUsage_totalsAndTop() {
        val day = AppDayUsage(
            date,
            listOf(AppUsageEntry("a", 3 * hour, 1), AppUsageEntry("b", hour, 2), AppUsageEntry("c", 0L, 4)),
        )
        assertEquals(4 * hour, day.totalForegroundMs)
        assertEquals(listOf("a", "b"), day.top(2).map { it.packageName })
        assertEquals(3, day.top(10).size)
        assertTrue(day.hasData)
        assertFalse(AppDayUsage.empty(date).hasData)
        assertEquals(0L, AppDayUsage.empty(date).totalForegroundMs)
    }

    @Test
    fun appTrend_needsExactlySevenDays_andAveragesOverSeven() {
        fun points(n: Int) = List(n) { AppDayPoint(date.plusDays(it.toLong()), hour, 2) }
        assertThrows(IllegalArgumentException::class.java) { AppTrend("a", points(6)) }
        assertThrows(IllegalArgumentException::class.java) { AppTrend("a", points(8)) }
        val trend = AppTrend("a", points(7))
        assertEquals(7 * hour, trend.totalForegroundMs)
        assertEquals(hour, trend.averageForegroundMs)
        assertEquals(14, trend.totalFirstAfterUnlock)
    }

    @Test
    fun appTrend_averageIncludesDaysWithoutUse() {
        val days = List(7) { AppDayPoint(date.plusDays(it.toLong()), if (it == 0) 7 * hour else 0L, 0) }
        assertEquals(hour, AppTrend("a", days).averageForegroundMs)
    }

    // ---- insights model ----

    @Test
    fun insightsReport_availabilityStartsAtSevenDays() {
        assertFalse(InsightsReport(30, 6, emptyList()).isAvailable)
        assertTrue(InsightsReport(30, 7, emptyList()).isAvailable)
        assertFalse(InsightsReport.EMPTY.isAvailable)
    }
}
