package com.kritarth.clarity.data.repository

import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SyncResult
import com.kritarth.clarity.domain.repository.UsageEventSource
import com.kritarth.clarity.domain.repository.UsageRepository
import com.kritarth.clarity.domain.usecase.DailyStatsCalculator
import com.kritarth.clarity.domain.usecase.SessionBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Stores usage derived from on-device events. Idempotent: every pass re-reads a window of events, replaces the
 * stored sessions/unlocks that start inside it and recomputes the affected days from stored rows, all in one
 * transaction. Passes are serialized so a slow older pass can never overwrite a newer one.
 *
 * History the OS no longer returns is never deleted or invented: sessions are only replaced from the first event
 * actually read, and days before the first event ever seen are not written at all.
 *
 * @param retentionDays supplies the configured retention window (days).
 */
class UsageRepositoryImpl(
    private val database: ClarityDatabase,
    private val source: UsageEventSource,
    private val aggregator: DayAggregator,
    private val sessionBuilder: SessionBuilder,
    private val retentionDays: suspend () -> Int,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : UsageRepository {

    private val passMutex = Mutex()

    override fun observeDay(date: LocalDate): Flow<DailyStats> = database.dailyStats.observeDay(date)

    override fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<DailyStats>> =
        database.dailyStats.observeRange(startInclusive, endInclusive)

    override suspend fun getSessions(fromMs: Long, toMs: Long): List<ScreenSession> =
        database.sessions.getOverlapping(fromMs, toMs)

    override fun observeEarliestDate(): Flow<LocalDate?> = database.dailyStats.observeEarliest()

    override suspend fun sync(): SyncResult = passMutex.withLock {
        if (!hasAccess()) return@withLock SyncResult.PermissionMissing
        val now = nowMs()
        val state = database.read { db ->
            ReadState(
                cursorMs = database.meta.getSyncCursorMs(db),
                floorMs = database.meta.get(db, DayAggregator.META_HISTORY_FLOOR_MS),
            )
        }
        val retentionStart = retentionStartMs(now)
        val cursor = state.cursorMs
        val wanted = if (cursor == null) {
            retentionStart
        } else {
            // Re-read from the start of the day before the cursor so sessions crossing midnight are closed correctly.
            maxOf(DailyStatsCalculator.startOfDayMs(dateOf(cursor).minusDays(1), zone()), retentionStart)
        }
        ingest(maxOf(wanted, state.floorMs ?: Long.MIN_VALUE), now)
    }

    override suspend fun backfill(): SyncResult = passMutex.withLock {
        if (!hasAccess()) return@withLock SyncResult.PermissionMissing
        val now = nowMs()
        val floor = database.read { db -> database.meta.get(db, DayAggregator.META_HISTORY_FLOOR_MS) }
        ingest(maxOf(retentionStartMs(now), floor ?: Long.MIN_VALUE), now)
    }

    private suspend fun hasAccess(): Boolean = withContext(Dispatchers.IO) { source.hasUsageAccess() }

    private suspend fun retentionStartMs(now: Long): Long {
        val days = retentionDays()
        return DailyStatsCalculator.startOfDayMs(dateOf(now).minusDays(days.toLong()), zone())
    }

    private fun dateOf(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(zone()).toLocalDate()

    private suspend fun ingest(fromMs: Long, now: Long): SyncResult {
        val events = readChunked(fromMs, now)
        val derived = withContext(Dispatchers.Default) { sessionBuilder.build(events, now) }
        val firstEventMs = events.firstOrNull()?.timestampMs
        val replaceFromMs = if (firstEventMs == null) null else maxOf(fromMs, firstEventMs)
        val today = dateOf(now)

        val daysUpdated = database.write { db ->
            var coverage = aggregator.coverageStartMs(db)
            if (firstEventMs != null && (coverage == null || firstEventMs < coverage)) {
                coverage = firstEventMs
                database.meta.put(db, DayAggregator.META_COVERAGE_START_MS, firstEventMs)
            }
            if (replaceFromMs != null) {
                database.sessions.replaceRange(db, replaceFromMs, Long.MAX_VALUE, derived.sessions)
                database.unlocks.replaceRange(db, replaceFromMs, Long.MAX_VALUE, derived.unlockTimestampsMs)
            }
            database.meta.putSyncCursorMs(db, now)

            if (coverage == null) {
                0
            } else {
                val fromDate = dateOf(fromMs)
                val coverageDate = dateOf(coverage)
                var day = if (coverageDate.isAfter(fromDate)) coverageDate else fromDate
                var count = 0
                while (!day.isAfter(today)) {
                    aggregator.reestimateNight(db, day, now, coverage)
                    aggregator.recomputeDay(db, day, now, coverage)
                    count++
                    day = day.plusDays(1)
                }
                count
            }
        }
        return SyncResult.Updated(daysUpdated)
    }

    /** Reads [fromMs, toMs) in 24 h chunks (cancellable between chunks) and returns all events in order. */
    private suspend fun readChunked(fromMs: Long, toMs: Long): List<RawUsageEvent> {
        val out = ArrayList<RawUsageEvent>()
        var start = fromMs
        while (start < toMs) {
            currentCoroutineContext().ensureActive()
            val end = minOf(start + CHUNK_MS, toMs)
            out.addAll(source.readEvents(start, end))
            start = end
        }
        return out
    }

    private data class ReadState(val cursorMs: Long?, val floorMs: Long?)

    private companion object {
        const val CHUNK_MS = 24L * 60 * 60 * 1000
    }
}
