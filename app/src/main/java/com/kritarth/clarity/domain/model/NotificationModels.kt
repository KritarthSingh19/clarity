package com.kritarth.clarity.domain.model

/**
 * Every notification Clarity can post, with its channel and a fixed notification id. Channels are low
 * importance (no sound, no heads-up) because the tone is calm. At most one notification per kind per day
 * (per week for [WEEKLY_REPORT]) is ever posted; NotificationLedger enforces it.
 */
enum class NotificationKind(val channelId: String, val notificationId: Int) {
    GOAL_SCREEN_TIME(NotificationChannels.GOALS, 1001),
    GOAL_UNLOCKS(NotificationChannels.GOALS, 1002),
    BEDTIME_REMINDER(NotificationChannels.WIND_DOWN, 1003),
    WEEKLY_REPORT(NotificationChannels.WEEKLY, 1004),
}

/** Notification channel ids (names and descriptions are strings: channel_*_name / channel_*_desc). */
object NotificationChannels {
    const val GOALS = "clarity_goals"
    const val WIND_DOWN = "clarity_wind_down"
    const val WEEKLY = "clarity_weekly"
}

/**
 * Deep links. Notifications and the Quick Settings tile open MainActivity with an explicit intent carrying
 * [EXTRA_DESTINATION] (one of the DEST_* values) and, for the weekly report, [EXTRA_WEEK_END_EPOCH_DAY].
 * MainActivity is singleTask, so it must also handle them in onNewIntent. When the app lock is on, the
 * destination is applied after unlock.
 */
object AppLinks {
    const val EXTRA_DESTINATION = "com.kritarth.clarity.extra.DESTINATION"
    const val EXTRA_WEEK_END_EPOCH_DAY = "com.kritarth.clarity.extra.WEEK_END_EPOCH_DAY"

    const val DEST_TODAY = "today"
    const val DEST_GOALS = "goals"
    const val DEST_WIND_DOWN = "wind_down"
    const val DEST_WEEKLY_REPORT = "weekly_report"
}
