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
    fun nearestRankAndMissingValues() {
        assertEquals(19.0, p95((1L..20L).toList())!!, 0.0)
        assertNull(p95(emptyList()))
        assertNull(difference(null, 2.0))
        assertEquals(-2.0, difference(1.0, 3.0)!!, 0.0)
    }
}
