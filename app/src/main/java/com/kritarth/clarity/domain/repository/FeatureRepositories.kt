package com.kritarth.clarity.domain.repository

import android.graphics.Bitmap
import com.kritarth.clarity.domain.model.AfterBedtimeUsage
import com.kritarth.clarity.domain.model.AppDayUsage
import com.kritarth.clarity.domain.model.AppInfo
import com.kritarth.clarity.domain.model.AppTrend
import com.kritarth.clarity.domain.model.BackupSummary
import com.kritarth.clarity.domain.model.BedtimeSettings
import com.kritarth.clarity.domain.model.DailyGoalResult
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalProgress
import com.kritarth.clarity.domain.model.GoalSettings
import com.kritarth.clarity.domain.model.GoalStreaks
import com.kritarth.clarity.domain.model.InsightsReport
import com.kritarth.clarity.domain.model.NotificationKind
import com.kritarth.clarity.domain.model.RawAppEvent
import com.kritarth.clarity.domain.model.SleepInsights
import com.kritarth.clarity.domain.model.SyncResult
import com.kritarth.clarity.domain.model.WeeklyReport
import com.kritarth.clarity.domain.model.WellbeingSettings
import kotlinx.coroutines.flow.Flow
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalTime

// Contracts added in v1.1 (see docs/ARCHITECTURE.md sections 12-20). The v1.0 interfaces in Repositories.kt are
// unchanged. Every suspend function is main-safe; every Flow is cold and re-emits when stored data changes.
// All dates and hours are in the device's default time zone.

/**
 * Reads per-app foreground events from UsageStatsManager (data/usage). Only package names and timestamps
 * are read; nothing else about an app is stored.
 */
interface AppEventSource {
    /**
     * App foreground/background events in [fromMs, toMs), ascending by time. Empty is a valid answer.
     * Throws if the platform call fails; never fabricates data.
     */
    suspend fun readAppEvents(fromMs: Long, toMs: Long): List<RawAppEvent>

    /** Package names of the home launcher(s); excluded from per-app time and from "first app after unlock". */
    suspend fun launcherPackages(): Set<String>
}

/**
 * Resolves names and icons from the PackageManager, only for packages that appear in the stored usage.
 * Works without QUERY_ALL_PACKAGES thanks to the `<queries>` declaration in the manifest.
 */
interface AppInfoResolver {
    /** Label for every requested package; uninstalled or invisible packages get label = package name. */
    suspend fun resolve(packageNames: Collection<String>): Map<String, AppInfo>

    /**
     * App icon rendered to a square bitmap of [sizePx], cached in memory (LruCache), or null when the app is
     * not installed. This is the only place the domain layer references an Android type.
     */
    suspend fun loadIcon(packageName: String, sizePx: Int): Bitmap?
}

/** Per-app time and "first app after unlock" counts (feature 1). */
interface AppUsageRepository {
    /** The apps of [date], most time first; emits an empty [AppDayUsage] when nothing is stored. */
    fun observeDay(date: LocalDate): Flow<AppDayUsage>

    /** One entry per day in the range, oldest first, empty days filled in. */
    fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<AppDayUsage>>

    /** The last [AppTrend.DAYS] days ending at [endInclusive] for one package. Missing days are zero. */
    fun observeTrend(packageName: String, endInclusive: LocalDate): Flow<AppTrend>

    /**
     * Incremental refresh of per-app rows from the same cursor window as UsageRepository.sync(): reads app events
     * and screen/unlock events, attributes each unlock to the first app that reaches the foreground after it,
     * and rewrites the affected days in one transaction. Idempotent.
     */
    suspend fun sync(): SyncResult

    /** Reads whatever app events the OS still keeps (up to the retention window). */
    suspend fun backfill(): SyncResult
}

/** Non-sensitive v1.1 preferences (DataStore). Changing bedtime or the weekly toggle re-schedules the nudges. */
interface WellbeingSettingsRepository {
    val settings: Flow<WellbeingSettings>

    /** Null turns the goal off. Must be inside [GoalSettings] bounds. */
    suspend fun setScreenTimeLimit(limitMs: Long?)

    /** Null turns the goal off. Must be inside [GoalSettings] bounds. */
    suspend fun setUnlockLimit(limit: Int?)

    suspend fun setBedtime(settings: BedtimeSettings)

    /** Must be inside [WellbeingSettings.MIN_SLEEP_TARGET_MS]..[WellbeingSettings.MAX_SLEEP_TARGET_MS]. */
    suspend fun setSleepTarget(targetMs: Long)

    suspend fun setWeeklyReportNotificationEnabled(enabled: Boolean)
}

/** Goal progress, history, streaks and the nudge (feature 2). */
interface GoalsRepository {
    /** Progress of [date] against the current limits (null entries when a goal is off). */
    fun observeProgress(date: LocalDate): Flow<DailyGoalResult>

    /** One result per day in the range, oldest first. */
    fun observeHistory(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<DailyGoalResult>>

    /** Streaks ending at [endInclusive], looking back over all stored history. */
    fun observeStreaks(endInclusive: LocalDate): Flow<GoalStreaks>

    /**
     * Checks today's progress and posts one calm notification for each goal that has just been exceeded, at
     * most once per goal per day, and only if Notifier.canPost(). Returns the goals notified. Called by SyncWorker.
     */
    suspend fun notifyIfExceeded(): List<GoalKind>
}

/** Phone use after bedtime (feature 3). Empty/null while bedtime wind-down is off. */
interface WindDownRepository {
    /** The night that ended on [nightEndingOn], or null when wind-down is off or no data exists for it. */
    fun observeAfterBedtime(nightEndingOn: LocalDate): Flow<AfterBedtimeUsage?>

