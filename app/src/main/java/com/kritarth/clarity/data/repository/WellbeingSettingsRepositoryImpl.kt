package com.kritarth.clarity.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.kritarth.clarity.domain.model.BedtimeSettings
import com.kritarth.clarity.domain.model.GoalSettings
import com.kritarth.clarity.domain.model.WellbeingSettings
import com.kritarth.clarity.domain.repository.WellbeingSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalTime

/**
 * v1.1 preferences in their own DataStore file (`wellbeing`, excluded from backups like the v1.0 `settings`).
 * Goals are off by default. Values read back that are out of range (hand-edited or from a future version) fall
 * back to the defaults instead of crashing; values passed to the setters are validated and rejected loudly.
 *
 * @param onChanged called after bedtime or the weekly-report toggle was written, with the new settings, so the
 *   time-based nudges can be re-scheduled (wired to NudgeScheduler.apply).
 */
class WellbeingSettingsRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val onChanged: (WellbeingSettings) -> Unit,
) : WellbeingSettingsRepository {

    override val settings: Flow<WellbeingSettings> = dataStore.data
        .map { read(it) }
        .distinctUntilChanged()

    override suspend fun setScreenTimeLimit(limitMs: Long?) {
        limitMs?.let { GoalSettings(screenTimeLimitMs = it) } // range check, throws IllegalArgumentException
        dataStore.edit { prefs ->
            if (limitMs == null) prefs.remove(SCREEN_LIMIT_MS) else prefs[SCREEN_LIMIT_MS] = limitMs
        }
    }

    override suspend fun setUnlockLimit(limit: Int?) {
        limit?.let { GoalSettings(unlockLimit = it) } // range check
        dataStore.edit { prefs ->
            if (limit == null) prefs.remove(UNLOCK_LIMIT) else prefs[UNLOCK_LIMIT] = limit
        }
    }

    override suspend fun setBedtime(settings: BedtimeSettings) {
        val updated = dataStore.edit { prefs ->
            prefs[BEDTIME_ENABLED] = settings.enabled
            prefs[BEDTIME_MINUTE_OF_DAY] = settings.bedtime.hour * 60 + settings.bedtime.minute
            prefs[REMINDER_LEAD_MINUTES] = settings.reminderLeadMinutes
        }
        onChanged(read(updated))
    }

    override suspend fun setSleepTarget(targetMs: Long) {
        require(targetMs in WellbeingSettings.MIN_SLEEP_TARGET_MS..WellbeingSettings.MAX_SLEEP_TARGET_MS) {
            "Sleep target out of range: $targetMs"
        }
        dataStore.edit { it[SLEEP_TARGET_MS] = targetMs }
    }

    override suspend fun setWeeklyReportNotificationEnabled(enabled: Boolean) {
        val updated = dataStore.edit { it[WEEKLY_REPORT_ENABLED] = enabled }
        onChanged(read(updated))
    }

    private fun read(prefs: Preferences): WellbeingSettings {
        val screenLimit = prefs[SCREEN_LIMIT_MS]?.takeIf {
            it in GoalSettings.MIN_SCREEN_TIME_LIMIT_MS..GoalSettings.MAX_SCREEN_TIME_LIMIT_MS
        }
        val unlockLimit = prefs[UNLOCK_LIMIT]?.takeIf {
            it in GoalSettings.MIN_UNLOCK_LIMIT..GoalSettings.MAX_UNLOCK_LIMIT
        }
        val minute = prefs[BEDTIME_MINUTE_OF_DAY]?.takeIf { it in 0 until MINUTES_PER_DAY }
        val lead = prefs[REMINDER_LEAD_MINUTES]?.takeIf { it in BedtimeSettings.REMINDER_LEAD_OPTIONS_MINUTES }
        val target = prefs[SLEEP_TARGET_MS]?.takeIf {
            it in WellbeingSettings.MIN_SLEEP_TARGET_MS..WellbeingSettings.MAX_SLEEP_TARGET_MS
        }
        return WellbeingSettings(
            goals = GoalSettings(screenTimeLimitMs = screenLimit, unlockLimit = unlockLimit),
            bedtime = BedtimeSettings(
                enabled = prefs[BEDTIME_ENABLED] ?: false,
                bedtime = minute?.let { LocalTime.of(it / 60, it % 60) } ?: BedtimeSettings.DEFAULT_BEDTIME,
                reminderLeadMinutes = lead ?: BedtimeSettings.DEFAULT_REMINDER_LEAD_MINUTES,
            ),
            sleepTargetMs = target ?: WellbeingSettings.DEFAULT_SLEEP_TARGET_MS,
            weeklyReportNotificationEnabled = prefs[WEEKLY_REPORT_ENABLED] ?: true,
        )
    }

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
        val SCREEN_LIMIT_MS = longPreferencesKey("goal_screen_limit_ms")
        val UNLOCK_LIMIT = intPreferencesKey("goal_unlock_limit")
        val BEDTIME_ENABLED = booleanPreferencesKey("bedtime_enabled")
        val BEDTIME_MINUTE_OF_DAY = intPreferencesKey("bedtime_minute_of_day")
        val REMINDER_LEAD_MINUTES = intPreferencesKey("bedtime_reminder_lead_minutes")
        val SLEEP_TARGET_MS = longPreferencesKey("sleep_target_ms")
        val WEEKLY_REPORT_ENABLED = booleanPreferencesKey("weekly_report_notification_enabled")
    }
}
