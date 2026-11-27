package com.kritarth.clarity.domain.model

/** User preferences, persisted by SettingsRepository. */
data class AppSettings(
    val appLockEnabled: Boolean = false,
    val retentionDays: Int = DEFAULT_RETENTION_DAYS,
) {
    init {
        require(retentionDays in RETENTION_OPTIONS_DAYS) { "Unsupported retention: $retentionDays" }
    }

    companion object {
        const val DEFAULT_RETENTION_DAYS = 90

        /** Choices offered in Settings, in ascending order. */
        val RETENTION_OPTIONS_DAYS: List<Int> = listOf(30, 90, 180, 365)
    }
}
