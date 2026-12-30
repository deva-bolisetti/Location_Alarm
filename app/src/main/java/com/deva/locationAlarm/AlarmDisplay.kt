package com.deva.locationAlarm

enum class AlarmDisplay(val label: String) {
    NORMAL("Normal notification"),
    LOCKED("Full screen when locked"),
    UNLOCKED("Full screen when unlocked"),
    ALWAYS("Always request full screen");

    fun fullScreen(locked: Boolean) = when (this) {
        NORMAL -> false
        LOCKED -> locked
        UNLOCKED -> !locked
        ALWAYS -> true
    }

    companion object {
        val DEFAULT = LOCKED
        const val KEY = "alarmDisplay"
        fun parse(value: String?) = entries.find { it.name == value }
    }
}

internal fun Trip.effectiveDisplay(global: AlarmDisplay) = display ?: global

internal fun List<TripStatus>.foregroundAlarm(current: Int?) =
    firstOrNull { it.ringing && it.id == current } ?: firstOrNull { it.ringing }
