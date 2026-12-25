package com.deva.locationAlarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

data class TripStatus(
    val trip: Trip? = null,
    val distance: Float? = null,
    val accuracy: Float? = null,
    val stage: String = "Ready",
    val ringing: Boolean = false,
    val initial: Float? = null,
)

fun TripStatus.withoutSignal() = copy(stage = "GPS signal lost", distance = null, accuracy = null)

class TripService : Service(), LocationListener {
    private val handler = Handler(Looper.getMainLooper())
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val providers = mutableSetOf<String>()
    private val distanceBuffer = FloatArray(1)
    private val signalLost = Runnable { publish(mutableState.value.withoutSignal()) }
    private var expired = false
    private val endAlert = Runnable {
        expired = true
        terminalStatus = TripStatus(stage = "Alarm ended")
        stopSelf()
    }
    private var boundary: Boundary? = null
    private var startedMs = 0L
    private var terminalStatus = TripStatus()
    private var player: MediaPlayer? = null
    private var vibrating: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val trip = intent?.readTrip()
        if (trip == null) {
            fail("Choose a valid place and radius")
            return START_NOT_STICKY
        }
        startTrip(trip)
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startTrip(trip: Trip) {
        stopMonitoring()
        silenceAlert()
        terminalStatus = TripStatus()
        expired = false
        startedMs = SystemClock.elapsedRealtime()
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            fail("Allow location access to start")
            return
        }
        val status = TripStatus(trip = trip, stage = "Waiting for GPS")
        try {
            createNotificationChannels()
            ServiceCompat.startForeground(
                this,
                MONITOR_NOTIFICATION,
                notification(status),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
        } catch (_: SecurityException) {
            fail("Allow location access to start")
            return
        } catch (_: IllegalStateException) {
            fail("Open the app to start a trip")
            return
        }
        notifications.cancel(ALARM_NOTIFICATION)
        mutableState.value = status
        boundary = Boundary(trip.radius, trip.exit)
        val available = locations.allProviders
        val candidates = if (fine) {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
        }
        for (provider in candidates.filter(available::contains)) {
            try {
                locations.requestLocationUpdates(provider, 1_000L, 0f, this, Looper.getMainLooper())
                providers.add(provider)
            } catch (_: IllegalArgumentException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        if (providers.isEmpty()) {
            fail("Location is unavailable on this device")
            return
        }
        refreshProviderStatus()
        handler.postDelayed(signalLost, FIX_FRESHNESS_MS)
    }

    override fun onLocationChanged(location: Location) {
        val previous = mutableState.value
        val trip = previous.trip ?: return
        val activeBoundary = boundary ?: return
        val elapsedMs = location.elapsedRealtimeNanos / 1_000_000L
        val ageMs = SystemClock.elapsedRealtime() - elapsedMs
        if (elapsedMs < startedMs || ageMs !in 0L until FIX_FRESHNESS_MS || !location.hasAccuracy()) {
            return
        }
        Location.distanceBetween(location.latitude, location.longitude, trip.lat, trip.lon, distanceBuffer)
        val distance = distanceBuffer[0]
        val decision = activeBoundary.record(distance, location.accuracy, elapsedMs) ?: return
        val stage = when (decision) {
            BoundaryStage.WaitingToArm -> if (trip.exit) "Enter the area to arm" else "Leave the area to arm"
            BoundaryStage.Armed -> "Trip active"
            BoundaryStage.Crossed -> "Alarm triggered"
        }
        val status = previous.copy(
            distance = distance,
            accuracy = location.accuracy,
            stage = stage,
            ringing = decision == BoundaryStage.Crossed,
            initial = previous.initial ?: distance,
        )
        publish(status)
        handler.removeCallbacks(signalLost)
        if (status.ringing) {
            stopMonitoring()
            startAlert(trip)
        } else {
            handler.postDelayed(signalLost, FIX_FRESHNESS_MS - ageMs)
        }
    }

    override fun onProviderEnabled(provider: String) = refreshProviderStatus()

    override fun onProviderDisabled(provider: String) = refreshProviderStatus()

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    private fun refreshProviderStatus() {
        if (boundary == null) return
        val enabled = providers.any(locations::isProviderEnabled)
        val status = mutableState.value
        if (!enabled) {
            publish(status.copy(stage = if (status.initial == null) "Turn on location" else "GPS signal lost"))
        } else if (status.initial == null) {
            publish(status.copy(stage = "Waiting for GPS"))
        }
    }

    private fun publish(status: TripStatus) {
        val previous = mutableState.value
        mutableState.value = status
        if (status.trip == null || previous.stage == status.stage) return
        try {
            notifications.notify(MONITOR_NOTIFICATION, notification(status))
            if (status.ringing) {
                notifications.notify(ALARM_NOTIFICATION, alarmNotification(status))
            }
        } catch (_: SecurityException) {
            return
        }
    }

    private fun fail(stage: String) {
        terminalStatus = TripStatus(stage = stage)
        mutableState.value = terminalStatus
        stopSelf()
    }

    private fun stopMonitoring() {
        boundary = null
        handler.removeCallbacks(signalLost)
        if (providers.isNotEmpty()) {
            locations.removeUpdates(this)
            providers.clear()
        }
    }

    private fun startAlert(trip: Trip) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (trip.vibrate) startVibration(attributes)
        if (trip.sound) startSound(attributes)
        handler.postDelayed(endAlert, ALERT_DURATION_MS)
    }

    @Suppress("DEPRECATION")
    private fun startVibration(attributes: AudioAttributes) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        }
        if (!vibrator.hasVibrator()) return
        val cycles = (ALERT_DURATION_MS / 1_000L).toInt()
        val wave = LongArray(cycles * 2) { if (it % 2 == 0) 200L else 800L }
        try {
            vibrator.vibrate(VibrationEffect.createWaveform(wave, -1), attributes)
            vibrating = vibrator
        } catch (_: SecurityException) {
            return
        }
    }

    private fun startSound(attributes: AudioAttributes) {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: return soundFailed()
        val media = MediaPlayer()
        player = media
        try {
            media.setAudioAttributes(attributes)
            media.setDataSource(this, uri)
            media.isLooping = true
            media.setOnPreparedListener {
                if (it === player) it.start()
            }
            media.setOnErrorListener { playback, _, _ ->
                if (playback === player) soundFailed()
                true
            }
            media.prepareAsync()
        } catch (_: IOException) {
            soundFailed()
        } catch (_: RuntimeException) {
            soundFailed()
        }
    }

    private fun soundFailed() {
        releasePlayer()
        publish(mutableState.value.copy(stage = "Alarm sound unavailable"))
    }

    private fun releasePlayer() {
        val media = player ?: return
        player = null
        media.release()
    }

    private fun silenceAlert() {
        handler.removeCallbacks(endAlert)
        releasePlayer()
        vibrating?.cancel()
        vibrating = null
    }

    override fun onDestroy() {
        stopMonitoring()
        silenceAlert()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (!expired) notifications.cancel(ALARM_NOTIFICATION)
        mutableState.value = terminalStatus
        super.onDestroy()
    }

    private fun createNotificationChannels() {
        notifications.createNotificationChannel(
            NotificationChannel(MONITOR_CHANNEL, "Trip tracking", NotificationManager.IMPORTANCE_LOW),
        )
        notifications.createNotificationChannel(
            NotificationChannel(ALARM_CHANNEL, "Trip alarms", NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) },
        )
    }

    private fun notification(status: TripStatus): Notification =
        notificationBuilder(MONITOR_CHANNEL)
            .setContentTitle(status.trip?.name ?: "Location Alarm")
            .setContentText(status.stage)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()

    private fun alarmNotification(status: TripStatus): Notification =
        notificationBuilder(ALARM_CHANNEL)
            .setContentTitle(status.trip?.name ?: "Location alarm")
            .setAutoCancel(true)
            .setContentText(if (status.stage == "Alarm sound unavailable") status.stage else if (status.trip?.exit == true) "You left the area" else "You entered the area")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSilent(true)
            .build()

    private fun notificationBuilder(channel: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, TripService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop)
    }

    private fun Intent.readTrip(): Trip? {
        val name = getStringExtra(EXTRA_NAME)?.takeIf { it.isNotBlank() } ?: return null
        val lat = getDoubleExtra(EXTRA_LAT, Double.NaN)
        val lon = getDoubleExtra(EXTRA_LON, Double.NaN)
        val radius = getIntExtra(EXTRA_RADIUS, 0)
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0 || radius <= 0) return null
        return Trip(
            name, lat, lon, radius, getBooleanExtra(EXTRA_EXIT, false),
            getBooleanExtra(EXTRA_VIBRATE, true), getBooleanExtra(EXTRA_SOUND, true),
        )
    }

    companion object {
        private const val ACTION_STOP = "com.deva.locationAlarm.STOP"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_LAT = "lat"
        private const val EXTRA_LON = "lon"
        private const val EXTRA_RADIUS = "radius"
        private const val EXTRA_EXIT = "exit"
        private const val EXTRA_VIBRATE = "vibrate"
        private const val EXTRA_SOUND = "sound"
        private const val MONITOR_CHANNEL = "trip-tracking"
        private const val ALARM_CHANNEL = "trip-alarms"
        private const val MONITOR_NOTIFICATION = 1
        private const val ALARM_NOTIFICATION = 2
        private const val ALERT_DURATION_MS = 45_000L
        private val mutableState = MutableStateFlow(TripStatus())
        val state: StateFlow<TripStatus> = mutableState.asStateFlow()

        fun start(context: Context, trip: Trip) {
            val intent = Intent(context, TripService::class.java)
                .putExtra(EXTRA_NAME, trip.name)
                .putExtra(EXTRA_LAT, trip.lat)
                .putExtra(EXTRA_LON, trip.lon)
                .putExtra(EXTRA_RADIUS, trip.radius)
                .putExtra(EXTRA_EXIT, trip.exit)
                .putExtra(EXTRA_VIBRATE, trip.vibrate)
                .putExtra(EXTRA_SOUND, trip.sound)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: SecurityException) {
                if (mutableState.value.trip == null) {
                    mutableState.value = TripStatus(stage = "Allow location access to start")
                }
            } catch (_: IllegalStateException) {
                if (mutableState.value.trip == null) {
                    mutableState.value = TripStatus(stage = "Open the app to start a trip")
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, TripService::class.java)
            if (!context.stopService(intent)) {
                mutableState.value = TripStatus()
            }
        }
    }
}
