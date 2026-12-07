package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.AppEventType
import com.kritarth.clarity.domain.model.AppUsageEntry
import com.kritarth.clarity.domain.model.RawAppEvent
import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.UsageEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AppUsageCalculatorTest {

    private val calc = AppUsageCalculator({ UTC })
    private val jan6 = LocalDate.of(2025, 1, 6)

    /** 2025-01-06 at [h]:[m]:[s] UTC. */
    private fun t(h: Int, m: Int = 0, s: Int = 0) = at(UTC, 2025, 1, 6, h, m, s)

    private fun ev(type: UsageEventType, ts: Long) = RawUsageEvent(type, ts)
    private fun screenOn(ts: Long) = ev(UsageEventType.SCREEN_INTERACTIVE, ts)
    private fun screenOff(ts: Long) = ev(UsageEventType.SCREEN_NON_INTERACTIVE, ts)
    private fun unlock(ts: Long) = ev(UsageEventType.KEYGUARD_HIDDEN, ts)
    private fun fg(pkg: String, ts: Long) = RawAppEvent(AppEventType.FOREGROUND, ts, pkg)
    private fun bg(pkg: String, ts: Long) = RawAppEvent(AppEventType.BACKGROUND, ts, pkg)

    private fun run(
        apps: List<RawAppEvent>,
        usage: List<RawUsageEvent>,
        windowEnd: Long,
        launchers: Set<String> = emptySet(),
        calculator: AppUsageCalculator = calc,
    ) = calculator.compute(apps, usage, launchers, windowEnd)

    // ---- basics ----

    @Test
    fun noEvents_giveNoRows() {
        assertTrue(run(emptyList(), emptyList(), t(12)).isEmpty())
    }

    @Test
    fun oneApp_getsItsForegroundTime_andTheUnlockItFollowed() {
        val result = run(
            apps = listOf(fg("com.a", t(10, 0, 5)), bg("com.a", t(10, 10, 5))),
            usage = listOf(screenOn(t(10)), unlock(t(10, 0, 2)), screenOff(t(10, 30))),
            windowEnd = t(11),
        )
        assertEquals(1, result.size)
        assertEquals(jan6, result[0].date)
        assertEquals(listOf(AppUsageEntry("com.a", 10 * MINUTE_MS, 1)), result[0].apps)
        assertEquals(10 * MINUTE_MS, result[0].totalForegroundMs)
    }

    @Test
    fun appsAreOrderedByTimeThenPackageName() {
        val result = run(
            apps = listOf(
                fg("com.b", t(10, 0)), bg("com.b", t(10, 5)),
                fg("com.a", t(10, 5)), bg("com.a", t(10, 10)),
                fg("com.c", t(10, 10)), bg("com.c", t(10, 30)),
            ),
            usage = listOf(screenOn(t(10)), screenOff(t(11))),
            windowEnd = t(12),
        )
        assertEquals(listOf("com.c", "com.a", "com.b"), result.single().apps.map { it.packageName })
    }

    @Test
    fun unsortedAppEvents_areSortedFirst() {
        val result = run(
            apps = listOf(bg("com.a", t(10, 10)), fg("com.a", t(10, 0))),
            usage = listOf(screenOn(t(10)), screenOff(t(11))),
            windowEnd = t(12),
        )
        assertEquals(10 * MINUTE_MS, result.single().apps.single().foregroundMs)
    }

    // ---- launcher ----

    @Test
    fun launcherPackages_areIgnoredEntirely_andNeverTakeTheUnlockAttribution() {
        val result = run(
            apps = listOf(
                fg("com.home", t(10, 0, 3)), bg("com.home", t(10, 0, 4)),
                fg("com.a", t(10, 0, 10)), bg("com.a", t(10, 5, 10)),
            ),
            usage = listOf(screenOn(t(10)), unlock(t(10, 0, 2)), screenOff(t(10, 30))),
            windowEnd = t(11),
            launchers = setOf("com.home"),
        )
        assertEquals(listOf(AppUsageEntry("com.a", 5 * MINUTE_MS, 1)), result.single().apps)
    }

    // ---- first app after unlock ----

    @Test
    fun attributionWindow_isInclusiveAtSixtySeconds_butNotBeyond() {
        val usage = listOf(screenOn(t(10)), unlock(t(10)), screenOff(t(10, 30)))
        val atLimit = run(listOf(fg("com.a", t(10, 1)), bg("com.a", t(10, 2))), usage, t(11))
        assertEquals(1, atLimit.single().apps.single().firstAfterUnlockCount)

        val tooLate = run(listOf(fg("com.a", t(10, 1, 1)), bg("com.a", t(10, 2))), usage, t(11))
        val entry = tooLate.single().apps.single()
        assertEquals(0, entry.firstAfterUnlockCount)
        assertEquals(59 * 1000L, entry.foregroundMs) // still counted as foreground time
    }

    @Test
    fun customAttributionWindow_isUsed() {
        val tight = AppUsageCalculator({ UTC }, attributionWindowMs = 5_000L)
        val usage = listOf(screenOn(t(10)), unlock(t(10)), screenOff(t(10, 30)))
        val apps = listOf(fg("com.a", t(10, 0, 6)), bg("com.a", t(10, 1)))
        assertEquals(0, run(apps, usage, t(11), calculator = tight).single().apps.single().firstAfterUnlockCount)
        assertEquals(1, run(apps, usage, t(11)).single().apps.single().firstAfterUnlockCount)
    }

    @Test
    fun attributionWindow_mustBePositive() {
        assertThrows(IllegalArgumentException::class.java) { AppUsageCalculator({ UTC }, attributionWindowMs = 0L) }
    }

    @Test
    fun anAppOpenedBeforeTheUnlock_isNotTheFirstAppAfterIt() {
        val result = run(
            apps = listOf(
                fg("com.a", t(9, 59, 59)), bg("com.a", t(10, 0, 5)),
                fg("com.b", t(10, 0, 10)), bg("com.b", t(10, 1)),
            ),
            usage = listOf(screenOn(t(9, 59)), unlock(t(10, 0, 2)), screenOff(t(10, 30))),
            windowEnd = t(11),
        )
        val byPackage = result.single().apps.associateBy { it.packageName }
        assertEquals(0, byPackage.getValue("com.a").firstAfterUnlockCount)
        assertEquals(1, byPackage.getValue("com.b").firstAfterUnlockCount)
    }

    @Test
    fun onlyTheFirstAppOfEachUnlockCounts_andEachUnlockIsCounted() {
        val result = run(
            apps = listOf(
                fg("com.a", t(10, 0, 5)), bg("com.a", t(10, 1)),
                fg("com.b", t(10, 1, 10)), bg("com.b", t(10, 2)),
                fg("com.b", t(12, 0, 5)), bg("com.b", t(12, 1)),
            ),
            usage = listOf(
                screenOn(t(10)), unlock(t(10)), screenOff(t(10, 30)),
                screenOn(t(12)), unlock(t(12)), screenOff(t(12, 30)),
            ),
            windowEnd = t(13),
        )
        val byPackage = result.single().apps.associateBy { it.packageName }
        assertEquals(1, byPackage.getValue("com.a").firstAfterUnlockCount)
        assertEquals(1, byPackage.getValue("com.b").firstAfterUnlockCount)
    }

    @Test
    fun unlocksCloserThanTheDedupWindow_countOnce() {
        val result = run(
            apps = listOf(fg("com.a", t(10, 0, 5)), bg("com.a", t(10, 1))),
            usage = listOf(screenOn(t(10)), unlock(t(10, 0, 2)), unlock(t(10, 0, 2) + 500), screenOff(t(10, 30))),
            windowEnd = t(11),
        )
        assertEquals(1, result.single().apps.single().firstAfterUnlockCount)
    }

    @Test
    fun unlockWithoutAnyApp_isNotAttributed_andCreatesNoRow() {
        val result = run(emptyList(), listOf(screenOn(t(10)), unlock(t(10)), screenOff(t(10, 5))), t(11))
        assertTrue(result.isEmpty())
    }

    @Test
    fun unlockJustBeforeMidnight_belongsToItsOwnDay_evenIfTheAppOpensAfterMidnight() {
        val jan7 = LocalDate.of(2025, 1, 7)
        val result = run(
            apps = listOf(fg("com.a", at(UTC, 2025, 1, 7, 0, 0, 20)), bg("com.a", at(UTC, 2025, 1, 7, 0, 5, 20))),
            usage = listOf(screenOn(t(23, 59)), unlock(t(23, 59, 50)), screenOff(at(UTC, 2025, 1, 7, 0, 10))),
            windowEnd = at(UTC, 2025, 1, 7, 1),
        )
        assertEquals(listOf(jan6, jan7), result.map { it.date })
        assertEquals(listOf(AppUsageEntry("com.a", 0L, 1)), result[0].apps)
        assertEquals(listOf(AppUsageEntry("com.a", 5 * MINUTE_MS, 0)), result[1].apps)
    }

    // ---- foreground time rules ----

    @Test
    fun foregroundIsLimitedToTheScreenOnSession() {
        val result = run(
            apps = listOf(fg("com.a", t(10))), // never reports a BACKGROUND
            usage = listOf(screenOn(t(10)), screenOff(t(10, 5))),
            windowEnd = t(12),
        )
        assertEquals(5 * MINUTE_MS, result.single().apps.single().foregroundMs)
    }

    @Test
    fun anIntervalSpanningTwoScreenSessions_onlyCountsTheFirst() {
        val result = run(
            apps = listOf(fg("com.a", t(10))),
            usage = listOf(screenOn(t(10)), screenOff(t(10, 5)), screenOn(t(10, 20)), screenOff(t(10, 30))),
            windowEnd = t(11),
        )
        assertEquals(5 * MINUTE_MS, result.single().apps.single().foregroundMs)
    }

    @Test
    fun openIntervalWithTheScreenStillOn_endsAtTheWindowEnd() {
        val result = run(
            apps = listOf(fg("com.a", t(10))),
            usage = listOf(screenOn(t(10))),
            windowEnd = t(10, 45),
        )
        assertEquals(45 * MINUTE_MS, result.single().apps.single().foregroundMs)
    }

    @Test
    fun foregroundWithoutAnyScreenEvents_isNotInvented() {
        val result = run(listOf(fg("com.a", t(10)), bg("com.a", t(10, 30))), emptyList(), t(12))
        assertTrue(result.isEmpty())
    }

    @Test
    fun backgroundWithoutForeground_isIgnored() {
        val result = run(listOf(bg("com.a", t(10, 5))), listOf(screenOn(t(10)), screenOff(t(11))), t(12))
        assertTrue(result.isEmpty())
    }

    @Test
    fun zeroLengthInterval_isDropped() {
        val result = run(listOf(fg("com.a", t(10)), bg("com.a", t(10))), listOf(screenOn(t(9)), screenOff(t(11))), t(12))
        assertTrue(result.isEmpty())
    }

    @Test
    fun repeatedForegroundForTheSamePackage_keepsTheEarliestStart() {
        val result = run(
            apps = listOf(fg("com.a", t(10)), fg("com.a", t(10, 5)), bg("com.a", t(10, 10))),
            usage = listOf(screenOn(t(10)), screenOff(t(11))),
            windowEnd = t(12),
        )
        assertEquals(10 * MINUTE_MS, result.single().apps.single().foregroundMs)
    }

    @Test
    fun reopeningAnApp_addsUpItsIntervals() {
        val result = run(
            apps = listOf(
                fg("com.a", t(10)), bg("com.a", t(10, 5)),
                fg("com.a", t(10, 20)), bg("com.a", t(10, 27)),
            ),
            usage = listOf(screenOn(t(10)), screenOff(t(11))),
            windowEnd = t(12),
        )
        assertEquals(12 * MINUTE_MS, result.single().apps.single().foregroundMs)
    }

    // ---- midnight, long sessions and DST ----

    @Test
    fun anIntervalAcrossMidnight_isSplitBetweenTheTwoDays() {
        val result = run(
            apps = listOf(fg("com.a", t(23, 55)), bg("com.a", at(UTC, 2025, 1, 7, 0, 10))),
            usage = listOf(screenOn(t(23, 50)), screenOff(at(UTC, 2025, 1, 7, 0, 20))),
            windowEnd = at(UTC, 2025, 1, 7, 1),
        )
        assertEquals(listOf(jan6, LocalDate.of(2025, 1, 7)), result.map { it.date })
        assertEquals(5 * MINUTE_MS, result[0].apps.single().foregroundMs)
        assertEquals(10 * MINUTE_MS, result[1].apps.single().foregroundMs)
    }

    @Test
    fun aVeryLongSession_isSplitOverEveryDayItTouches() {
        val start = at(UTC, 2025, 1, 1, 20)
        val result = run(
            apps = listOf(fg("com.a", start)),
            usage = listOf(screenOn(start)),
            windowEnd = at(UTC, 2025, 1, 4, 4),
        )
        assertEquals(
            listOf(4 * HOUR_MS, 24 * HOUR_MS, 24 * HOUR_MS, 4 * HOUR_MS),
            result.map { it.apps.single().foregroundMs },
        )
        assertEquals(
            listOf(1, 2, 3, 4).map { LocalDate.of(2025, 1, it) },
            result.map { it.date },
        )
    }

    @Test
    fun anIntervalAcrossSpringForward_countsRealTimeAndSplitsAtLocalMidnight() {
        val ny = AppUsageCalculator({ NEW_YORK })
        val result = run(
            apps = listOf(fg("com.a", at(NEW_YORK, 2025, 3, 8, 23)), bg("com.a", at(NEW_YORK, 2025, 3, 9, 4))),
            usage = listOf(screenOn(at(NEW_YORK, 2025, 3, 8, 22)), screenOff(at(NEW_YORK, 2025, 3, 9, 5))),
            windowEnd = at(NEW_YORK, 2025, 3, 9, 6),
            calculator = ny,
        )
        assertEquals(listOf(LocalDate.of(2025, 3, 8), LocalDate.of(2025, 3, 9)), result.map { it.date })
        assertEquals(HOUR_MS, result[0].apps.single().foregroundMs)
        assertEquals(3 * HOUR_MS, result[1].apps.single().foregroundMs) // 00:00 EST -> 04:00 EDT
    }

    @Test
    fun anIntervalInsideTheSkippedHour_isOneRealHour() {
        val ny = AppUsageCalculator({ NEW_YORK })
        val result = run(
            apps = listOf(fg("com.a", at(NEW_YORK, 2025, 3, 9, 1, 30)), bg("com.a", at(NEW_YORK, 2025, 3, 9, 3, 30))),
            usage = listOf(screenOn(at(NEW_YORK, 2025, 3, 9, 1)), screenOff(at(NEW_YORK, 2025, 3, 9, 4))),
            windowEnd = at(NEW_YORK, 2025, 3, 9, 5),
            calculator = ny,
        )
        assertEquals(HOUR_MS, result.single().apps.single().foregroundMs)
    }

    @Test
    fun theLocalDayAnAppBelongsTo_followsTheDeviceZone() {
        val early = at(UTC, 2025, 1, 7, 3, 0) // 22:00 on the 6th in New York, the 7th in UTC
        val apps = listOf(fg("com.a", early), bg("com.a", early + 10 * MINUTE_MS))
        val usage = listOf(screenOn(early - MINUTE_MS), screenOff(early + HOUR_MS))
        assertEquals(LocalDate.of(2025, 1, 7), run(apps, usage, early + 2 * HOUR_MS).single().date)
        val inNy = run(apps, usage, early + 2 * HOUR_MS, calculator = AppUsageCalculator({ NEW_YORK }))
        assertEquals(LocalDate.of(2025, 1, 6), inNy.single().date)
    }

    @Test
    fun daysAreAscending_andOnlyDaysWithEntriesAppear() {
        val result = run(
            apps = listOf(
                fg("com.a", at(UTC, 2025, 1, 8, 10)), bg("com.a", at(UTC, 2025, 1, 8, 11)),
                fg("com.a", at(UTC, 2025, 1, 6, 10)), bg("com.a", at(UTC, 2025, 1, 6, 11)),
            ),
            usage = listOf(
                screenOn(at(UTC, 2025, 1, 6, 9)), screenOff(at(UTC, 2025, 1, 6, 12)),
                screenOn(at(UTC, 2025, 1, 8, 9)), screenOff(at(UTC, 2025, 1, 8, 12)),
            ),
            windowEnd = at(UTC, 2025, 1, 9),
        )
        assertEquals(listOf(LocalDate.of(2025, 1, 6), LocalDate.of(2025, 1, 8)), result.map { it.date })
    }
}
