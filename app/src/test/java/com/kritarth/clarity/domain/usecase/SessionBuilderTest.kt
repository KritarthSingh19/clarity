package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.domain.model.RawUsageEvent
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.UsageEventType
import com.kritarth.clarity.domain.model.UsageEventType.DEVICE_SHUTDOWN
import com.kritarth.clarity.domain.model.UsageEventType.DEVICE_STARTUP
import com.kritarth.clarity.domain.model.UsageEventType.KEYGUARD_HIDDEN
import com.kritarth.clarity.domain.model.UsageEventType.KEYGUARD_SHOWN
import com.kritarth.clarity.domain.model.UsageEventType.SCREEN_INTERACTIVE
import com.kritarth.clarity.domain.model.UsageEventType.SCREEN_NON_INTERACTIVE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionBuilderTest {

    private val builder = SessionBuilder()

    private fun e(type: UsageEventType, ts: Long) = RawUsageEvent(type, ts)

    @Test
    fun noEvents_givesNoSessionsAndNoUnlocks() {
        val result = builder.build(emptyList(), windowEndMs = 10_000L)
        assertTrue(result.sessions.isEmpty())
        assertTrue(result.unlockTimestampsMs.isEmpty())
    }

    @Test
    fun onThenOff_makesOneSession() {
        val result = builder.build(
            listOf(e(SCREEN_INTERACTIVE, 1_000), e(SCREEN_NON_INTERACTIVE, 5_000)),
            windowEndMs = 10_000L,
        )
        assertEquals(listOf(ScreenSession(1_000, 5_000)), result.sessions)
    }

    @Test
    fun repeatedScreenOn_whileOpen_isIgnored() {
        val result = builder.build(
            listOf(
                e(SCREEN_INTERACTIVE, 1_000),
                e(SCREEN_INTERACTIVE, 2_000),
                e(SCREEN_NON_INTERACTIVE, 5_000),
            ),
            windowEndMs = 10_000L,
        )
        assertEquals(listOf(ScreenSession(1_000, 5_000)), result.sessions)
    }

    @Test
    fun screenOffWithoutOpenSession_isIgnored_nothingIsInvented() {
        val result = builder.build(
            listOf(e(SCREEN_NON_INTERACTIVE, 500), e(SCREEN_INTERACTIVE, 1_000), e(SCREEN_NON_INTERACTIVE, 2_000)),
            windowEndMs = 10_000L,
        )
        assertEquals(listOf(ScreenSession(1_000, 2_000)), result.sessions)
    }

    @Test
    fun missingScreenOff_sessionEndsAtWindowEnd() {
        val result = builder.build(listOf(e(SCREEN_INTERACTIVE, 4_000)), windowEndMs = 9_000L)
        assertEquals(listOf(ScreenSession(4_000, 9_000)), result.sessions)
    }

    @Test
    fun openSession_windowEndNotAfterStart_isDropped() {
        val result = builder.build(listOf(e(SCREEN_INTERACTIVE, 4_000)), windowEndMs = 4_000L)
        assertTrue(result.sessions.isEmpty())
        val before = builder.build(listOf(e(SCREEN_INTERACTIVE, 4_000)), windowEndMs = 1_000L)
        assertTrue(before.sessions.isEmpty())
    }

    @Test
    fun shutdown_closesOpenSession() {
        val result = builder.build(
            listOf(e(SCREEN_INTERACTIVE, 1_000), e(DEVICE_SHUTDOWN, 3_000), e(SCREEN_INTERACTIVE, 8_000)),
            windowEndMs = 9_000L,
        )
        assertEquals(listOf(ScreenSession(1_000, 3_000), ScreenSession(8_000, 9_000)), result.sessions)
    }

    @Test
    fun startup_closesOpenSession() {
        val result = builder.build(
            listOf(e(SCREEN_INTERACTIVE, 1_000), e(DEVICE_STARTUP, 2_500)),
            windowEndMs = 9_000L,
        )
        assertEquals(listOf(ScreenSession(1_000, 2_500)), result.sessions)
    }

    @Test
    fun zeroLengthSession_isDropped() {
        val result = builder.build(
            listOf(e(SCREEN_INTERACTIVE, 1_000), e(SCREEN_NON_INTERACTIVE, 1_000)),
            windowEndMs = 9_000L,
        )
        assertTrue(result.sessions.isEmpty())
    }

    @Test
    fun unsortedInput_isOrderedByTimestamp() {
        val result = builder.build(
            listOf(
                e(SCREEN_NON_INTERACTIVE, 5_000),
                e(SCREEN_INTERACTIVE, 6_000),
                e(SCREEN_INTERACTIVE, 1_000),
                e(SCREEN_NON_INTERACTIVE, 7_000),
            ),
            windowEndMs = 9_000L,
        )
        assertEquals(listOf(ScreenSession(1_000, 5_000), ScreenSession(6_000, 7_000)), result.sessions)
    }

    @Test
    fun sessions_areAscendingAndNeverOverlap() {
        val events = (0 until 50).flatMap { i ->
            listOf(e(SCREEN_INTERACTIVE, i * 1_000L), e(SCREEN_NON_INTERACTIVE, i * 1_000L + 400))
        }
        val sessions = builder.build(events.shuffled(java.util.Random(7)), windowEndMs = 100_000L).sessions
        assertEquals(50, sessions.size)
        sessions.zipWithNext().forEach { (a, b) -> assertTrue(a.endMs <= b.startMs) }
    }

    @Test
    fun veryLongSession_acrossDaysIsKeptWhole() {
        val start = 1_000L
        val end = start + 40L * 60 * 60 * 1000
        val result = builder.build(
            listOf(e(SCREEN_INTERACTIVE, start), e(SCREEN_NON_INTERACTIVE, end)),
            windowEndMs = end + 1,
        )
        assertEquals(40L * 60 * 60 * 1000, result.sessions.single().durationMs)
    }

    @Test
    fun unlocks_areKeyguardHiddenOnly_screenOnAloneIsNotAnUnlock() {
        val result = builder.build(
            listOf(
                e(SCREEN_INTERACTIVE, 1_000),
                e(KEYGUARD_SHOWN, 1_500),
                e(KEYGUARD_HIDDEN, 3_000),
            ),
            windowEndMs = 9_000L,
        )
        assertEquals(listOf(3_000L), result.unlockTimestampsMs)
    }

    @Test
    fun unlocks_closerThanDedupWindow_areDropped() {
        // Dedup compares against the previous KEPT unlock: 1000 kept, 1500 dropped (500),
        // 2000 dropped (exactly 1000 is not "more than" the window), 2001 kept.
        val result = builder.build(
            listOf(
                e(KEYGUARD_HIDDEN, 1_000),
                e(KEYGUARD_HIDDEN, 1_500),
                e(KEYGUARD_HIDDEN, 2_000),
                e(KEYGUARD_HIDDEN, 2_001),
            ),
            windowEndMs = 9_000L,
        )
        assertEquals(listOf(1_000L, 2_001L), result.unlockTimestampsMs)
    }

    @Test
    fun customDedupWindow_isHonoured_andZeroKeepsEverythingDistinct() {
        val events = listOf(e(KEYGUARD_HIDDEN, 1_000), e(KEYGUARD_HIDDEN, 1_001), e(KEYGUARD_HIDDEN, 5_000))
        assertEquals(
            listOf(1_000L, 5_000L),
            SessionBuilder(unlockDedupMs = 3_000).build(events, 9_000).unlockTimestampsMs,
        )
        assertEquals(
            listOf(1_000L, 1_001L, 5_000L),
            SessionBuilder(unlockDedupMs = 0).build(events, 9_000).unlockTimestampsMs,
        )
    }

    @Test
    fun negativeDedupWindow_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { SessionBuilder(unlockDedupMs = -1) }
    }

    @Test
    fun unlocks_areSortedEvenWhenInputIsNot() {
        val result = builder.build(
            listOf(e(KEYGUARD_HIDDEN, 9_000), e(KEYGUARD_HIDDEN, 3_000), e(KEYGUARD_HIDDEN, 6_000)),
            windowEndMs = 10_000L,
        )
        assertEquals(listOf(3_000L, 6_000L, 9_000L), result.unlockTimestampsMs)
    }
}
