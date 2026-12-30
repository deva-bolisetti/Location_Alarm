package com.deva.locationAlarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

internal const val MONITOR_CHANNEL = "trip-tracking"
internal const val ALARM_CHANNEL = "trip-alarms"

internal fun Context.defaultAlarmDisplay() =
    AlarmDisplay.parse(getSharedPreferences("local", 0).getString(AlarmDisplay.KEY, null)) ?: AlarmDisplay.DEFAULT

internal fun NotificationManager.createTripChannels() {
    createNotificationChannel(NotificationChannel(MONITOR_CHANNEL, "Trip tracking", NotificationManager.IMPORTANCE_LOW))
    createNotificationChannel(NotificationChannel(ALARM_CHANNEL, "Trip alarms", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Arrival and departure alerts. Location Alarm plays the alarm tone and vibration."
        setSound(null, null)
    })
}

@Composable
internal fun DisplayChoices(selected: AlarmDisplay?, inherited: AlarmDisplay?, choose: (AlarmDisplay?) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Text(if (inherited == null) "Default alarm display" else "Alarm display", style = MaterialTheme.typography.titleMedium)
        val modes = if (inherited == null) AlarmDisplay.entries else listOf(null) + AlarmDisplay.entries
        modes.forEach { mode ->
            Row(Modifier.fillMaxWidth().selectable(selected == mode, role = Role.RadioButton) { choose(mode) }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected == mode, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(mode?.label ?: "Use default · ${inherited?.label}")
            }
        }
    }
}

@Composable
internal fun DisplaySettings(global: AlarmDisplay, change: (AlarmDisplay) -> Unit, about: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val manager = context.getSystemService(NotificationManager::class.java)
    var fullAccess by remember { mutableStateOf(true) }
    var high by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        manager.createTripChannels()
        fullAccess = Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
        high = manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(ALARM_CHANNEL).importance >= NotificationManager.IMPORTANCE_HIGH
    }
    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            error = true
        } catch (_: SecurityException) {
            error = true
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text("Settings") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DisplayChoices(global, null) { it?.let(change) }
            Text("Trips follow this setting unless you choose a different display in Trip options.")
            if (global.fullScreen(true)) Text("The alarm can show your destination and a Dismiss button while the phone is locked.")
            Text("When unlocked, Android may show a banner over other apps. Tap it to open the alarm.")
            HorizontalDivider()
            if (!fullAccess) Text("Full-screen access is off. Alarms can still appear as notifications.", color = MaterialTheme.colorScheme.error)
            if (Build.VERSION.SDK_INT >= 34) {
                TextButton(onClick = {
                    open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
                }) { Text(if (fullAccess) "Manage full-screen access" else "Allow full-screen alarms") }
            }
            if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) {
                Text("Xiaomi may also require Show on Lock screen. In App info, check Other permissions.")
                TextButton(onClick = {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }) { Text("Open Xiaomi app info") }
            }
            if (!high) Text("Turn on Trip alarms and select high importance or pop-up alerts in Android settings.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = {
                open(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, ALARM_CHANNEL))
            }) { Text("Alarm notification settings") }
            if (error) Text("Open Android Settings → Apps → Location Alarm to review access.")
            TextButton(onClick = about) { Text("About Location Alarm") }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("Done") } })
}
