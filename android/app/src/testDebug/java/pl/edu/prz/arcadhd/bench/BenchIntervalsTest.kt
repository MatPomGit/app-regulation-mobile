package pl.edu.prz.arcadhd.bench

import org.junit.Assert.*
import org.junit.Test

class BenchIntervalsTest {
    @Test fun emptyAndSingleHaveNoInterval() {
        val stats = BenchIntervals()
        assertFalse(stats.usable)
        assertNull(stats.summary()["mean_interval_ms"])
        stats.add(10L)
        assertFalse(stats.usable)
    }

    @Test fun increasingTimestampsUseOnlineIntervals() {
        val stats = BenchIntervals()
        listOf(0L, 10_000_000L, 30_000_000L).forEach(stats::add)
        assertTrue(stats.usable)
        assertEquals(3L, stats.summary()["callback_count"])
        assertEquals(15.0, stats.summary()["mean_interval_ms"])
        assertEquals(20.0, stats.summary()["max_interval_ms"])
    }

    @Test fun duplicatesAndRegressionsAreInvalid() {
        val stats = BenchIntervals()
        listOf(10L, 10L, 9L, 20L).forEach(stats::add)
        assertFalse(stats.usable)
        assertEquals(2L, stats.summary()["non_monotonic_or_invalid"])
        assertEquals(1L, stats.summary()["interval_count"])
    }
}
