package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.AppDailyRow
import com.kritarth.clarity.domain.model.BackupData
import com.kritarth.clarity.domain.model.BackupError
import com.kritarth.clarity.domain.model.BackupException
import com.kritarth.clarity.domain.model.BackupFormat
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.time.LocalDate
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class BackupCodecTest {

    private val codec = BackupCodec()
    private val d1 = LocalDate.of(2025, 1, 1)

    private fun sample(): BackupData {
        val busy = DailyStats(
            date = d1,
            unlockCount = 42,
            screenTimeMs = 5 * HOUR_MS + 17 * MINUTE_MS,
            sessionCount = 31,
            longestSessionMs = 95 * MINUTE_MS,
            hourlyScreenMs = List(24) { it * 1_000L + 7 },
            hourlyUnlocks = List(24) { it },
            wakeTimeMs = at(UTC, 2025, 1, 1, 7, 31, 12) + 345,
            isComplete = true,
        )
        return BackupData(
            createdAtMs = at(UTC, 2025, 1, 3, 20),
            dailyStats = listOf(busy, DailyStats.empty(d1.plusDays(1))),
            sessions = listOf(
                ScreenSession(at(UTC, 2025, 1, 1, 8), at(UTC, 2025, 1, 1, 8, 5)),
                ScreenSession(at(UTC, 2025, 1, 1, 9), at(UTC, 2025, 1, 1, 9)), // zero length is a valid session
            ),
            unlockTimesMs = listOf(at(UTC, 2025, 1, 1, 8), at(UTC, 2025, 1, 1, 9)),
            sleepWindows = listOf(
                SleepWindow(d1, at(UTC, 2024, 12, 31, 23), at(UTC, 2025, 1, 1, 7), SleepSource.ESTIMATED),
                SleepWindow(d1.plusDays(1), at(UTC, 2025, 1, 1, 22, 30), at(UTC, 2025, 1, 2, 6, 15), SleepSource.USER),
            ),
            appDaily = listOf(
                AppDailyRow(d1, "com.example.chat", 2 * HOUR_MS, 14),
                AppDailyRow(d1, "org.ünï.cödé.app", 0L, 3),
            ),
        )
    }

    private fun empty() = BackupData(0L, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

    private fun gzip(block: (DataOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(bytes)).use(block)
        return bytes.toByteArray()
    }

    private fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }

    private fun assertMalformed(bytes: ByteArray, codec: BackupCodec = this.codec) {
        try {
            codec.decode(bytes)
            fail("Expected a BackupException")
        } catch (e: BackupException) {
            assertEquals(BackupError.TRUNCATED_OR_MALFORMED, e.error)
        }
    }

    /** Writes a day record; [mutate] may override fields by passing different arguments. */
    private fun DataOutputStream.writeDay(
        epochDay: Long = d1.toEpochDay(),
        unlocks: Int = 1,
        screen: Long = 1L,
        sessions: Int = 1,
        longest: Long = 1L,
        hourlyScreenFirst: Long = 0L,
    ) {
        writeLong(epochDay)
        writeInt(unlocks)
        writeLong(screen)
        writeInt(sessions)
        writeLong(longest)
        writeBoolean(false)
        writeBoolean(false)
        repeat(24) { writeLong(if (it == 0) hourlyScreenFirst else 0L) }
        repeat(24) { writeInt(0) }
    }

    // ---- round trips ----

    @Test
    fun roundTrip_preservesEverything() {
        val data = sample()
        assertEquals(data, codec.decode(codec.encode(data)))
    }

    @Test
    fun roundTrip_emptyBackup() {
        assertEquals(empty(), codec.decode(codec.encode(empty())))
    }

    @Test
    fun roundTrip_nullWakeTimeAndIncompleteFlagsStayAsTheyWere() {
        val decoded = codec.decode(codec.encode(sample()))
        assertNull(decoded.dailyStats[1].wakeTimeMs)
        assertEquals(false, decoded.dailyStats[1].isComplete)
        assertEquals(true, decoded.dailyStats[0].isComplete)
        assertEquals(sample().dailyStats[0].wakeTimeMs, decoded.dailyStats[0].wakeTimeMs)
    }

    @Test
    fun roundTrip_keepsUserCorrectionsDistinctFromEstimates() {
        val decoded = codec.decode(codec.encode(sample()))
        assertEquals(listOf(SleepSource.ESTIMATED, SleepSource.USER), decoded.sleepWindows.map { it.source })
    }

    @Test
    fun roundTrip_aYearOfHistory() {
        val days = (0 until 365).map { n ->
            DailyStats.empty(d1.plusDays(n.toLong())).copy(unlockCount = n, screenTimeMs = n * MINUTE_MS, sessionCount = 1)
        }
        val sessions = (0 until 5_000).map { ScreenSession(it * 1_000L, it * 1_000L + 500) }
        val data = empty().copy(dailyStats = days, sessions = sessions, unlockTimesMs = sessions.map { it.startMs })
        assertEquals(data, codec.decode(codec.encode(data)))
    }

    @Test
    fun roundTrip_veryLongSessionAndExtremeValues() {
        val data = empty().copy(
            sessions = listOf(ScreenSession(0L, Long.MAX_VALUE)),
            dailyStats = listOf(DailyStats.empty(d1).copy(longestSessionMs = Long.MAX_VALUE, unlockCount = Int.MAX_VALUE)),
        )
        assertEquals(data, codec.decode(codec.encode(data)))
    }

    @Test
    fun encodingIsDeterministic_forTheSameData() {
        assertTrue(codec.encode(sample()).contentEquals(codec.encode(sample())))
    }

    // ---- summary and file name ----

    @Test
    fun summary_describesWhatIsInTheBackup() {
        val summary = sample().summary()
        assertEquals(BackupFormat.VERSION, summary.formatVersion)
        assertEquals(2, summary.dayCount)
        assertEquals(d1, summary.firstDate)
        assertEquals(d1.plusDays(1), summary.lastDate)
        assertEquals(2, summary.sleepWindowCount)
        assertEquals(2, summary.appRowCount)
        assertEquals(sample().createdAtMs, summary.createdAtMs)
    }

    @Test
    fun summary_ofAnEmptyBackup_hasNoDateRange() {
        val summary = empty().summary()
        assertEquals(0, summary.dayCount)
        assertNull(summary.firstDate)
        assertNull(summary.lastDate)
    }

    @Test
    fun suggestedFileName_usesTheDateAndExtension() {
        assertEquals("clarity-2026-12-07.clarityback", BackupFormat.suggestedFileName(LocalDate.of(2026, 12, 7)))
    }

    // ---- hostile or damaged input ----

    @Test
    fun notGzip_isMalformed() {
        assertMalformed("this is not a backup".toByteArray())
        assertMalformed(ByteArray(0))
    }

    @Test
    fun truncatedPayload_isMalformed() {
        val bytes = codec.encode(sample())
        assertMalformed(bytes.copyOf(bytes.size / 2))
        assertMalformed(bytes.copyOf(bytes.size - 3))
    }

    @Test
    fun trailingBytesAfterTheLastSection_areRejected() {
        val plain = gunzip(codec.encode(sample()))
        val withTrailer = gzip { it.write(plain); it.writeByte(7) }
        assertMalformed(withTrailer)
    }

    @Test
    fun payloadEndingEarlyInsideASection_isMalformed() {
        val plain = gunzip(codec.encode(sample()))
        assertMalformed(gzip { it.write(plain, 0, plain.size - 5) })
    }

    @Test
    fun decompressedSizeLimit_stopsDecompressionBombs() {
        val tiny = BackupCodec(maxPlaintextBytes = 16)
        assertMalformed(codec.encode(sample()), tiny)
        // A payload within the limit still decodes.
        val limit = gunzip(codec.encode(empty())).size.toLong()
        assertEquals(empty(), BackupCodec(maxPlaintextBytes = limit).decode(codec.encode(empty())))
    }

    @Test
    fun negativeOrOversizedSectionCounts_areRejected() {
        assertMalformed(gzip { it.writeLong(0); it.writeInt(-1) })
        assertMalformed(gzip { it.writeLong(0); it.writeInt(BackupCodec.MAX_COUNT + 1) })
        assertMalformed(gzip { it.writeLong(0); it.writeInt(Int.MAX_VALUE) })
    }

    private fun DataOutputStream.writeEmptySections(count: Int) = repeat(count) { writeInt(0) }

    @Test
    fun validHandWrittenPayload_decodes() {
        val bytes = gzip {
            it.writeLong(99L)
            it.writeInt(1)
            it.writeDay()
            it.writeEmptySections(4)
        }
        val data = codec.decode(bytes)
        assertEquals(99L, data.createdAtMs)
        assertEquals(1, data.dailyStats.single().unlockCount)
    }

    @Test
    fun negativeDailyValues_areRejected() {
        fun payload(day: DataOutputStream.() -> Unit) = gzip {
            it.writeLong(0)
            it.writeInt(1)
            it.day()
            it.writeEmptySections(4)
        }
        assertMalformed(payload { writeDay(unlocks = -1) })
        assertMalformed(payload { writeDay(screen = -1L) })
        assertMalformed(payload { writeDay(sessions = -1) })
        assertMalformed(payload { writeDay(longest = -1L) })
        assertMalformed(payload { writeDay(hourlyScreenFirst = -1L) })
    }

    @Test
    fun impossibleDate_isRejected() {
        val bytes = gzip {
            it.writeLong(0)
            it.writeInt(1)
            it.writeDay(epochDay = Long.MAX_VALUE)
            it.writeEmptySections(4)
        }
        assertMalformed(bytes)
    }

    @Test
    fun sleepWindowEndingBeforeItStarts_isRejected() {
        val bytes = gzip {
            it.writeLong(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(1)
            it.writeLong(d1.toEpochDay())
            it.writeLong(2_000L)
            it.writeLong(1_000L)
            it.writeByte(0)
            it.writeInt(0)
        }
        assertMalformed(bytes)
    }

    @Test
    fun unknownSleepSource_isRejected() {
        val bytes = gzip {
            it.writeLong(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(1)
            it.writeLong(d1.toEpochDay())
            it.writeLong(1_000L)
            it.writeLong(2_000L)
            it.writeByte(9)
            it.writeInt(0)
        }
        assertMalformed(bytes)
    }

    @Test
    fun invalidSession_endBeforeStart_isRejected() {
        val bytes = gzip {
            it.writeLong(0)
            it.writeInt(0)
            it.writeInt(1)
            it.writeLong(5_000L)
            it.writeLong(4_000L)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(0)
        }
        assertMalformed(bytes)
    }

    @Test
    fun invalidAppRows_areRejected() {
        fun payload(pkg: String, foreground: Long, first: Int) = gzip {
            it.writeLong(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(0)
            it.writeInt(1)
            it.writeLong(d1.toEpochDay())
            it.writeUTF(pkg)
            it.writeLong(foreground)
            it.writeInt(first)
        }
        assertMalformed(payload("   ", 1L, 1))
        assertMalformed(payload("com.a", -1L, 1))
        assertMalformed(payload("com.a", 1L, -1))
        assertEquals("com.a", codec.decode(payload("com.a", 1L, 1)).appDaily.single().packageName)
    }
}
