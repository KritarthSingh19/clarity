package com.kritarth.clarity.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ModelsTest {

    private val date = LocalDate.of(2025, 1, 2)

    @Test
    fun screenSession_zeroLengthIsAllowed_andHasZeroDuration() {
        assertEquals(0L, ScreenSession(1_000L, 1_000L).durationMs)
    }

    @Test
    fun screenSession_endBeforeStart_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { ScreenSession(2_000L, 1_999L) }
    }

    @Test
    fun screenSession_veryLongSession_durationDoesNotOverflow() {
        val threeDays = 3L * 24 * 60 * 60 * 1000
        assertEquals(threeDays, ScreenSession(0L, threeDays).durationMs)
    }

    @Test
    fun sleepWindow_endMustBeStrictlyAfterStart() {
        assertThrows(IllegalArgumentException::class.java) {
            SleepWindow(date, 5L, 5L, SleepSource.USER)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SleepWindow(date, 6L, 5L, SleepSource.USER)
        }
        assertEquals(1L, SleepWindow(date, 5L, 6L, SleepSource.USER).durationMs)
    }

    @Test
    fun sleepWindow_minimumEstimateIsThreeHours() {
        assertEquals(3L * 60 * 60 * 1000, SleepWindow.MIN_ESTIMATE_MS)
    }

    @Test
    fun dailyStats_empty_hasNoDataAndFullHourlyArrays() {
        val empty = DailyStats.empty(date)
        assertFalse(empty.hasData)
        assertEquals(24, empty.hourlyScreenMs.size)
        assertEquals(24, empty.hourlyUnlocks.size)
        assertTrue(empty.hourlyScreenMs.all { it == 0L })
        assertTrue(empty.hourlyUnlocks.all { it == 0 })
        assertNull(empty.wakeTimeMs)
        assertFalse(empty.isComplete)
    }

    @Test
    fun dailyStats_hasData_whenOnlyUnlocksOrOnlySessions() {
        assertTrue(DailyStats.empty(date).copy(unlockCount = 1).hasData)
        assertTrue(DailyStats.empty(date).copy(sessionCount = 1).hasData)
    }

    @Test
    fun dailyStats_wrongHourlySize_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            DailyStats.empty(date).copy(hourlyScreenMs = List(23) { 0L })
        }
        assertThrows(IllegalArgumentException::class.java) {
            DailyStats.empty(date).copy(hourlyUnlocks = List(25) { 0 })
        }
    }

    @Test
    fun appSettings_defaultsToNinetyDaysRetentionAndLockOff() {
        val settings = AppSettings()
        assertEquals(90, settings.retentionDays)
        assertEquals(AppSettings.DEFAULT_RETENTION_DAYS, settings.retentionDays)
        assertFalse(settings.appLockEnabled)
    }

    @Test
    fun appSettings_acceptsEveryOfferedRetention() {
        assertEquals(listOf(30, 90, 180, 365), AppSettings.RETENTION_OPTIONS_DAYS)
        for (days in AppSettings.RETENTION_OPTIONS_DAYS) {
            assertEquals(days, AppSettings(retentionDays = days).retentionDays)
        }
    }

    @Test
    fun appSettings_rejectsUnsupportedRetention() {
        for (bad in listOf(-1, 0, 1, 45, 89, 91, 366, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { AppSettings(retentionDays = bad) }
        }
    }

    @Test
    fun appSettings_defaultRetentionIsOneOfTheOptions() {
        assertTrue(AppSettings.DEFAULT_RETENTION_DAYS in AppSettings.RETENTION_OPTIONS_DAYS)
    }

    @Test
    fun trendRange_daysMatchWeekAndMonth() {
        assertEquals(7, TrendRange.WEEK.days)
        assertEquals(30, TrendRange.MONTH.days)
    }
}
