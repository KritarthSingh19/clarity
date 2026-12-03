package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Formats daily stats and sleep windows as CSV (RFC 4180 quoting, `\n` line ends, header row, one row per day).
 * Columns: date,unlocks,screen_time_minutes,sessions,longest_session_minutes,wake_time,sleep_start,sleep_end,
 * sleep_minutes,sleep_source. Times are ISO-8601 local date-times; unknown values are empty. Pure Kotlin.
 */
class CsvFormatter(
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {

    /** Writes the CSV to [out] and returns the number of data rows (header excluded). */
    fun write(out: Appendable, days: List<DailyStats>, sleep: List<SleepWindow>): Int {
        val z = zone()
        out.append(HEADER.joinToString(",")).append('\n')

        val statsByDate = days.associateBy { it.date }
        val sleepByDate = sleep.associateBy { it.nightEndingOn }
        val dates: List<LocalDate> = (statsByDate.keys + sleepByDate.keys).sorted()

        for (date in dates) {
            val stats = statsByDate[date]
            val window = sleepByDate[date]
            val fields = listOf(
                date.toString(),
                stats?.unlockCount?.toString().orEmpty(),
                stats?.let { minutes(it.screenTimeMs) }.orEmpty(),
                stats?.sessionCount?.toString().orEmpty(),
                stats?.let { minutes(it.longestSessionMs) }.orEmpty(),
                stats?.wakeTimeMs?.let { time(it, z) }.orEmpty(),
                window?.let { time(it.startMs, z) }.orEmpty(),
                window?.let { time(it.endMs, z) }.orEmpty(),
                window?.let { minutes(it.durationMs) }.orEmpty(),
                window?.let { sourceName(it.source) }.orEmpty(),
            )
            out.append(fields.joinToString(",") { escape(it) }).append('\n')
        }
        return dates.size
    }

    /** Convenience for tests and small exports. */
    fun format(days: List<DailyStats>, sleep: List<SleepWindow>): String {
        val builder = StringBuilder()
        write(builder, days, sleep)
        return builder.toString()
    }

    private fun minutes(ms: Long): String = ((ms + 30_000L) / 60_000L).toString()

    private fun time(epochMs: Long, z: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(z).toLocalDateTime()
            .truncatedTo(ChronoUnit.SECONDS)
            .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    private fun sourceName(source: SleepSource): String = when (source) {
        SleepSource.ESTIMATED -> "estimated"
        SleepSource.USER -> "user"
    }

    private fun escape(field: String): String {
        val needsQuotes = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }

    companion object {
        val HEADER: List<String> = listOf(
            "date",
            "unlocks",
            "screen_time_minutes",
            "sessions",
            "longest_session_minutes",
            "wake_time",
            "sleep_start",
            "sleep_end",
            "sleep_minutes",
            "sleep_source",
        )
    }
}
