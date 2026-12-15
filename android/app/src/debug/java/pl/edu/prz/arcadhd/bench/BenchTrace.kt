package pl.edu.prz.arcadhd.bench

import kotlin.math.ceil
import pl.edu.prz.arcadhd.measurement.RecoveryFeatureModel
import pl.edu.prz.arcadhd.measurement.RecoveryReference
import pl.edu.prz.arcadhd.measurement.RecoveryScorer
import pl.edu.prz.arcadhd.measurement.RecoveryWindow

internal const val HORIZON_MS = 30_000L
internal const val RESPONSE_MS = 1_500L
internal const val CADENCE_MS = 2_000L
internal const val TRIALS = 12
internal const val NS_PER_MS = 1_000_000L
internal const val MIN_GAP_MS = CADENCE_MS - RESPONSE_MS

/** Ceiling in milliseconds: a fractional positive remainder never becomes an immediate callback. */
internal fun benchDeadlineDelayMs(nowNs: Long, deadlineNs: Long): Long {
    if (nowNs >= deadlineNs) return 0L
    val remaining = deadlineNs - nowNs
    return remaining / NS_PER_MS + if (remaining % NS_PER_MS == 0L) 0L else 1L
}

internal fun benchNextTrialDeadlineNs(index: Int, closedNs: Long): Long =
    maxOf(index * CADENCE_MS * NS_PER_MS, closedNs + MIN_GAP_MS * NS_PER_MS)

internal data class BenchTrial(
    val index: Int,
    val plannedMs: Long,
    val startedMs: Long,
    val closedMs: Long,
    val computedMs: Long?,
    val cameraUsable: Boolean,
)

internal class BenchTrace(private val nowMs: () -> Long) {
    private val reference = RecoveryReference(6, 6, 6, 6, emptyList(), 1.0)
    private val recorded = mutableListOf<BenchTrial>()
    val trials: List<BenchTrial> get() = recorded.toList()

    fun close(index: Int, startedMs: Long, closedMs: Long, cameraUsable: Boolean) {
        val plannedMs = index * CADENCE_MS
        require(index == recorded.size && index < TRIALS)
        require(startedMs >= plannedMs && closedMs >= startedMs + RESPONSE_MS)
        require(recorded.lastOrNull()?.let { startedMs - it.closedMs >= MIN_GAP_MS } ?: true)
        if (closedMs >= HORIZON_MS) return
        val score = if (index >= 7) {
            // Fixed matched Rule B engineering fixture: eight alternating correct synthetic trials.
            RecoveryScorer.score(reference, RecoveryWindow(4, 4, 4, 4, emptyList()), RecoveryFeatureModel.B)
        } else null
        recorded += BenchTrial(index, plannedMs, startedMs, closedMs, score?.let { nowMs() }, cameraUsable)
    }

    val minimumGapMs: Long?
        get() = recorded.zipWithNext { a, b -> b.startedMs - a.closedMs }.minOrNull()

    val completeGaps: Boolean
        get() = recorded.size == TRIALS && (minimumGapMs ?: -1L) >= MIN_GAP_MS

    val thirdUpdateMs: Long?
        get() = recorded.mapNotNull { it.computedMs }.getOrNull(2)

    val beforeHorizon: Boolean
        get() = thirdUpdateMs?.let { it < HORIZON_MS } == true
}

internal fun p95(values: List<Long>): Double? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    return sorted[ceil(0.95 * sorted.size).toInt() - 1].toDouble()
}

internal fun difference(on: Double?, off: Double?): Double? =
    if (on != null && off != null) on - off else null

/** Bounded online count of timestamps, without raw sensor values or traces. */
internal class BenchIntervals {
    private var last: Long? = null
    private var sumNs = 0.0
    private var maxNs = 0L
    private var intervals = 0L
    private var count = 0L
    private var invalid = 0L

    fun add(ns: Long) {
        count++
        val previous = last
        if (ns < 0 || (previous != null && ns <= previous)) {
            invalid++
            return
        }
        if (previous != null) {
            val gap = ns - previous
            intervals++
            sumNs += gap.toDouble()
            maxNs = maxOf(maxNs, gap)
        }
        last = ns
    }

    val usable: Boolean get() = intervals > 0 && invalid == 0L

    fun summary(): Map<String, Any?> = mapOf(
        "callback_count" to count,
        "non_monotonic_or_invalid" to invalid,
        "interval_count" to intervals,
        "mean_interval_ms" to if (intervals > 0) sumNs / intervals / 1_000_000.0 else null,
        "max_interval_ms" to if (intervals > 0) maxNs / 1_000_000.0 else null,
    )
}
