package com.kritarth.clarity.domain.model

import java.time.LocalDate
import java.time.LocalTime

/**
 * Bedtime wind-down. The reminder fires every day at [reminderTime] = [bedtime] minus [reminderLeadMinutes]
 * (inexact: WorkManager, no exact-alarm permission, so it may be a few minutes late in Doze).
 * While [enabled], the Sleep screen also shows the nightly "phone used after bedtime" numbers.
 */
data class BedtimeSettings(
    val enabled: Boolean = false,
    val bedtime: LocalTime = DEFAULT_BEDTIME,
    val reminderLeadMinutes: Int = DEFAULT_REMINDER_LEAD_MINUTES,
) {
    init {
        require(reminderLeadMinutes in REMINDER_LEAD_OPTIONS_MINUTES) { "Unsupported reminder lead: $reminderLeadMinutes" }
    }

    /** Wall-clock time of the reminder (wraps past midnight, e.g. bedtime 00:15 with 30 min lead gives 23:45). */
    val reminderTime: LocalTime get() = bedtime.minusMinutes(reminderLeadMinutes.toLong())

    companion object {
        val DEFAULT_BEDTIME: LocalTime = LocalTime.of(23, 0)
        const val DEFAULT_REMINDER_LEAD_MINUTES = 30

        /** Choices offered in the UI, ascending. */
        val REMINDER_LEAD_OPTIONS_MINUTES: List<Int> = listOf(15, 30, 45, 60, 90)
    }
}

/** Preferences added in v1.1 (the v1.0 [AppSettings] is unchanged). Persisted by WellbeingSettingsRepository. */
data class WellbeingSettings(
    val goals: GoalSettings = GoalSettings(),
    val bedtime: BedtimeSettings = BedtimeSettings(),
    /** Sleep target per night used for sleep debt. */
    val sleepTargetMs: Long = DEFAULT_SLEEP_TARGET_MS,
    /** Sunday-evening weekly report notification. The report screen itself is always available. */
    val weeklyReportNotificationEnabled: Boolean = true,
) {
    init {
        require(sleepTargetMs in MIN_SLEEP_TARGET_MS..MAX_SLEEP_TARGET_MS) { "Sleep target out of range: $sleepTargetMs" }
    }

    companion object {
        const val DEFAULT_SLEEP_TARGET_MS: Long = 8L * 60 * 60 * 1000
        const val MIN_SLEEP_TARGET_MS: Long = 5L * 60 * 60 * 1000
        const val MAX_SLEEP_TARGET_MS: Long = 12L * 60 * 60 * 1000

        /** The target is chosen in steps of this size. */
        const val SLEEP_TARGET_STEP_MS: Long = 15L * 60 * 1000
    }
}

/**
 * Phone use between bedtime and the end of the night, for the night that ended on [nightEndingOn].
 * The bedtime belongs to the previous evening when its time of day is 12:00 or later, otherwise to the
 * morning of [nightEndingOn] itself (e.g. bedtime 00:30). The night ends at the end of that night's
 * [SleepWindow] when one exists, otherwise [FALLBACK_NIGHT_MS] after bedtime; [untilMs] is that end.
 * Sessions are clipped to [bedtimeMs, untilMs); unlocks are counted when their timestamp is inside it.
 */
data class AfterBedtimeUsage(
    val nightEndingOn: LocalDate,
    val bedtimeMs: Long,
    val untilMs: Long,
    val screenMs: Long,
    val unlockCount: Int,
) {
    init {
        require(untilMs > bedtimeMs) { "untilMs must be after bedtimeMs" }
        require(screenMs >= 0L && unlockCount >= 0) { "usage must be >= 0" }
    }

    val hasUsage: Boolean get() = screenMs > 0L || unlockCount > 0

    companion object {
        const val FALLBACK_NIGHT_MS: Long = 8L * 60 * 60 * 1000
    }
}

