package com.deva.locationAlarm

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class Trip(
    val name: String, val lat: Double, val lon: Double, val radius: Int, val exit: Boolean,
    val vibrate: Boolean = true, val sound: Boolean = true,
    val display: AlarmDisplay? = null
)

fun Trip.hasOutput(soundAvailable:Boolean, vibrationAvailable:Boolean) =
    (sound && soundAvailable) || (vibrate && vibrationAvailable)

fun pinWarning(accuracy:Float, radius:Int):String? =
    if (accuracy >= radius || !accuracy.isFinite()) "This fix is less precise than your radius. Check the pin or choose a larger radius."
    else null

fun Trip.samePin(other:Trip?) = lat == other?.lat && lon == other.lon

fun savePlace(places: List<Trip>, trip: Trip) = listOf(trip) + places.filterNot { it.samePin(trip) }

fun remaining(t: Trip, distance: Float): Float =
    (if(t.exit) t.radius-distance else distance-t.radius).coerceAtLeast(0f)

fun metres(m: Float) = if (m < 1000) "${m.roundToInt()} m" else "%.1f km".format(m / 1000f)

fun Trip.encode(): String = JSONObject().apply {
    put("name",name)
    put("lat",lat)
    put("lon",lon)
    put("radius",radius)
    put("exit",exit)
    put("vibrate",vibrate)
    put("sound",sound)
    put("display",display?.name)
}.toString()

fun decode(s: String?): Trip? = runCatching {
    with(JSONObject(s ?: return null)) {
        Trip(getString("name"),getDouble("lat"),getDouble("lon"),getInt("radius"),
            getBoolean("exit"),getBoolean("vibrate"),getBoolean("sound"), AlarmDisplay.parse(optString("display")))
    }
}.getOrNull()

fun SharedPreferences.readPlaces(): List<Trip> {
    val a=JSONArray(getString("places","[]"))
    return (0 until a.length()).mapNotNull { decode(a.optString(it)) }
}

fun SharedPreferences.writePlaces(places: List<Trip>) {
    edit().putString("places", JSONArray(places.map { it.encode() }).toString()).apply()
}