    /** Nights ending in the range, oldest first; nights without data are omitted. */
    fun observeAfterBedtimeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<AfterBedtimeUsage>>
}

/** Consistency, debt and regularity from sleep windows including user corrections (feature 4). */
interface SleepInsightsRepository {
    /** Insights for the 7 and 30 days ending at [endInclusive] (usually today). */
    fun observeInsights(endInclusive: LocalDate): Flow<SleepInsights>
}

/** Weekly report card (feature 5). */
interface WeeklyReportRepository {
    /** The report for the week ending on the Sunday [weekEnd]; null when that week has no data at all. */
    fun observeReport(weekEnd: LocalDate): Flow<WeeklyReport?>
}

/** Data-backed observations for Today and Trends (feature 6). */
interface InsightsRepository {
    /**
     * Insights over the last [InsightsReport.WINDOW_DAYS] days ending at [endInclusive]; the insights list is
     * empty while there are fewer than [InsightsReport.MIN_DAYS_OF_DATA] days with data.
     */
    fun observeInsights(endInclusive: LocalDate): Flow<InsightsReport>
}

/** Encrypted backup and restore (feature 8). Failures are thrown as BackupException. No cloud, no network. */
interface BackupRepository {
    /**
     * Encrypts all stored history with [password] and writes the file to [output] (a Storage Access Framework
     * stream). The caller owns and closes [output]. [password] is zeroed before returning. Returns what was saved.
     */
    suspend fun export(output: OutputStream, password: CharArray): BackupSummary

    /**
     * Reads [input] fully, checks the header, decrypts and parses it, and returns its summary without touching
     * stored data. Used to validate the password and the file before the user confirms. [password] is zeroed.
     */
    suspend fun inspect(input: InputStream, password: CharArray): BackupSummary

    /**
     * Validates exactly like [inspect], then replaces all stored history with the backup in ONE database
     * transaction (all or nothing), resets the sync cursor and re-reads what the OS still keeps. [password] is zeroed.
     */
    suspend fun restore(input: InputStream, password: CharArray): BackupSummary
}

/** Remembers which notifications were already posted so nothing is posted twice (no nagging). */
interface NotificationLedger {
    /**
     * Atomically records (kind, day) and returns true if it was not recorded before; false means a notification of
     * this kind was already posted for [day]. For [NotificationKind.WEEKLY_REPORT] [day] is the report's Sunday.
     */
    suspend fun tryClaim(kind: NotificationKind, day: LocalDate): Boolean

    /** Forgets entries older than [beforeInclusive]. */
    suspend fun prune(beforeInclusive: LocalDate)
}

/** Posts the calm notifications (notify/). Call from background code; each call is a single quick IPC. */
interface Notifier {
    /** True when POST_NOTIFICATIONS is granted (API 33+) and notifications are enabled for the app. */
    fun canPost(): Boolean

    /** Creates the notification channels (idempotent). Also called implicitly before every post. */
    fun ensureChannels()

    /** "You passed your goal" for [progress]; opens MainActivity at [com.kritarth.clarity.domain.model.AppLinks.DEST_GOALS]. */
    fun postGoalExceeded(progress: GoalProgress)

    /** "Bedtime is at [bedtime]" wind-down reminder; opens the Sleep wind-down section. */
    fun postBedtimeReminder(bedtime: LocalTime)

    /** "Your week in review" for the report ending on the Sunday [weekEnd]; opens the weekly report screen. */
    fun postWeeklyReport(weekEnd: LocalDate, averageScreenMs: Long)
}

/** Schedules the time-based nudges with WorkManager (work/). No exact alarms, no extra permissions. */
interface NudgeScheduler {
    /**
     * Idempotent, called from App.onCreate: enqueues a one-off worker that reads the settings and calls [apply].
     * Needed so v1.1 schedules the weekly report even for users who never open the new settings.
     */
    fun ensureNudgesScheduled()

    /**
     * Enqueues (REPLACE) or cancels the unique works `clarity_bedtime_reminder` (daily at the reminder time, only
     * when bedtime wind-down is enabled) and `clarity_weekly_report` (Sunday 18:00, only when enabled). Each worker
     * enqueues the next occurrence when it finishes.
     */
    fun apply(settings: WellbeingSettings)
}

/**
 * The v1.1 part of the dependency container. `DefaultAppGraph` implements BOTH [AppGraph] and [FeatureGraph];
 * read it through `context.featureGraph` (App.kt). Kept separate so v1.0 contracts stay source-compatible.
 */
interface FeatureGraph {
    val appEventSource: AppEventSource
    val appInfoResolver: AppInfoResolver
    val appUsageRepository: AppUsageRepository
    val wellbeingSettings: WellbeingSettingsRepository
    val goalsRepository: GoalsRepository
    val windDownRepository: WindDownRepository
    val sleepInsightsRepository: SleepInsightsRepository
    val weeklyReportRepository: WeeklyReportRepository
    val insightsRepository: InsightsRepository
    val backupRepository: BackupRepository
    val notificationLedger: NotificationLedger
    val notifier: Notifier
    val nudgeScheduler: NudgeScheduler
}
