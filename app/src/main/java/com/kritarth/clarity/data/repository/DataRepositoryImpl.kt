package com.kritarth.clarity.data.repository

import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.domain.repository.DataRepository
import com.kritarth.clarity.domain.repository.SettingsRepository
import com.kritarth.clarity.domain.usecase.CsvFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId

/**
 * CSV export, retention pruning and the full wipe.
 *
 * "Delete all data" wipes every table and then records a history floor (the current time) so the next
 * sync/backfill does not immediately re-import what the OS still remembers from before the deletion.
 */
class DataRepositoryImpl(
    private val database: ClarityDatabase,
    private val settings: SettingsRepository,
    private val csvFormatter: CsvFormatter,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : DataRepository {

    override suspend fun exportCsv(output: OutputStream): Int {
        val days = database.dailyStats.getAllDays()
        val sleep = database.sleepWindows.getAllWindows()
        return withContext(Dispatchers.IO) {
            val writer = output.bufferedWriter(Charsets.UTF_8)
            val rows = csvFormatter.write(writer, days, sleep)
            writer.flush() // the caller owns and closes [output]
            rows
        }
    }

    override suspend fun applyRetention(): Int {
        val retentionDays = settings.settings.first().retentionDays
        val z = zone()
        val today = Instant.ofEpochMilli(nowMs()).atZone(z).toLocalDate()
        return database.applyRetention(retentionDays, today, z)
    }

    override suspend fun deleteAll() {
        database.deleteAllData()
        val floor = nowMs()
        database.write { db -> database.meta.put(db, DayAggregator.META_HISTORY_FLOOR_MS, floor) }
    }
}
