// This file lives in work/ but declares package com.kritarth.clarity.notify, the package fixed by
// docs/ARCHITECTURE.md section 24 (the backend agent may only write under work/, data/, security/, di/ and
// domain/usecase/). Kotlin does not require the directory to match the package.
package com.kritarth.clarity.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kritarth.clarity.MainActivity
import com.kritarth.clarity.R
import com.kritarth.clarity.domain.model.AppLinks
import com.kritarth.clarity.domain.model.GoalKind
import com.kritarth.clarity.domain.model.GoalProgress
import com.kritarth.clarity.domain.model.NotificationChannels
import com.kritarth.clarity.domain.model.NotificationKind
import com.kritarth.clarity.domain.repository.Notifier
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Posts Clarity's calm notifications. All channels are IMPORTANCE_LOW (no sound, no vibration, no heads-up, no
 * badge) and private on the lock screen. Every tap opens [MainActivity] through an explicit, immutable
 * PendingIntent. Nothing is posted when [canPost] is false, and each notification kind has a fixed id so a
 * repeated post would replace, never stack. The text contains no usage numbers other than the user's own limit
 * or the weekly average they asked to be told about.
 */
class ClarityNotifier(context: Context) : Notifier {

    private val appContext: Context = context.applicationContext
    private val manager: NotificationManagerCompat = NotificationManagerCompat.from(appContext)

    override fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return manager.areNotificationsEnabled()
    }

    override fun ensureChannels() {
        manager.createNotificationChannel(channel(NotificationChannels.GOALS, R.string.channel_goals_name, R.string.channel_goals_desc))
        manager.createNotificationChannel(
            channel(NotificationChannels.WIND_DOWN, R.string.channel_wind_down_name, R.string.channel_wind_down_desc),
        )
        manager.createNotificationChannel(
            channel(NotificationChannels.WEEKLY, R.string.channel_weekly_name, R.string.channel_weekly_desc),
        )
    }

    override fun postGoalExceeded(progress: GoalProgress) {
        val (kind, title, body) = when (progress.kind) {
            GoalKind.SCREEN_TIME -> Triple(
                NotificationKind.GOAL_SCREEN_TIME,
                appContext.getString(R.string.notif_goal_screen_title),
                appContext.getString(R.string.notif_goal_screen_body, duration(progress.limit)),
            )
            GoalKind.UNLOCKS -> Triple(
                NotificationKind.GOAL_UNLOCKS,
                appContext.getString(R.string.notif_goal_unlocks_title),
                appContext.getString(R.string.notif_goal_unlocks_body, progress.limit.toInt()),
            )
        }
        post(kind, title, body, openIntent(AppLinks.DEST_GOALS, kind))
    }

    override fun postBedtimeReminder(bedtime: LocalTime) {
        val kind = NotificationKind.BEDTIME_REMINDER
        val formatted = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(bedtime)
        post(
            kind,
            appContext.getString(R.string.wind_down_notification_title),
            appContext.getString(R.string.wind_down_notification_body, formatted),
            openIntent(AppLinks.DEST_WIND_DOWN, kind),
        )
    }

    override fun postWeeklyReport(weekEnd: LocalDate, averageScreenMs: Long) {
        val kind = NotificationKind.WEEKLY_REPORT
        post(
            kind,
            appContext.getString(R.string.report_notification_title),
            appContext.getString(R.string.report_notification_body, duration(averageScreenMs)),
            openIntent(AppLinks.DEST_WEEKLY_REPORT, kind) { it.putExtra(AppLinks.EXTRA_WEEK_END_EPOCH_DAY, weekEnd.toEpochDay()) },
        )
    }

    @SuppressLint("MissingPermission") // guarded by canPost(), which checks POST_NOTIFICATIONS and the app setting
    private fun post(kind: NotificationKind, title: String, body: String, contentIntent: PendingIntent) {
        if (!canPost()) return
        ensureChannels()
        val notification = NotificationCompat.Builder(appContext, kind.channelId)
            .setSmallIcon(R.drawable.ic_donut_large)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        manager.notify(kind.notificationId, notification)
    }

    private fun openIntent(
        destination: String,
        kind: NotificationKind,
        configure: (Intent) -> Unit = {},
    ): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(AppLinks.EXTRA_DESTINATION, destination)
            .also(configure)
        return PendingIntent.getActivity(
            appContext,
            kind.notificationId,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun channel(id: String, nameRes: Int, descriptionRes: Int): NotificationChannel =
        NotificationChannel(id, appContext.getString(nameRes), NotificationManager.IMPORTANCE_LOW).apply {
            description = appContext.getString(descriptionRes)
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }

    /** "42 min" below an hour, otherwise "3h 05m" (same shape the screens and widgets use). */
    private fun duration(ms: Long): String {
        val totalMinutes = (ms.coerceAtLeast(0L) / 60_000L).toInt()
        return if (totalMinutes < 60) {
            appContext.getString(R.string.duration_minutes, totalMinutes)
        } else {
            appContext.getString(R.string.duration_hours_minutes, totalMinutes / 60, totalMinutes % 60)
        }
    }
}
