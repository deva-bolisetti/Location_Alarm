package com.deva.locationAlarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.KeyguardManager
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
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

class TripService : Service(), LocationListener {
    private val handler = Handler(Looper.getMainLooper())
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var foregroundAlarmId: Int? = null
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val providers = mutableSetOf<String>()
    private val distanceBuffer = FloatArray(1)
    private val alerts = ActiveAlerts(SystemClock::elapsedRealtime)
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val alarmVolume = AlarmVolume(
        { audio.getStreamVolume(AudioManager.STREAM_ALARM) },
        { audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) },
        { audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) },
    )
    private val timerLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LocationAlarm:Escalation")
            .apply { setReferenceCounted(false) }
    }
    private var scheduled: Long? = null
    private val escalation = Runnable { publish() }
    private val signalLost = Runnable { alerts.loseSignal(); publish() }
    private var player: MediaPlayer? = null
    private var vibrating: Vibrator? = null
    private var soundUnavailable = false
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val id = intent.getIntExtra(EXTRA_ID, -1)
            if (alerts.remove(id)) {
                notifications.cancel(id)
                publish()
            }
            if (alerts.statuses.isEmpty()) stopSelf(startId)
        } else {
            val trip = intent?.readTrip()
            if (trip == null) fail("Choose a valid place and radius") else startTrip(trip)
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startTrip(trip: Trip) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            fail("Allow precise location to start")
            return
        }
        val id = alerts.add(trip, SystemClock.elapsedRealtime())
        if (mutableState.value.alerts.any { it.id == id }) {
            mutableState.value = mutableState.value.copy(error = "This alert is already active")
            return
        }
        if (alerts.statuses.size == 1) {
            try {
                notifications.createTripChannels()
                promote(MONITOR_NOTIFICATION, notification(alerts.statuses))
            } catch (_: SecurityException) {
                alerts.remove(id)
                fail("Allow location access to start")
                return
            } catch (_: IllegalStateException) {
                alerts.remove(id)
                fail("Open the app to start a trip")
                return
            }
        }
        if (providers.isEmpty()) {
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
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
                alerts.remove(id)
                fail("Location is unavailable on this device")
                return
            }
            handler.postDelayed(signalLost, FIX_FRESHNESS_MS)
        }
        publish()
    }

    override fun onLocationChanged(location: Location) {
        val elapsed = location.elapsedRealtimeNanos / 1_000_000L
        val age = SystemClock.elapsedRealtime() - elapsed
        if (age !in 0L until FIX_FRESHNESS_MS || !location.hasAccuracy()) return
        val changed = alerts.update(elapsed, location.accuracy, fullScreen = { trip ->
            trip.effectiveDisplay(defaultAlarmDisplay()).fullScreen(!power.isInteractive || keyguard.isKeyguardLocked)
        }) { trip ->
            Location.distanceBetween(location.latitude, location.longitude, trip.lat, trip.lon, distanceBuffer)
            distanceBuffer[0]
        }
        if (!changed) return
        handler.removeCallbacks(signalLost)
        publish()
        if (alerts.monitoring) handler.postDelayed(signalLost, FIX_FRESHNESS_MS - age)
    }

    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) {
        if (providers.none(locations::isProviderEnabled)) signalLost.run()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    private fun schedule(deadline: Long?) {
        if (scheduled == deadline) return
        handler.removeCallbacks(escalation)
        scheduled = deadline
        if (deadline == null) {
            if (timerLock.isHeld) timerLock.release()
        } else {
            val delay = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            timerLock.acquire(delay + 5000L)
            handler.postDelayed(escalation, delay)
        }
    }

    private fun publish() {
        schedule(alerts.advance(SystemClock.elapsedRealtime()))
        alarmVolume.update(alerts.escalated)
        if (!alerts.monitoring) stopMonitoring()
        if (!alerts.sound) {
            releasePlayer()
            soundUnavailable = false
        } else if (player == null && !soundUnavailable) startSound(attributes)
        if (soundUnavailable) alerts.soundFailed()
        if (!alerts.vibrate) {
            vibrating?.cancel()
            vibrating = null
        } else if (vibrating == null) startVibration(attributes)

        val previous = mutableState.value.alerts
        val current = alerts.statuses
        mutableState.value = MonitorState(current)
        if (current.isEmpty()) return
        val changes = current.filter { status -> previous.none { it.id == status.id && it.stage == status.stage } }
        if (changes.isEmpty() && previous.size == current.size) return
        try {
            val primary = current.foregroundAlarm(foregroundAlarmId)
            val switched = primary?.id != foregroundAlarmId
            if (switched) {
                if (primary == null) promote(MONITOR_NOTIFICATION, notification(current))
                else promote(primary.id, alarmNotification(primary))
                foregroundAlarmId = primary?.id
            } else if (primary == null) {
                notifications.notify(MONITOR_NOTIFICATION, notification(current))
            }
            changes.filter { it.ringing && (!switched || it.id != primary?.id) }
                .forEach { notifications.notify(it.id, alarmNotification(it)) }
        } catch (_: SecurityException) {
            mutableState.value = MonitorState(current, "Allow notifications to see active alerts")
        }
    }

    private fun fail(stage: String) {
        mutableState.value = MonitorState(alerts.statuses, stage)
        if (alerts.statuses.isEmpty()) stopSelf()
    }

    private fun stopMonitoring() {
        handler.removeCallbacks(signalLost)
        if (providers.isNotEmpty()) {
            locations.removeUpdates(this)
            providers.clear()
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration(attributes: AudioAttributes) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        }
        if (!vibrator.hasVibrator()) return
        val wave = longArrayOf(200L, 800L)
        try {
            vibrator.vibrate(VibrationEffect.createWaveform(wave, 0), attributes)
            vibrating = vibrator
        } catch (_: SecurityException) {
            return
        }
    }

    private fun startSound(attributes: AudioAttributes) {
        val media = MediaPlayer()
        player = media
        try {
            media.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            media.setAudioAttributes(attributes)
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION)
                ?: return soundFailed()
            media.setDataSource(this, uri)
            media.isLooping = true
            media.setOnPreparedListener {
                if (it === player) it.start()
            }
            media.setOnErrorListener { playback, _, _ ->
                if (playback === player) {
                    soundFailed()
                    publish()
                }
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
        soundUnavailable = true
    }

    private fun releasePlayer() {
        val media = player ?: return
        player = null
        media.release()
    }

    override fun onDestroy() {
        schedule(null)
        alarmVolume.update(false)
        stopMonitoring()
        releasePlayer()
        vibrating?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        alerts.statuses.forEach { notifications.cancel(it.id) }
        mutableState.value = MonitorState(error = mutableState.value.error)
        super.onDestroy()
    }

    private fun promote(id: Int, notification: Notification) {
        ServiceCompat.startForeground(this, id, notification,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
    }

    private fun notification(items: List<TripStatus>): Notification {
        val single = items.singleOrNull()
        return notificationBuilder(MONITOR_CHANNEL, single)
            .setContentTitle(single?.trip?.name ?: "${items.size} active alerts")
            .setContentText(single?.stage ?: "Tracking your locations")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun alarmNotification(status: TripStatus): Notification =
        notificationBuilder(ALARM_CHANNEL, status)
            .setContentTitle(status.trip.name)
            .setContentText(if (status.stage == "Alarm sound unavailable") status.stage else if (status.trip.exit) "You left the area" else "You entered the area")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (status.fullScreen) {
                    val open = PendingIntent.getActivity(this@TripService, status.id,
                        Intent(this@TripService, AlarmActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                    setContentIntent(open)
                    setFullScreenIntent(open, true)
                }
            }
            .build()

    private fun notificationBuilder(channel: String, status: TripStatus?): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (status != null) {
            val stop = PendingIntent.getService(this, status.id,
                stopIntent(this, status.id), PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, if (status.ringing) "Dismiss" else "Stop", stop)
        }
        return builder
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
            AlarmDisplay.parse(getStringExtra(AlarmDisplay.KEY)),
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
        private const val MONITOR_NOTIFICATION = 1
        private const val EXTRA_ID = "alertId"
        private val mutableState = MutableStateFlow(MonitorState())
        val state = mutableState.asStateFlow()

        fun start(context: Context, trip: Trip) {
            val intent = Intent(context, TripService::class.java)
                .putExtra(EXTRA_NAME, trip.name)
                .putExtra(EXTRA_LAT, trip.lat)
                .putExtra(EXTRA_LON, trip.lon)
                .putExtra(EXTRA_RADIUS, trip.radius)
                .putExtra(EXTRA_EXIT, trip.exit)
                .putExtra(EXTRA_VIBRATE, trip.vibrate)
                .putExtra(EXTRA_SOUND, trip.sound)
                .putExtra(AlarmDisplay.KEY, trip.display?.name)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: SecurityException) {
                mutableState.value = mutableState.value.copy(error = "Allow location access to start")
            } catch (_: IllegalStateException) {
                mutableState.value = mutableState.value.copy(error = "Open the app to start a trip")
            }
        }

        private fun stopIntent(context: Context, id: Int) =
            Intent(context, TripService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, id)

        fun stop(context: Context, id: Int) {
            context.startService(stopIntent(context, id))
        }
    }
}