/** One night's bedtime and wake time as local clock minutes, for the regularity chart. */
data class SleepRegularityPoint(
    val nightEndingOn: LocalDate,
    /** Local minute of day of the bedtime, 0..1439 (22:30 = 1350, 00:30 = 30). */
    val bedtimeMinuteOfDay: Int,
    /** Local minute of day of the wake time, 0..1439. */
    val wakeMinuteOfDay: Int,
    val source: SleepSource,
) {
    init {
        require(bedtimeMinuteOfDay in 0 until MINUTES_PER_DAY) { "bedtimeMinuteOfDay out of range" }
        require(wakeMinuteOfDay in 0 until MINUTES_PER_DAY) { "wakeMinuteOfDay out of range" }
    }

    /**
     * Minutes after 18:00 (0..1439) so that bedtimes either side of midnight sit on one continuous axis:
     * 22:30 -> 270, 00:30 -> 390, 02:00 -> 480. Use this for charting and variation.
     */
    val bedtimeOffsetFrom18h: Int get() = (bedtimeMinuteOfDay - CHART_ORIGIN_MINUTE + MINUTES_PER_DAY) % MINUTES_PER_DAY

    companion object {
        const val MINUTES_PER_DAY = 1440

        /** 18:00 as minute of day. */
        const val CHART_ORIGIN_MINUTE = 18 * 60
    }
}

/**
 * How regular bedtime and wake time were over [windowDays] days, from [nights] nights with sleep
 * (estimated or user-corrected). Variation is the population standard deviation in minutes of
 * [SleepRegularityPoint.bedtimeOffsetFrom18h] and of [SleepRegularityPoint.wakeMinuteOfDay].
 * score = round(100 * (1 - min(1, ((bedtimeVariationMinutes + wakeVariationMinutes) / 2) / 120))), so a
 * 2-hour average spread scores 0 and a perfectly steady schedule 100. Needs at least [MIN_NIGHTS] nights.
 */
data class SleepConsistency(
    val windowDays: Int,
    val nights: Int,
    val bedtimeVariationMinutes: Int,
    val wakeVariationMinutes: Int,
    val score: Int,
) {
    init {
        require(score in 0..100) { "score must be 0..100" }
    }

    /** Label bucket for the score. */
    val level: Level
        get() = when {
            score >= REGULAR_MIN_SCORE -> Level.REGULAR
            score >= FAIRLY_REGULAR_MIN_SCORE -> Level.FAIRLY_REGULAR
            else -> Level.IRREGULAR
        }

    enum class Level { REGULAR, FAIRLY_REGULAR, IRREGULAR }

    companion object {
        const val MIN_NIGHTS = 3
        const val REGULAR_MIN_SCORE = 80
        const val FAIRLY_REGULAR_MIN_SCORE = 60
        const val FULL_SPREAD_MINUTES = 120
    }
}

/**
 * Sleep against the user's target over the last 7 nights that have sleep data ([nights] of them).
 * [debtMs] = max(0, target * nights - sleptMs); [surplusMs] = max(0, sleptMs - target * nights).
 */
data class SleepDebt(
    val targetMs: Long,
    val nights: Int,
    val sleptMs: Long,
) {
    val debtMs: Long get() = (targetMs * nights - sleptMs).coerceAtLeast(0L)
    val surplusMs: Long get() = (sleptMs - targetMs * nights).coerceAtLeast(0L)

    companion object {
        const val WINDOW_DAYS = 7
    }
}

/** Everything the Sleep screen's insights section shows. Null parts mean "not enough sleep data". */
data class SleepInsights(
    val consistency7: SleepConsistency?,
    val consistency30: SleepConsistency?,
    val debt: SleepDebt?,
    /** Up to the last 30 nights with sleep, oldest first. */
    val regularity: List<SleepRegularityPoint>,
) {
    companion object {
        const val REGULARITY_DAYS = 30

        val EMPTY = SleepInsights(null, null, null, emptyList())
    }
}
