package com.kritarth.clarity.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.kritarth.clarity.domain.model.AppSettings
import com.kritarth.clarity.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Non-sensitive preferences in DataStore Preferences (file excluded from backups by the backup rules).
 *
 * @param pruneRetention called after the retention window is changed so older data is removed immediately.
 */
class SettingsRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val pruneRetention: suspend () -> Unit,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .map { prefs ->
            val stored = prefs[RETENTION_DAYS]
            AppSettings(
                appLockEnabled = prefs[APP_LOCK_ENABLED] ?: false,
                retentionDays = if (stored != null && stored in AppSettings.RETENTION_OPTIONS_DAYS) {
                    stored
                } else {
                    AppSettings.DEFAULT_RETENTION_DAYS
                },
            )
        }
        .distinctUntilChanged()

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    }

    override suspend fun setRetentionDays(days: Int) {
        require(days in AppSettings.RETENTION_OPTIONS_DAYS) { "Unsupported retention: $days" }
        dataStore.edit { it[RETENTION_DAYS] = days }
        pruneRetention()
    }

    private companion object {
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
    }
}
