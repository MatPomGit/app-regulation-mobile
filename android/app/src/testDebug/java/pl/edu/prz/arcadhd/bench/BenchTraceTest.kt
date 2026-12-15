package pl.edu.prz.arcadhd.bench

import org.junit.Assert.*
import org.junit.Test

class BenchTraceTest {
    @Test
    fun thirdUpdateUsesAvailabilityNotTrialClose() {
        var clock = 0L
        val trace = BenchTrace { clock }
        repeat(10) { i ->
            val start = i * CADENCE_MS
            val close = start + RESPONSE_MS
            clock = if (i == 9) HORIZON_MS else close + 2
            trace.close(i, start, close, false)
        }
        assertEquals(19_500L, trace.trials.last().closedMs)
        assertEquals(HORIZON_MS, trace.thirdUpdateMs)
        assertFalse(trace.beforeHorizon)
    }

    @Test
    fun warmsEightTrialsAndRequiresThreeUpdates() {
        var clock = 0L
        val trace = BenchTrace { clock }
        repeat(10) { i ->
            val start = i * CADENCE_MS
            val close = start + RESPONSE_MS
            clock = close + 2
            trace.close(i, start, close, false)
            assertEquals(i >= 9, trace.beforeHorizon)
        }
        assertEquals(7, trace.trials.count { it.computedMs == null })
        assertEquals(19_502L, trace.thirdUpdateMs)
    }

    @Test
    fun closingAtDeadlineIsExcluded() {
        val trace = BenchTrace { error("must not score a closed session") }
        trace.close(0, HORIZON_MS - RESPONSE_MS, HORIZON_MS, false)
        assertTrue(trace.trials.isEmpty())
    }

    @Test
    fun earlyHandlerWakeUpCannotSatisfyDeadline() {
        val deadline = 2_000_000_001L
        assertEquals(1L, benchDeadlineDelayMs(deadline - 1L, deadline))
        assertEquals(1L, benchDeadlineDelayMs(deadline - 999_999L, deadline))
        assertEquals(2L, benchDeadlineDelayMs(deadline - 1_000_001L, deadline))
        assertEquals(0L, benchDeadlineDelayMs(deadline, deadline))
        assertEquals(0L, benchDeadlineDelayMs(deadline + 1L, deadline))
    }

    @Test
    fun nextTrialPreservesActualNanosecondGapEvenAfterLateClosure() {
        val closed = 1_504_999_999L
        val next = benchNextTrialDeadlineNs(1, closed)
        assertEquals(closed + 500L * NS_PER_MS, next)
        assertEquals(500L, next / NS_PER_MS - closed / NS_PER_MS)
        assertEquals(1L, benchDeadlineDelayMs(next - 1L, next))
        assertEquals(2_000L * NS_PER_MS, benchNextTrialDeadlineNs(1, 1_499L * NS_PER_MS))
    }

    @Test
    fun traceRejectsShortGapAndAcceptsExactMinimum() {
        val trace = BenchTrace { 0L }
        trace.close(0, 0L, 1501L, false)
        try {
            trace.close(1, 2000L, 3500L, false)
            fail("499 ms gap must be rejected")
        } catch (_: IllegalArgumentException) {
            assertEquals(1, trace.trials.size)
        }
        trace.close(1, 2001L, 3501L, false)
        assertEquals(500L, trace.minimumGapMs)
        assertFalse(trace.completeGaps)
    }

    @Test
    fun completeTraceHasElevenValidGaps() {
        val trace = BenchTrace { 0L }
        repeat(TRIALS) { i ->
            val start = i * CADENCE_MS
            trace.close(i, start, start + RESPONSE_MS, false)
        }
        assertTrue(trace.completeGaps)
        assertEquals(500L, trace.minimumGapMs)
    }

    @Test
    fun nearestRankAndMissingValues() {
        assertEquals(19.0, p95((1L..20L).toList())!!, 0.0)
        assertNull(p95(emptyList()))
        assertNull(difference(null, 2.0))
        assertEquals(-2.0, difference(1.0, 3.0)!!, 0.0)
    }
}
