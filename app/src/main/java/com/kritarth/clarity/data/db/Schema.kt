package com.kritarth.clarity.data.db

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Table and column names of the Clarity database (schema version 2, see docs/ARCHITECTURE.md sections 9 and 13).
 * Version 2 only adds tables ([APP_DAILY_TABLE], [LEDGER_TABLE]); every version 1 table is untouched.
 */
internal object Schema {
    const val VERSION = 2

    const val SESSION_TABLE = "screen_session"
    const val DAILY_TABLE = "daily_stats"
    const val UNLOCK_TABLE = "unlock"
    const val SLEEP_TABLE = "sleep_window"
    const val META_TABLE = "meta"
    const val APP_DAILY_TABLE = "app_daily"
    const val LEDGER_TABLE = "notification_ledger"

    /** All tables, used by wipe operations. */
    val ALL_TABLES: List<String> = listOf(
        SESSION_TABLE, DAILY_TABLE, UNLOCK_TABLE, SLEEP_TABLE, META_TABLE, APP_DAILY_TABLE, LEDGER_TABLE,
    )

    /** Ledger kind codes. Stored explicitly, never as the enum ordinal. */
    const val LEDGER_GOAL_SCREEN_TIME = 1
    const val LEDGER_GOAL_UNLOCKS = 2
    const val LEDGER_BEDTIME_REMINDER = 3
    const val LEDGER_WEEKLY_REPORT = 4

    /** Meta key holding the last synced timestamp of the per-app pass (its own cursor, see AppUsageRepositoryImpl). */
    const val META_APP_SYNC_CURSOR_MS = "app_sync_cursor_ms"

    /** Sleep source column values. */
    const val SOURCE_ESTIMATED = 0
    const val SOURCE_USER = 1

    /** Meta key holding the last synced event timestamp (epoch millis). */
    const val META_SYNC_CURSOR_MS = "sync_cursor_ms"

    /** Statements that create the version 1 tables. Never edit: a v1 database was created with exactly these. */
    val V1_CREATE_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS screen_session (
            start_ms INTEGER NOT NULL PRIMARY KEY,
            end_ms INTEGER NOT NULL
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_screen_session_end_ms ON screen_session (end_ms)",
        """
        CREATE TABLE IF NOT EXISTS daily_stats (
            epoch_day INTEGER NOT NULL PRIMARY KEY,
            unlocks INTEGER NOT NULL,
            screen_ms INTEGER NOT NULL,
            sessions INTEGER NOT NULL,
            longest_ms INTEGER NOT NULL,
            wake_ms INTEGER,
            complete INTEGER NOT NULL,
            hourly_screen TEXT NOT NULL,
            hourly_unlocks TEXT NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS unlock (
            ts_ms INTEGER NOT NULL PRIMARY KEY
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS sleep_window (
            night_epoch_day INTEGER NOT NULL PRIMARY KEY,
            start_ms INTEGER NOT NULL,
            end_ms INTEGER NOT NULL,
            source INTEGER NOT NULL
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_sleep_window_end_ms ON sleep_window (end_ms)",
        """
        CREATE TABLE IF NOT EXISTS meta (
            key TEXT NOT NULL PRIMARY KEY,
            value INTEGER NOT NULL
        )
        """.trimIndent(),
    )

    /**
     * Statements added by version 2 (purely additive; no v1 table is touched). Used both for fresh installs and by
     * the 1 -> 2 migration, so both paths produce the identical schema.
     */
    val V2_ADDITIONS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS app_daily (
            epoch_day INTEGER NOT NULL,
            package_name TEXT NOT NULL,
            foreground_ms INTEGER NOT NULL,
            first_after_unlock INTEGER NOT NULL,
            PRIMARY KEY (epoch_day, package_name)
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_app_daily_package_name ON app_daily (package_name)",
        """
        CREATE TABLE IF NOT EXISTS notification_ledger (
            kind INTEGER NOT NULL,
            epoch_day INTEGER NOT NULL,
            PRIMARY KEY (kind, epoch_day)
        )
        """.trimIndent(),
    )

    /** Alias of [V2_ADDITIONS], kept so code written against either name compiles. */
    val V2_STATEMENTS: List<String> get() = V2_ADDITIONS

    /** Every statement of the current schema, in execution order. */
    val CREATE_STATEMENTS: List<String> = V1_CREATE_STATEMENTS + V2_ADDITIONS

    fun create(db: SupportSQLiteDatabase) {
        CREATE_STATEMENTS.forEach { db.execSQL(it) }
    }
}

/**
 * One schema upgrade step from [from] to [to]. Add instances to [Migrations.ALL] whenever [Schema.VERSION] is
 * raised, and export the new schema JSON to app/schemas. Destructive fallbacks are never used: user data
 * is only ever removed by retention or "delete all data".
 */
internal abstract class Migration(val from: Int, val to: Int) {
    abstract fun migrate(db: SupportSQLiteDatabase)
}

/**
 * 1 -> 2 (Clarity 1.1): adds the per-app table and the notification ledger. Purely additive
 * (`CREATE ... IF NOT EXISTS`), so every stored day, session, unlock and sleep window survives.
 */
internal object Migration1To2 : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Schema.V2_ADDITIONS.forEach { db.execSQL(it) }
    }
}

internal object Migrations {
    /** 1 -> 2: adds per-app daily rows and the notification ledger. All existing rows stay untouched. */
    val V1_TO_V2: Migration = Migration1To2

    /** Ordered upgrade steps. */
    val ALL: List<Migration> = listOf(V1_TO_V2)

    /** Applies the chain of steps from [oldVersion] to [newVersion]; throws if a step is missing. */
    fun upgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
        var current = oldVersion
        while (current < newVersion) {
            val step = ALL.firstOrNull { it.from == current }
                ?: throw IllegalStateException("No migration from database version $current to $newVersion")
            step.migrate(db)
            current = step.to
        }
        check(current == newVersion) { "Migrations overshot: reached $current, expected $newVersion" }
    }
}
