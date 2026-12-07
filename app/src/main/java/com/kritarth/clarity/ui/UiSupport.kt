package com.kritarth.clarity.ui

import com.kritarth.clarity.domain.model.WeeklyReport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** Emits the current local date now and again right after every local midnight. */
internal fun todayFlow(): Flow<LocalDate> = flow {
    while (true) {
        val now = ZonedDateTime.now()
        emit(now.toLocalDate())
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        delay(Duration.between(now, nextMidnight).toMillis() + 500L)
    }
}.distinctUntilChanged()

/** Emits [readyReportWeekEnd] now and re-checks every 10 minutes, so the report entry changes at Sunday 18:00. */
internal fun readyReportWeekEndFlow(): Flow<LocalDate> = flow {
    while (true) {
        emit(readyReportWeekEnd())
        delay(10L * 60 * 1000)
    }
}.distinctUntilChanged()

/**
 * The Sunday that ends the newest report week that is "ready": from Sunday 18:00 ([WeeklyReport.NOTIFY_TIME]) on, the
 * week that ends today; before that on a Sunday, still the week before.
 */
internal fun readyReportWeekEnd(now: ZonedDateTime = ZonedDateTime.now()): LocalDate {
    val today = now.toLocalDate()
    val latest = WeeklyReport.latestWeekEnd(today)
    return if (latest == today && now.toLocalTime().isBefore(WeeklyReport.NOTIFY_TIME)) latest.minusDays(7) else latest
}
