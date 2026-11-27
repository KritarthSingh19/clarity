package com.kritarth.clarity.data.db

import androidx.sqlite.db.SupportSQLiteDatabase

/** Table and column names of the Clarity database (schema version 1, see docs/ARCHITECTURE.md section 9). */
internal object Schema {
    const val VERSION = 1

    const val SESSION_TABLE = "screen_session"
    const val DAILY_TABLE = "daily_stats"
    const val UNLOCK_TABLE = "unlock"
    const val SLEEP_TABLE = "sleep_window"
    const val META_TABLE = "meta"

    /** All tables, used by wipe operations. */
    val ALL_TABLES: List<String> = listOf(SESSION_TABLE, DAILY_TABLE, UNLOCK_TABLE, SLEEP_TABLE, META_TABLE)

    /** Sleep source column values. */
    const val SOURCE_ESTIMATED = 0
    const val SOURCE_USER = 1

    /** Meta key holding the last synced event timestamp (epoch millis). */
    const val META_SYNC_CURSOR_MS = "sync_cursor_ms"

    val CREATE_STATEMENTS: List<String> = listOf(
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

internal object Migrations {
    /** Ordered upgrade steps. Empty while the schema is at version 1. */
    val ALL: List<Migration> = emptyList()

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
