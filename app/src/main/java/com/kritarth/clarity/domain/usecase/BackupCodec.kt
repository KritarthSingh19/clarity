package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.AppDailyRow
import com.kritarth.clarity.domain.model.BackupData
import com.kritarth.clarity.domain.model.BackupError
import com.kritarth.clarity.domain.model.BackupException
import com.kritarth.clarity.domain.model.BackupFormat
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.DateTimeException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * [BackupData] <-> bytes (the plaintext that BackupCrypto encrypts). Pure Kotlin / JDK only.
 *
 * Layout: GZIP of a [DataOutputStream] stream, big-endian, sections in this order, each a count followed by
 * fixed-width fields (strings use `writeUTF`):
 *
 * 1. `createdAtMs` (long)
 * 2. daily stats: epochDay, unlocks, screenMs, sessions, longestMs, hasWake (bool) [+ wakeMs], complete (bool),
 *    24 x hourly screen ms (long), 24 x hourly unlocks (int)
 * 3. sessions: startMs, endMs
 * 4. unlocks: tsMs
 * 5. sleep windows: nightEpochDay, startMs, endMs, source (byte: 0 estimated, 1 user)
 * 6. app daily rows: epochDay, packageName, foregroundMs, firstAfterUnlock
 *
 * Decoding is defensive because the input is a user-supplied file: counts are capped at [MAX_COUNT], the
 * decompressed size at [BackupFormat.MAX_PLAINTEXT_BYTES], values are range-checked and trailing bytes are an
 * error. Every problem becomes a [BackupException] with [BackupError.TRUNCATED_OR_MALFORMED].
 */
class BackupCodec(private val maxPlaintextBytes: Long = BackupFormat.MAX_PLAINTEXT_BYTES) {

    fun encode(data: BackupData): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(bytes)).use { out ->
            out.writeLong(data.createdAtMs)

            out.writeInt(data.dailyStats.size)
            data.dailyStats.forEach { d ->
                out.writeLong(d.date.toEpochDay())
                out.writeInt(d.unlockCount)
                out.writeLong(d.screenTimeMs)
                out.writeInt(d.sessionCount)
                out.writeLong(d.longestSessionMs)
                out.writeBoolean(d.wakeTimeMs != null)
                if (d.wakeTimeMs != null) out.writeLong(d.wakeTimeMs)
                out.writeBoolean(d.isComplete)
                d.hourlyScreenMs.forEach { out.writeLong(it) }
                d.hourlyUnlocks.forEach { out.writeInt(it) }
            }

            out.writeInt(data.sessions.size)
            data.sessions.forEach {
                out.writeLong(it.startMs)
                out.writeLong(it.endMs)
            }

            out.writeInt(data.unlockTimesMs.size)
            data.unlockTimesMs.forEach { out.writeLong(it) }

            out.writeInt(data.sleepWindows.size)
            data.sleepWindows.forEach {
                out.writeLong(it.nightEndingOn.toEpochDay())
                out.writeLong(it.startMs)
                out.writeLong(it.endMs)
                out.writeByte(if (it.source == SleepSource.USER) SOURCE_USER else SOURCE_ESTIMATED)
            }

            out.writeInt(data.appDaily.size)
            data.appDaily.forEach {
                out.writeLong(it.date.toEpochDay())
                out.writeUTF(it.packageName)
                out.writeLong(it.foregroundMs)
                out.writeInt(it.firstAfterUnlockCount)
            }
        }
        return bytes.toByteArray()
    }

    /** @throws BackupException [BackupError.TRUNCATED_OR_MALFORMED] for anything that is not a valid payload. */
    fun decode(bytes: ByteArray): BackupData {
        try {
            val limited = LimitedInputStream(GZIPInputStream(ByteArrayInputStream(bytes)), maxPlaintextBytes)
            DataInputStream(limited.buffered()).use { input ->
                val data = readAll(input)
                if (input.read() != -1) malformed("Unexpected data after the last section")
                return data
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: EOFException) {
            throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, "Backup payload ended early", e)
        } catch (e: IOException) {
            throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, "Backup payload is not readable", e)
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, "Backup payload holds invalid values", e)
        } catch (e: DateTimeException) {
            throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, "Backup payload holds an invalid date", e)
        }
    }

    private fun readAll(input: DataInputStream): BackupData {
        val createdAt = input.readLong()
        val days = readSection(input) { readDay(input) }
        val sessions = readSection(input) { ScreenSession(input.readLong(), input.readLong()) }
        val unlocks = readSection(input) { input.readLong() }
        val sleep = readSection(input) { readSleep(input) }
        val apps = readSection(input) {
            val date = LocalDate.ofEpochDay(input.readLong())
            val pkg = input.readUTF()
            val foreground = input.readLong()
            val first = input.readInt()
            if (pkg.isBlank() || foreground < 0 || first < 0) malformed("Invalid app row")
            AppDailyRow(date, pkg, foreground, first)
        }
        return BackupData(createdAt, days, sessions, unlocks, sleep, apps)
    }

    private fun readDay(input: DataInputStream): DailyStats {
        val date = LocalDate.ofEpochDay(input.readLong())
        val unlocks = input.readInt()
        val screen = input.readLong()
        val sessions = input.readInt()
        val longest = input.readLong()
        val wake = if (input.readBoolean()) input.readLong() else null
        val complete = input.readBoolean()
        val hourlyScreen = List(DailyStats.HOURS_PER_DAY) { input.readLong() }
        val hourlyUnlocks = List(DailyStats.HOURS_PER_DAY) { input.readInt() }
        if (unlocks < 0 || screen < 0 || sessions < 0 || longest < 0 ||
            hourlyScreen.any { it < 0 } || hourlyUnlocks.any { it < 0 }
        ) {
            malformed("Invalid daily statistics")
        }
        return DailyStats(date, unlocks, screen, sessions, longest, hourlyScreen, hourlyUnlocks, wake, complete)
    }

    private fun readSleep(input: DataInputStream): SleepWindow {
        val night = LocalDate.ofEpochDay(input.readLong())
        val start = input.readLong()
        val end = input.readLong()
        val source = when (input.readByte().toInt()) {
            SOURCE_ESTIMATED -> SleepSource.ESTIMATED
            SOURCE_USER -> SleepSource.USER
            else -> malformed("Unknown sleep source")
        }
        return SleepWindow(night, start, end, source)
    }

    private inline fun <T> readSection(input: DataInputStream, readItem: () -> T): List<T> {
        val count = input.readInt()
        if (count < 0 || count > MAX_COUNT) malformed("Section size $count is out of range")
        val out = ArrayList<T>(minOf(count, INITIAL_CAPACITY_CAP))
        repeat(count) { out.add(readItem()) }
        return out
    }

    private fun malformed(reason: String): Nothing =
        throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, reason)

    /** Fails with a [BackupException] once more than [limit] bytes have been read (decompression-bomb guard). */
    private class LimitedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private var count = 0L

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) add(1)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) add(n.toLong())
            return n
        }

        private fun add(n: Long) {
            count += n
            if (count > limit) {
                throw BackupException(BackupError.TRUNCATED_OR_MALFORMED, "Backup payload is larger than allowed")
            }
        }
    }

    companion object {
        const val MAX_COUNT = 5_000_000
        private const val INITIAL_CAPACITY_CAP = 4_096
        private const val SOURCE_ESTIMATED = 0
        private const val SOURCE_USER = 1
    }
}
