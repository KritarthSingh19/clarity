package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.DailyStats
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import com.kritarth.clarity.domain.model.SyncResult
import com.kritarth.clarity.domain.repository.SleepRepository
import com.kritarth.clarity.domain.repository.UsageEventSource
import com.kritarth.clarity.domain.repository.UsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WidgetSnapshotProviderTest {

    private class FakeUsage(private val days: Map<LocalDate, DailyStats>) : UsageRepository {
        override fun observeDay(date: LocalDate): Flow<DailyStats> = flowOf(days[date] ?: DailyStats.empty(date))
        override fun observeRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<DailyStats>> =
            flowOf(emptyList())
        override suspend fun getSessions(fromMs: Long, toMs: Long): List<ScreenSession> = emptyList()
        override fun observeEarliestDate(): Flow<LocalDate?> = flowOf(null)
        override suspend fun sync(): SyncResult = SyncResult.Updated(0)
        override suspend fun backfill(): SyncResult = SyncResult.Updated(0)
    }

    private class FakeSleep(private val nights: Map<LocalDate, SleepWindow>) : SleepRepository {
        val queried = mutableListOf<LocalDate>()
        override fun observeSleep(nightEndingOn: LocalDate): Flow<SleepWindow?> {
            queried += nightEndingOn
            return flowOf(nights[nightEndingOn])
        }
        override fun observeSleepRange(startInclusive: LocalDate, endInclusive: LocalDate): Flow<List<SleepWindow>> =
            flowOf(emptyList())
        override suspend fun setUserSleep(nightEndingOn: LocalDate, startMs: Long, endMs: Long) = Unit
        override suspend fun clearUserSleep(nightEndingOn: LocalDate) = Unit
    }

    private class FakeSource(private val access: Boolean) : UsageEventSource {
        override fun hasUsageAccess(): Boolean = access
        override suspend fun readEvents(fromMs: Long, toMs: Long): List<RawUsageEvent> = emptyList()
    }

    private val jan2 = LocalDate.of(2025, 1, 2)

    private fun window(night: LocalDate) = SleepWindow(
        night,
        at(UTC, night.year, night.monthValue, night.dayOfMonth, 0) - 7 * HOUR_MS,
        at(UTC, night.year, night.monthValue, night.dayOfMonth, 0) + HOUR_MS,
        SleepSource.ESTIMATED,
    )

    private fun provider(
        nowMs: Long,
        zone: ZoneId = UTC,
        days: Map<LocalDate, DailyStats> = emptyMap(),
        nights: Map<LocalDate, SleepWindow> = emptyMap(),
        access: Boolean = true,
        sleepRepo: FakeSleep = FakeSleep(nights),
    ) = WidgetSnapshotProvider(FakeUsage(days), sleepRepo, FakeSource(access), { nowMs }, { zone })

    @Test
    fun emptyDay_givesZerosAndNoSleep() = runTest {
        val now = at(UTC, 2025, 1, 2, 15)
        val snap = provider(now).snapshot()
        assertEquals(jan2, snap.date)
        assertEquals(0L, snap.screenTimeMs)
        assertEquals(0, snap.unlockCount)
        assertNull(snap.lastNightSleep)
        assertEquals(now, snap.updatedAtMs)
        assertTrue(snap.hasUsageAccess)
    }

    @Test
    fun todayNumbersAndTonightsSleep_areTaken() = runTest {
        val today = DailyStats.empty(jan2).copy(screenTimeMs = 2 * HOUR_MS, unlockCount = 42)
        val sleep = window(jan2)
        val snap = provider(at(UTC, 2025, 1, 2, 15), days = mapOf(jan2 to today), nights = mapOf(jan2 to sleep))
            .snapshot()
        assertEquals(2 * HOUR_MS, snap.screenTimeMs)
        assertEquals(42, snap.unlockCount)
        assertEquals(sleep, snap.lastNightSleep)
    }

    @Test
    fun beforeEleven_withoutTodaysWindow_fallsBackToTheNightThatEndedYesterday() = runTest {
        val yesterday = jan2.minusDays(1)
        val sleep = window(yesterday)
        val snap = provider(at(UTC, 2025, 1, 2, 6), nights = mapOf(yesterday to sleep)).snapshot()
        assertEquals(sleep, snap.lastNightSleep)
    }

    @Test
    fun beforeEleven_todaysWindowWinsOverYesterdays() = runTest {
        val todays = window(jan2)
        val yesterdays = window(jan2.minusDays(1))
        val repo = FakeSleep(mapOf(jan2 to todays, jan2.minusDays(1) to yesterdays))
        val snap = provider(at(UTC, 2025, 1, 2, 10, 59), sleepRepo = repo).snapshot()
        assertEquals(todays, snap.lastNightSleep)
        assertEquals(listOf(jan2), repo.queried)
    }

    @Test
    fun atOrAfterEleven_noFallbackToYesterday() = runTest {
        val yesterday = jan2.minusDays(1)
        val repo = FakeSleep(mapOf(yesterday to window(yesterday)))
        val snap = provider(at(UTC, 2025, 1, 2, 11), sleepRepo = repo).snapshot()
        assertNull(snap.lastNightSleep)
        assertEquals(listOf(jan2), repo.queried)
    }

    @Test
    fun missingUsageAccess_isReported() = runTest {
        assertFalse(provider(at(UTC, 2025, 1, 2, 15), access = false).snapshot().hasUsageAccess)
    }

    @Test
    fun justAfterMidnight_usesTheNewLocalDay() = runTest {
        val today = DailyStats.empty(jan2).copy(unlockCount = 1)
        val snap = provider(at(UTC, 2025, 1, 2, 0, 0, 1), days = mapOf(jan2 to today)).snapshot()
        assertEquals(jan2, snap.date)
        assertEquals(1, snap.unlockCount)
    }

    @Test
    fun localDate_followsTheZone() = runTest {
        val now = at(UTC, 2025, 1, 2, 23) // 12:00 on Jan 3 in Auckland (UTC+13 in January)
        val auckland = ZoneId.of("Pacific/Auckland")
        assertEquals(jan2, provider(now, zone = UTC).snapshot().date)
        assertEquals(LocalDate.of(2025, 1, 3), provider(now, zone = auckland).snapshot().date)
    }

    @Test
    fun fallbackHour_usesLocalTime_notUtc() = runTest {
        // 11:00Z is 00:00 (before 11:00) in Auckland on Jan 3: the previous night may still be "last night".
        val auckland = ZoneId.of("Pacific/Auckland")
        val jan3 = LocalDate.of(2025, 1, 3)
        val sleep = window(jan2)
        val snap = provider(
            at(UTC, 2025, 1, 2, 11),
            zone = auckland,
            nights = mapOf(jan2 to sleep),
        ).snapshot()
        assertEquals(jan3, snap.date)
        assertEquals(sleep, snap.lastNightSleep)
    }
}
