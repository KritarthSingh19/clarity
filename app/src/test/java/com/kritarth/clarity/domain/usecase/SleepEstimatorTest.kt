package com.kritarth.clarity.domain.usecase

import com.kritarth.clarity.HOUR_MS
import com.kritarth.clarity.MINUTE_MS
import com.kritarth.clarity.NEW_YORK
import com.kritarth.clarity.UTC
import com.kritarth.clarity.at
import com.kritarth.clarity.domain.model.ScreenSession
import com.kritarth.clarity.domain.model.SleepSource
import com.kritarth.clarity.domain.model.SleepWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SleepEstimatorTest {

    private val jan2 = LocalDate.of(2025, 1, 2)
    private val estimator = SleepEstimator({ UTC })

    private fun utc(day: Int, h: Int, m: Int = 0) = at(UTC, 2025, 1, day, h, m)

    private val longAfter = utc(5, 0)
    private val longBefore = utc(1, 0) - 100 * 24 * HOUR_MS

    private fun session(startDay: Int, sh: Int, sm: Int, endDay: Int, eh: Int, em: Int) =
        ScreenSession(utc(startDay, sh, sm), utc(endDay, eh, em))

    @Test
    fun nightBounds_are21To11() {
        val b = estimator.nightBounds(jan2)
        assertEquals(utc(1, 21), b.startMs)
        assertEquals(utc(2, 11), b.endMs)
    }

    @Test
    fun noSessions_wholeRangeIsTheWindow() {
        val w = estimator.estimate(jan2, emptyList(), longAfter, longBefore)
        assertNotNull(w)
        assertEquals(utc(1, 21), w!!.startMs)
        assertEquals(utc(2, 11), w.endMs)
        assertEquals(14 * HOUR_MS, w.durationMs)
        assertEquals(SleepSource.ESTIMATED, w.source)
        assertEquals(jan2, w.nightEndingOn)
    }

    @Test
    fun picksTheLongestGap() {
        val sessions = listOf(
            session(1, 21, 30, 1, 22, 0),
            session(2, 2, 0, 2, 2, 10),
            session(2, 7, 30, 2, 7, 40),
        )
        // gaps: 30 min, 4 h, 5 h 20 min, 3 h 20 min
        val w = estimator.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(utc(2, 2, 10), w.startMs)
        assertEquals(utc(2, 7, 30), w.endMs)
    }

    @Test
    fun trailingGap_canBeTheWinner() {
        val sessions = listOf(session(1, 21, 0, 2, 6, 0))
        val w = estimator.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(utc(2, 6), w.startMs)
        assertEquals(utc(2, 11), w.endMs)
    }

    @Test
    fun unsortedSessions_giveTheSameResult() {
        val sessions = listOf(
            session(2, 7, 30, 2, 7, 40),
            session(1, 21, 30, 1, 22, 0),
            session(2, 2, 0, 2, 2, 10),
        )
        val w = estimator.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(utc(2, 2, 10), w.startMs)
        assertEquals(utc(2, 7, 30), w.endMs)
    }

    @Test
    fun equallyLongGaps_theEarliestWins() {
        val oneHour = SleepEstimator({ UTC }, minDurationMs = HOUR_MS)
        val sessions = listOf(
            session(1, 22, 0, 1, 22, 10), // gap 21:00-22:00 = 1 h
            session(1, 23, 10, 2, 11, 0), // gap 22:10-23:10 = 1 h, then screen on until the end
        )
        val w = oneHour.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(utc(1, 21), w.startMs)
        assertEquals(utc(1, 22), w.endMs)
    }

    @Test
    fun overlappingAndNestedSessions_doNotCreateFakeGaps() {
        val sessions = listOf(
            session(1, 22, 0, 2, 3, 0),
            session(1, 23, 0, 2, 1, 0), // nested inside the first
            session(2, 2, 0, 2, 4, 0),  // overlaps the end of the first
        )
        val w = estimator.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(utc(2, 4), w.startMs)
        assertEquals(utc(2, 11), w.endMs)
    }

    @Test
    fun noGapReachesThreeHours_returnsNull() {
        val sessions = listOf(
            session(1, 23, 0, 1, 23, 10),
            session(2, 1, 0, 2, 1, 10),
            session(2, 3, 0, 2, 3, 10),
            session(2, 5, 0, 2, 5, 10),
            session(2, 7, 0, 2, 7, 10),
            session(2, 9, 0, 2, 9, 10),
        )
        assertNull(estimator.estimate(jan2, sessions, longAfter, longBefore))
    }

    @Test
    fun gapOfExactlyThreeHours_qualifies() {
        val sessions = listOf(session(1, 20, 0, 2, 8, 0)) // starts before the range, ends 08:00
        val w = estimator.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(utc(2, 8), w.startMs)
        assertEquals(utc(2, 11), w.endMs)
        assertEquals(SleepWindow.MIN_ESTIMATE_MS, w.durationMs)
    }

    @Test
    fun gapOneMillisecondShortOfThreeHours_isRejected() {
        val sessions = listOf(ScreenSession(utc(1, 20), utc(2, 8) + 1))
        assertNull(estimator.estimate(jan2, sessions, longAfter, longBefore))
    }

    @Test
    fun sessionCoveringTheWholeRange_returnsNull() {
        val sessions = listOf(session(1, 18, 0, 2, 14, 0))
        assertNull(estimator.estimate(jan2, sessions, longAfter, longBefore))
    }

    @Test
    fun sessionsOutsideTheRange_areHarmless() {
        val sessions = listOf(session(1, 10, 0, 1, 12, 0), session(2, 12, 0, 2, 13, 0))
        val w = estimator.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(14 * HOUR_MS, w.durationMs)
    }

    // ---- data coverage and "now" ---------------------------------------------------------------------------

    @Test
    fun coverageStart_clipsTheRangeStart() {
        val w = estimator.estimate(jan2, emptyList(), longAfter, coverageStartMs = utc(2, 5))!!
        assertEquals(utc(2, 5), w.startMs)
        assertEquals(utc(2, 11), w.endMs)
    }

    @Test
    fun coverageStartAfterTheRange_returnsNull() {
        assertNull(estimator.estimate(jan2, emptyList(), longAfter, coverageStartMs = utc(2, 11)))
        assertNull(estimator.estimate(jan2, emptyList(), longAfter, coverageStartMs = utc(3, 0)))
    }

    @Test
    fun coverageStartLeavingLessThanThreeHours_returnsNull() {
        assertNull(estimator.estimate(jan2, emptyList(), longAfter, coverageStartMs = utc(2, 9)))
    }

    @Test
    fun nightInProgress_doesNotCountTheOpenTrailingGap() {
        val now = utc(2, 6)
        assertNull(estimator.estimate(jan2, emptyList(), now, longBefore))
    }

    @Test
    fun nightInProgress_stillReportsAnEarlierClosedGap() {
        val sessions = listOf(session(2, 2, 0, 2, 2, 10))
        val w = estimator.estimate(jan2, sessions, nowMs = utc(2, 6), coverageStartMs = longBefore)!!
        assertEquals(utc(1, 21), w.startMs)
        assertEquals(utc(2, 2), w.endMs)
    }

    @Test
    fun nightInProgress_sessionOpenAtNow_isRespected() {
        // Screen has been on since 05:30 (session ends at "now"): the 02:10-05:30 gap is closed and valid.
        val sessions = listOf(session(2, 2, 0, 2, 2, 10), session(2, 5, 30, 2, 6, 0))
        val w = estimator.estimate(jan2, sessions, nowMs = utc(2, 6), coverageStartMs = utc(2, 0))!!
        assertEquals(utc(2, 2, 10), w.startMs)
        assertEquals(utc(2, 5, 30), w.endMs)
    }

    @Test
    fun nowBeforeTheRangeStarts_returnsNull() {
        assertNull(estimator.estimate(jan2, emptyList(), nowMs = utc(1, 20), coverageStartMs = longBefore))
    }

    @Test
    fun nowExactlyAtRangeEnd_countsTheTrailingGapAsKnown() {
        val w = estimator.estimate(jan2, emptyList(), nowMs = utc(2, 11), coverageStartMs = longBefore)
        assertNotNull(w)
        assertEquals(14 * HOUR_MS, w!!.durationMs)
    }

    @Test
    fun customMinimumDuration_isHonoured() {
        val short = SleepEstimator({ UTC }, minDurationMs = 30 * MINUTE_MS)
        val sessions = listOf(session(1, 21, 0, 2, 10, 20)) // only 40 min free at the end
        val w = short.estimate(jan2, sessions, longAfter, longBefore)!!
        assertEquals(40 * MINUTE_MS, w.durationMs)
    }

    // ---- DST -----------------------------------------------------------------------------------------------

    @Test
    fun springForwardNight_isThirteenRealHours() {
        val ny = SleepEstimator({ NEW_YORK })
        val night = LocalDate.of(2025, 3, 9)
        val now = at(NEW_YORK, 2025, 3, 12)
        val w = ny.estimate(night, emptyList(), now, now - 100 * 24 * HOUR_MS)!!
        assertEquals(at(NEW_YORK, 2025, 3, 8, 21), w.startMs)
        assertEquals(at(NEW_YORK, 2025, 3, 9, 11), w.endMs)
        assertEquals(13 * HOUR_MS, w.durationMs)
    }

    @Test
    fun fallBackNight_isFifteenRealHours() {
        val ny = SleepEstimator({ NEW_YORK })
        val night = LocalDate.of(2025, 11, 2)
        val now = at(NEW_YORK, 2025, 11, 5)
        val w = ny.estimate(night, emptyList(), now, now - 100 * 24 * HOUR_MS)!!
        assertEquals(15 * HOUR_MS, w.durationMs)
    }

    @Test
    fun zoneChange_movesTheNightBounds() {
        var zone = UTC
        val dynamic = SleepEstimator({ zone })
        val utcBounds = dynamic.nightBounds(jan2)
        zone = NEW_YORK
        val nyBounds = dynamic.nightBounds(jan2)
        assertEquals(5 * HOUR_MS, nyBounds.startMs - utcBounds.startMs)
        assertEquals(5 * HOUR_MS, nyBounds.endMs - utcBounds.endMs)
    }
}
