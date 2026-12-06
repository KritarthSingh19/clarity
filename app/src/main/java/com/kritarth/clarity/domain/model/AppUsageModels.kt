package com.kritarth.clarity.domain.model

import java.time.LocalDate

/** Foreground transitions of one app, mapped from UsageEvents (ACTIVITY_RESUMED / ACTIVITY_PAUSED, STOPPED). */
enum class AppEventType {
    /** The app came to the foreground (UsageEvents.Event.ACTIVITY_RESUMED). */
    FOREGROUND,

    /** The app left the foreground (UsageEvents.Event.ACTIVITY_PAUSED or ACTIVITY_STOPPED). */
    BACKGROUND,
}

/** One raw per-app event as read from UsageStatsManager. Never persisted verbatim. */
data class RawAppEvent(
    val type: AppEventType,
    val timestampMs: Long,
    val packageName: String,
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
    }
}

/**
 * One app's numbers for one day.
 * [foregroundMs] is the time the app was in the foreground with the screen on;
 * [firstAfterUnlockCount] is how many unlocks of that day had this app as the first app opened after them.
 */
data class AppUsageEntry(
    val packageName: String,
    val foregroundMs: Long,
    val firstAfterUnlockCount: Int,
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(foregroundMs >= 0L) { "foregroundMs must be >= 0" }
        require(firstAfterUnlockCount >= 0) { "firstAfterUnlockCount must be >= 0" }
    }
}

/** All apps of one day, ordered by [AppUsageEntry.foregroundMs] descending (ties by package name). */
data class AppDayUsage(
    val date: LocalDate,
    val apps: List<AppUsageEntry>,
) {
    val totalForegroundMs: Long get() = apps.sumOf { it.foregroundMs }
    val hasData: Boolean get() = apps.isNotEmpty()

    /** The [count] apps with the most time. */
    fun top(count: Int): List<AppUsageEntry> = apps.take(count)

    companion object {
        fun empty(date: LocalDate): AppDayUsage = AppDayUsage(date, emptyList())
    }
}

/** One day of an app's trend. */
data class AppDayPoint(
    val date: LocalDate,
    val foregroundMs: Long,
    val firstAfterUnlockCount: Int,
)

/** The last [DAYS] days of one app, oldest first, the last entry being the end day (usually today). */
data class AppTrend(
    val packageName: String,
    val days: List<AppDayPoint>,
) {
    init {
        require(days.size == DAYS) { "AppTrend needs exactly $DAYS days" }
    }

    val totalForegroundMs: Long get() = days.sumOf { it.foregroundMs }
    val averageForegroundMs: Long get() = totalForegroundMs / DAYS
    val totalFirstAfterUnlock: Int get() = days.sumOf { it.firstAfterUnlockCount }

    companion object {
        const val DAYS = 7
    }
}

/**
 * Display data for a package seen in the usage events. [label] is the PackageManager label, or the package
 * name when the app is no longer installed ([isInstalled] false). Icons are loaded separately (AppInfoResolver).
 */
data class AppInfo(
    val packageName: String,
    val label: String,
    val isInstalled: Boolean,
)
