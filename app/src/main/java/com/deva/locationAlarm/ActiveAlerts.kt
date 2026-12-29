package com.deva.locationAlarm

import java.util.concurrent.atomic.AtomicInteger

data class TripStatus(
    val trip: Trip,
    val id: Int = 0,
    val distance: Float? = null,
    val accuracy: Float? = null,
    val stage: String = "Waiting for GPS",
    val ringing: Boolean = false,
    val initial: Float? = null,
)

fun TripStatus.withoutSignal() = if (ringing) this else
    copy(stage = "GPS signal lost", distance = null, accuracy = null)

data class MonitorState(val alerts: List<TripStatus> = emptyList(), val error: String = "")

internal class ActiveAlerts {
    private class Entry(trip: Trip, val started: Long) {
        val boundary = Boundary(trip.radius, trip.exit)
        var status = TripStatus(trip, nextId.incrementAndGet())
    }

    private val entries = linkedMapOf<Int, Entry>()
    val statuses get() = entries.values.map { it.status }
    val monitoring get() = entries.values.any { !it.status.ringing }
    val sound get() = entries.values.any { it.status.ringing && it.status.trip.sound }
    val vibrate get() = entries.values.any { it.status.ringing && it.status.trip.vibrate }

    fun add(trip: Trip, started: Long): Int {
        entries.values.firstOrNull { it.status.trip == trip }?.let { return it.status.id }
        val entry = Entry(trip, started)
        entries[entry.status.id] = entry
        return entry.status.id
    }

    fun remove(id: Int) = entries.remove(id) != null

    fun update(elapsed: Long, accuracy: Float, distanceTo: (Trip) -> Float): Boolean {
        var changed = false
        for (entry in entries.values) {
            val previous = entry.status
            if (previous.ringing || elapsed < entry.started) continue
            val distance = distanceTo(previous.trip)
            val decision = entry.boundary.record(distance, accuracy, elapsed) ?: continue
            val stage = when (decision) {
                BoundaryStage.WaitingToArm -> if (previous.trip.exit) "Enter the area to arm" else "Leave the area to arm"
                BoundaryStage.Armed -> "Trip active"
                BoundaryStage.Crossed -> "Alarm triggered"
            }
            entry.status = previous.copy(distance = distance, accuracy = accuracy, stage = stage,
                ringing = decision == BoundaryStage.Crossed, initial = previous.initial ?: distance)
            changed = true
        }
        return changed
    }

    fun loseSignal() {
        entries.values.forEach { it.status = it.status.withoutSignal() }
    }

    fun soundFailed() {
        entries.values.forEach {
            if (it.status.ringing && it.status.trip.sound) it.status = it.status.copy(stage = "Alarm sound unavailable")
        }
    }

    companion object {
        private val nextId = AtomicInteger(100)
    }
}
