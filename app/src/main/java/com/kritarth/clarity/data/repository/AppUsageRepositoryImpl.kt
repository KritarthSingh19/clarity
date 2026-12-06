package com.kritarth.clarity.data.repository

import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.data.db.Schema
import com.kritarth.clarity.domain.model.AppDayPoint
import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.AppTrend
import com.kritarth.clarity.domain.model.RawAppEvent
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.SyncResult
import com.kritarth.clarity.domain.repository.AppEventSource
import com.kritarth.clarity.domain.repository.AppUsageRepository
import com.kritarth.clarity.domain.repository.UsageEventSource
import com.kritarth.clarity.domain.usecase.AppUsageCalculator
import com.kritarth.clarity.domain.usecase.DailyStatsCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Per-app usage stored in `app_daily`. Idempotent: every pass re-reads a window of events, recomputes whole local
 * days with [AppUsageCalculator] and replaces those days' rows in one transaction.
 *
 * It keeps its own cursor (`app_sync_cursor_ms`) because UsageRepository.sync() advances the shared one first.
 * History is never invented or dropped: a day that the OS no longer holds completely (its start is before the
 * first event that was read) and that already has rows is left untouched; nothing before the history floor
 * (set by "delete all data") is imported.
 *
 * @param retentionDays supplies the configured retention window (days).
 */
class AppUsageRepositoryImpl(
    private val database: ClarityDatabase,
    private val appSource: AppEventSource,
    private val usageSource: UsageEventSource,
    private val calculator: AppUsageCalculator,
    private val retentionDays: suspend () -> Int,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : AppUsageRepository {

    private val passMutex = Mutex()

    override fun observeDay(date: LocalDate): Flow<AppDayUsage> =
        database.appDaily.observeDay(date).map { AppDayUsage(date, it) }

    override fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<AppDayUsage>> =
        database.appDaily.observeRange(startInclusive, endInclusive).map { stored ->
            generateSequence(startInclusive) { it.plusDays(1) }
                .takeWhile { !it.isAfter(endInclusive) }
                .map { date -> AppDayUsage(date, stored[date].orEmpty()) }
                .toList()
        }

    override fun observeTrend(packageName: String, endInclusive: LocalDate): Flow<AppTrend> {
        val start = endInclusive.minusDays((AppTrend.DAYS - 1).toLong())
        return database.appDaily.observePackage(packageName, start, endInclusive).map { stored ->
            AppTrend(
                packageName = packageName,
                days = List(AppTrend.DAYS) { offset ->
                    val date = start.plusDays(offset.toLong())
                    val entry = stored[date]
                    AppDayPoint(date, entry?.foregroundMs ?: 0L, entry?.firstAfterUnlockCount ?: 0)
                },
            )
        }
    }

    override suspend fun sync(): SyncResult = passMutex.withLock {
        if (!hasAccess()) return@withLock SyncResult.PermissionMissing
        val now = nowMs()
        val state = database.read { db ->
            ReadState(
                cursorMs = database.meta.get(db, Schema.META_APP_SYNC_CURSOR_MS),
                floorMs = database.meta.get(db, DayAggregator.META_HISTORY_FLOOR_MS),
            )
        }
        val retentionStart = retentionStartMs(now)
        val wanted = state.cursorMs?.let {
            // Start the day before the cursor so an interval crossing midnight is closed correctly.
            maxOf(DailyStatsCalculator.startOfDayMs(dateOf(it).minusDays(1), zone()), retentionStart)
        } ?: retentionStart
        ingest(maxOf(wanted, state.floorMs ?: Long.MIN_VALUE), now)
    }

    override suspend fun backfill(): SyncResult = passMutex.withLock {
        if (!hasAccess()) return@withLock SyncResult.PermissionMissing
        val now = nowMs()
        val floor = database.read { db -> database.meta.get(db, DayAggregator.META_HISTORY_FLOOR_MS) }
        ingest(maxOf(retentionStartMs(now), floor ?: Long.MIN_VALUE), now)
    }

    private suspend fun hasAccess(): Boolean = withContext(Dispatchers.IO) { usageSource.hasUsageAccess() }

    private suspend fun retentionStartMs(now: Long): Long {
        val days = retentionDays()
        return DailyStatsCalculator.startOfDayMs(dateOf(now).minusDays(days.toLong()), zone())
    }

    private fun dateOf(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(zone()).toLocalDate()

    private suspend fun ingest(fromMs: Long, now: Long): SyncResult {
        val appEvents = ArrayList<RawAppEvent>()
        val usageEvents = ArrayList<RawUsageEvent>()
        var start = fromMs
        while (start < now) {
            currentCoroutineContext().ensureActive()
            val end = minOf(start + CHUNK_MS, now)
            appEvents.addAll(appSource.readAppEvents(start, end))
            usageEvents.addAll(usageSource.readEvents(start, end))
            start = end
        }
        val launchers = appSource.launcherPackages()
        val computed = withContext(Dispatchers.Default) { calculator.compute(appEvents, usageEvents, launchers, now) }
            .associateBy { it.date }

        val firstEventMs = minOf(
            appEvents.firstOrNull()?.timestampMs ?: Long.MAX_VALUE,
            usageEvents.firstOrNull()?.timestampMs ?: Long.MAX_VALUE,
        )
        val z = zone()
        val today = dateOf(now)

        var written = 0
        database.write { db ->
            if (firstEventMs != Long.MAX_VALUE) {
                val firstEventDate = dateOf(firstEventMs)
                // Days before the first event were never covered by what the OS returned: leave them alone.
                var day = maxOf(dateOf(fromMs), firstEventDate)
                while (!day.isAfter(today)) {
                    val partial = day == firstEventDate && DailyStatsCalculator.startOfDayMs(day, z) < firstEventMs
                    // A partially covered day that already has rows keeps them (they may be more complete).
                    if (!(partial && database.appDaily.hasRowsForDay(db, day))) {
                        database.appDaily.replaceDay(db, day, computed[day]?.apps.orEmpty())
                        written++
                    }
                    day = day.plusDays(1)
                }
            }
            database.meta.put(db, Schema.META_APP_SYNC_CURSOR_MS, now)
        }
        return SyncResult.Updated(written)
    }

    private data class ReadState(val cursorMs: Long?, val floorMs: Long?)

    private companion object {
        const val CHUNK_MS = 24L * 60 * 60 * 1000
    }
}
