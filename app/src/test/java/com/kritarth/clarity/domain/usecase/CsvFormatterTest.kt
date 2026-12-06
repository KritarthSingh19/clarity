package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvFormatterTest {

    private val csv = CsvFormatter { UTC }
    private val header = "date,unlocks,screen_time_minutes,sessions,longest_session_minutes," +
        "wake_time,sleep_start,sleep_end,sleep_minutes,sleep_source"

    private fun utc(month: Int, day: Int, h: Int, m: Int = 0, s: Int = 0) = at(UTC, 2025, month, day, h, m, s)

    private fun lines(text: String): List<String> = text.removeSuffix("\n").split("\n")

    @Test
    fun noData_writesHeaderOnly_andReturnsZeroRows() {
        val out = StringBuilder()
        val rows = csv.write(out, emptyList(), emptyList())
        assertEquals(0, rows)
        assertEquals("$header\n", out.toString())
        assertEquals(CsvFormatter.HEADER.joinToString(","), header)
    }

    @Test
    fun fullRow_hasAllTenFieldsInOrder() {
        val day = DailyStats.empty(LocalDate.of(2025, 1, 2)).copy(
            unlockCount = 5,
            screenTimeMs = 90 * MINUTE_MS,
            sessionCount = 3,
            longestSessionMs = 45 * MINUTE_MS,
            wakeTimeMs = utc(1, 2, 7, 30, 15) + 123,
        )
        val sleep = SleepWindow(LocalDate.of(2025, 1, 2), utc(1, 1, 23), utc(1, 2, 7), SleepSource.USER)

        val text = csv.format(listOf(day), listOf(sleep))

        assertEquals(
            listOf(
                header,
                "2025-01-02,5,90,3,45,2025-01-02T07:30:15,2025-01-01T23:00:00,2025-01-02T07:00:00,480,user",
            ),
            lines(text),
        )
        assertTrue(text.endsWith("\n"))
        assertFalse(text.contains('\r'))
    }

    @Test
    fun estimatedSource_isLabelled() {
        val sleep = SleepWindow(LocalDate.of(2025, 1, 2), utc(1, 1, 23), utc(1, 2, 7), SleepSource.ESTIMATED)
        assertTrue(lines(csv.format(emptyList(), listOf(sleep)))[1].endsWith(",estimated"))
    }

    @Test
    fun dayWithoutSleep_leavesSleepColumnsEmpty() {
        val day = DailyStats.empty(LocalDate.of(2025, 1, 2))
        val row = lines(csv.format(listOf(day), emptyList()))[1]
        assertEquals("2025-01-02,0,0,0,0" + ",".repeat(5), row)
        assertEquals(10, row.split(",").size)
    }

    @Test
    fun sleepWithoutStats_leavesStatColumnsEmpty() {
        val sleep = SleepWindow(LocalDate.of(2025, 1, 2), utc(1, 1, 23), utc(1, 2, 7), SleepSource.ESTIMATED)
        val row = lines(csv.format(emptyList(), listOf(sleep)))[1]
        assertEquals("2025-01-02," + ",".repeat(5) + "2025-01-01T23:00:00,2025-01-02T07:00:00,480,estimated", row)
    }

    @Test
    fun rows_areSortedByDate_andDatesAreTheUnionOfStatsAndSleep() {
        val d1 = LocalDate.of(2025, 1, 1)
        val d3 = LocalDate.of(2025, 1, 3)
        val d5 = LocalDate.of(2025, 1, 5)
        val out = StringBuilder()
        val rows = csv.write(
            out,
            days = listOf(DailyStats.empty(d5), DailyStats.empty(d1)),
            sleep = listOf(SleepWindow(d3, utc(1, 2, 23), utc(1, 3, 7), SleepSource.ESTIMATED)),
        )
        assertEquals(3, rows)
        val dates = lines(out.toString()).drop(1).map { it.substringBefore(',') }
        assertEquals(listOf("2025-01-01", "2025-01-03", "2025-01-05"), dates)
    }

    @Test
    fun statsAndSleepOfTheSameDate_shareOneRow() {
        val d = LocalDate.of(2025, 1, 2)
        val out = StringBuilder()
        val rows = csv.write(
            out, listOf(DailyStats.empty(d)),
            listOf(SleepWindow(d, utc(1, 1, 23), utc(1, 2, 7), SleepSource.USER)),
        )
        assertEquals(1, rows)
        assertEquals(2, lines(out.toString()).size)
    }

    @Test
    fun minutes_roundToNearestMinute() {
        fun minutesFor(ms: Long): String {
            val day = DailyStats.empty(LocalDate.of(2025, 1, 2)).copy(screenTimeMs = ms)
            return lines(csv.format(listOf(day), emptyList()))[1].split(",")[2]
        }
        assertEquals("0", minutesFor(29_999))
        assertEquals("1", minutesFor(30_000))
        assertEquals("1", minutesFor(89_999))
        assertEquals("2", minutesFor(90_000))
    }

    @Test
    fun veryLongSession_isReportedInMinutes() {
        val day = DailyStats.empty(LocalDate.of(2025, 1, 2)).copy(longestSessionMs = 20L * 60 * MINUTE_MS)
        assertEquals("1200", lines(csv.format(listOf(day), emptyList()))[1].split(",")[4])
    }

    @Test
    fun timesUseTheLocalZone() {
        val ny = CsvFormatter { NEW_YORK }
        val day = DailyStats.empty(LocalDate.of(2025, 1, 2)).copy(wakeTimeMs = utc(1, 2, 12))
        val wake = lines(ny.format(listOf(day), emptyList()))[1].split(",")[5]
        assertEquals("2025-01-02T07:00:00", wake)
    }

    @Test
    fun timesAcrossDst_showLocalWallClock() {
        val ny = CsvFormatter { NEW_YORK }
        val d = LocalDate.of(2025, 3, 9)
        val sleep = SleepWindow(
            d,
            at(NEW_YORK, 2025, 3, 8, 23),
            at(NEW_YORK, 2025, 3, 9, 7),
            SleepSource.ESTIMATED,
        )
        val fields = lines(ny.format(emptyList(), listOf(sleep)))[1].split(",")
        assertEquals("2025-03-08T23:00:00", fields[6])
        assertEquals("2025-03-09T07:00:00", fields[7])
        assertEquals("420", fields[8]) // 8 wall-clock hours, but only 7 real hours: 02:00 does not exist
    }

    @Test
    fun everyRow_hasExactlyTenUnquotedFields_andNoQuotesAreEmitted() {
        // All values are numbers, ISO timestamps or fixed words, so nothing ever needs RFC 4180 quoting;
        // this guards against stray separators or quotes sneaking into a field.
        val days = (1..20).map { n ->
            DailyStats.empty(LocalDate.of(2025, 1, n)).copy(
                unlockCount = n,
                screenTimeMs = n * 7 * MINUTE_MS,
                sessionCount = n,
                longestSessionMs = n * MINUTE_MS,
                wakeTimeMs = utc(1, n, 7, n),
            )
        }
        val sleeps = (1..20 step 3).map { n ->
            SleepWindow(
                LocalDate.of(2025, 1, n),
                utc(1, n, 0) - 8 * 60 * MINUTE_MS,
                utc(1, n, 0),
                if (n % 2 == 0) SleepSource.USER else SleepSource.ESTIMATED,
            )
        }
        val text = csv.format(days, sleeps)
        assertFalse(text.contains('"'))
        val all = lines(text)
        assertEquals(21, all.size)
        all.forEach { assertEquals(it, 10, it.split(",").size) }
    }

    @Test
    fun writeToAppendable_returnsRowCountAndStreamsTheText() {
        val d = LocalDate.of(2025, 1, 2)
        val out = StringBuilder("prefix|")
        val rows = csv.write(out, listOf(DailyStats.empty(d)), emptyList())
        assertEquals(1, rows)
        assertTrue(out.startsWith("prefix|$header\n"))
    }
}
