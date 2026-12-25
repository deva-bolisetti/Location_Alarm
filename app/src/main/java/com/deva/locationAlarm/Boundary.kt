package com.deva.locationAlarm

internal const val FIX_FRESHNESS_MS = 20_000L

internal enum class BoundaryStage { WaitingToArm, Armed, Crossed }

internal class Boundary(private val radius: Int, private val exit: Boolean) {
    private data class Fix(val margin: Float, val accuracy: Float, val elapsedMs: Long)

    private val history = ArrayDeque<Fix>(5)
    private var stage = BoundaryStage.WaitingToArm
    private var lastFixMs = -500L

    fun record(distance: Float, accuracy: Float, elapsedMs: Long): BoundaryStage? {
        if (elapsedMs < lastFixMs + 500L || !distance.isFinite() || distance < 0f ||
            !accuracy.isFinite() || accuracy <= 0f || stage == BoundaryStage.Crossed
        ) {
            return null
        }
        lastFixMs = elapsedMs
        val margin = if (exit) distance - radius else radius - distance
        if (margin < -accuracy) {
            history.clear()
            stage = BoundaryStage.Armed
            return stage
        }
        if (stage == BoundaryStage.WaitingToArm) return stage

        while (history.isNotEmpty() && elapsedMs - history.first().elapsedMs > FIX_FRESHNESS_MS) {
            history.removeFirst()
        }
        if (history.size == 5) history.removeFirst()
        history.addLast(Fix(margin, accuracy, elapsedMs))

        val crossed = history.filter { it.margin > 0f }
        if (crossed.count { it.accuracy <= 25f } >= 2 ||
            crossed.count { it.accuracy <= 100f } >= 3 ||
            crossed.count { it.accuracy <= 250f } >= 5 ||
            crossed.count { it.accuracy > 250f && it.margin > it.accuracy } >= 2
        ) {
            stage = BoundaryStage.Crossed
        }
        return stage
    }
}
