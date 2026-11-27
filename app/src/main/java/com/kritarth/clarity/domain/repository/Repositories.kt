package com.kritarth.clarity.domain.repository

import com.kritarth.clarity.domain.model.AppSettings
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.SyncResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.OutputStream
import java.time.LocalDate

/**
 * Reads raw events from UsageStatsManager (data/usage). All dates/hours elsewhere are in the device's
 * default time zone. Implementations must run their I/O off the main thread.
 */
interface UsageEventSource {
    /** True when the Usage Access special permission is currently granted (AppOpsManager check). */
    fun hasUsageAccess(): Boolean

    /**
     * Events with timestamp in [fromMs, toMs), sorted ascending by time. Returns whatever the OS still
     * keeps (typically only the last several days); an empty list is a valid answer.
     * Throws if the platform call fails; never fabricates data.
     */
    suspend fun readEvents(fromMs: Long, toMs: Long): List<RawUsageEvent>
}

/** Persisted per-day statistics and screen sessions (encrypted database in data/db). */
interface UsageRepository {
    /** Stats for [date]; emits [DailyStats.empty] when nothing is stored. Re-emits on every change. */
    fun observeDay(date: LocalDate): Flow<DailyStats>

    /** One entry per day in [startInclusive]..[endInclusive], oldest first, empty days filled in. */
    fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<DailyStats>>

    /** Sessions overlapping [fromMs, toMs), ordered by start, not clipped. */
    suspend fun getSessions(fromMs: Long, toMs: Long): List<ScreenSession>

    /** Earliest day with stored data, or null when the database is empty. */
    fun observeEarliestDate(): Flow<LocalDate?>

    /**
     * Incremental refresh: reads events since the last stored cursor (re-reading the current day),
     * recomputes affected days and sleep estimates. Idempotent.
     */
    suspend fun sync(): SyncResult

    /** Reads as much history as the OS still keeps (up to the retention window) and stores it. */
    suspend fun backfill(): SyncResult
}

/** Sleep windows (estimated or user-corrected). */
interface SleepRepository {
    /** Window for the night that ended on [nightEndingOn], or null when none was found. */
    fun observeSleep(nightEndingOn: LocalDate): Flow<SleepWindow?>

    /** Windows for nights ending in the range, oldest first (nights without sleep are omitted). */
    fun observeSleepRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<SleepWindow>>

    /** Stores a user correction; it survives re-estimation. Requires end > start. */
    suspend fun setUserSleep(nightEndingOn: LocalDate, startMs: Long, endMs: Long)

    /** Drops the user correction and restores the estimate (or none). */
    suspend fun clearUserSleep(nightEndingOn: LocalDate)
}

/** User preferences. */
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setAppLockEnabled(enabled: Boolean)

    /** [days] must be one of [AppSettings.RETENTION_OPTIONS_DAYS]; also triggers retention pruning. */
    suspend fun setRetentionDays(days: Int)
}

/** Export, retention and wipe. */
interface DataRepository {
    /**
     * Writes all daily stats and sleep windows as CSV (UTF-8, header row, one row per day) to [output]
     * and returns the number of data rows. The caller owns and closes [output].
     * Columns: date,unlocks,screen_time_minutes,sessions,longest_session_minutes,wake_time,
     * sleep_start,sleep_end,sleep_minutes,sleep_source (times ISO-8601 local, empty when unknown).
     */
    suspend fun exportCsv(output: OutputStream): Int

    /** Deletes rows older than the configured retention window. Returns the number of days removed. */
    suspend fun applyRetention(): Int

    /** Deletes every stored row, the sync cursor and the settings-independent caches. Irreversible. */
    suspend fun deleteAll()
}

/** In-memory app-lock state (not persisted: the app is locked on every cold start when enabled). */
interface AppLockController {
    /** True while the UI must show the lock screen instead of content. */
    val isLocked: StateFlow<Boolean>

    /** Re-applies the lock (cold start, or the app went to background for a while) if enabled in settings. */
    fun lockIfEnabled(enabled: Boolean)

    /** Called by the biometric layer after a successful authentication. */
    fun markUnlocked()
}

/** Schedules WorkManager jobs (work/). */
interface BackgroundScheduler {
    /** Enqueues the unique periodic sync (about every 15-30 min, battery-not-low). Idempotent. */
    fun ensurePeriodicSync()

    /** Enqueues a one-off expedited-if-possible sync + widget refresh. */
    fun requestSyncNow()
}

/** Pushes fresh data to the home-screen widgets (widget/). */
interface WidgetRefresher {
    /** Re-renders every placed Clarity widget from current data. */
    suspend fun updateAll()
}

/**
 * Manual dependency container (no DI framework). Created once by App; UI, workers and widgets read it
 * through `context.appGraph`. The concrete implementation is data/DefaultAppGraph.
 */
interface AppGraph {
    val usageEventSource: UsageEventSource
    val usageRepository: UsageRepository
    val sleepRepository: SleepRepository
    val settingsRepository: SettingsRepository
    val dataRepository: DataRepository
    val appLock: AppLockController
    val scheduler: BackgroundScheduler
    val widgetRefresher: WidgetRefresher
}
