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
        if (closedMs >= HORIZON_MS) return
        val score = if (index >= 7) {
            // Fixed matched Rule B engineering fixture: eight alternating correct synthetic trials.
            RecoveryScorer.score(reference, RecoveryWindow(4, 4, 4, 4, emptyList()), RecoveryFeatureModel.B)
        } else null
        recorded += BenchTrial(index, plannedMs, startedMs, closedMs, score?.let { nowMs() }, cameraUsable)
    }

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
