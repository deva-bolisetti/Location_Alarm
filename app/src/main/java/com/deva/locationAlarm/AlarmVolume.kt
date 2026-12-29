package com.deva.locationAlarm

internal class AlarmVolume(
    private val read: () -> Int,
    private val maximum: () -> Int,
    private val write: (Int) -> Unit,
) {
    private var active = false
    private var original: Int? = null
    private var applied = 0

    fun update(escalated: Boolean) {
        if (active == escalated) return
        active = escalated
        try {
            if (active) {
                val before = read()
                applied = maximum()
                if (before < applied) {
                    write(applied)
                    original = before
                }
            } else {
                val before = original ?: return
                original = null
                if (read() == applied) write(before)
            }
        } catch (_: SecurityException) {
            original = null
        }
    }
}
