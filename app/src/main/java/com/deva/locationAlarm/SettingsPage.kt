package com.deva.locationAlarm

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

internal enum class BatteryStatus(val label: String, val detail: String) {
    OPTIMIZED("Optimized", "Android manages battery use. If tracking works with your screen off, keep this setting."),
    RESTRICTED("Restricted", "Android is limiting background activity. You may miss trip alerts when the screen is off."),
    EXEMPT("Not optimized", "Location Alarm is exempt from Android battery optimization. This may use more battery.")
}

internal fun batteryStatus(restricted: Boolean, exempt: Boolean) = when {
    restricted -> BatteryStatus.RESTRICTED
    exempt -> BatteryStatus.EXEMPT
    else -> BatteryStatus.OPTIMIZED
}

private enum class Page(val title: String) {
    HOME("Settings"), DISPLAY("Alarm display"), TONE("Alarm tone"), BATTERY("Battery optimization"),
    ACCESS("Full-screen access"), NOTIFICATIONS("Notifications"), ABOUT("About Location Alarm")
}

@Composable
internal fun SettingsRow(icon: ImageVector, title: String, summary: String, accent: Boolean = false, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
        .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(36.dp).background(
            if (accent) colors.primaryContainer else colors.surfaceVariant, CircleShape).padding(8.dp),
            tint = if (accent) colors.primary else colors.secondary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun Group(label: String, content: @Composable ColumnScope.() -> Unit) {
    Text(label, Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.secondary)
    Column(Modifier.fillMaxWidth().mistPanel(), content = content)
}

@Composable
private fun DividerLine() = HorizontalDivider(Modifier.padding(start = 60.dp, end = 14.dp))

@Composable
internal fun SettingsPage(global: AlarmDisplay, restricted: Boolean, change: (AlarmDisplay) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("local", 0) }
    val manager = context.getSystemService(NotificationManager::class.java)
    val appUri = Uri.fromParts("package", context.packageName, null)
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var tone by remember { mutableStateOf(context.alarmTone()) }
    var draftTone by rememberSaveable { mutableStateOf(tone) }
    var draftDisplay by rememberSaveable { mutableStateOf(global) }
    var exempt by remember { mutableStateOf(false) }
    var fullAccess by remember { mutableStateOf(true) }
    var notificationState by remember { mutableStateOf("") }
    var error by remember(page) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        manager.createTripChannels()
        exempt = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        fullAccess = Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
        val importance = manager.getNotificationChannel(ALARM_CHANNEL)?.importance ?: NotificationManager.IMPORTANCE_NONE
        notificationState = when {
            !manager.areNotificationsEnabled() -> "Off"
            importance == NotificationManager.IMPORTANCE_NONE -> "Trip alarms off"
            importance >= NotificationManager.IMPORTANCE_HIGH -> "High priority"
            else -> "Reduced priority"
        }
    }
    val battery = batteryStatus(restricted, exempt)
    fun open(intent: Intent) {
        error = false
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            error = true
        } catch (_: SecurityException) {
            error = true
        }
    }
    fun appInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
    fun back() {
        if (page == Page.HOME) close() else page = Page.HOME
    }
    if (page == Page.ABOUT) {
        AboutPage { back() }
        return
    }
    BackHandler { back() }
    val colors = MaterialTheme.colorScheme
    val editor = page == Page.TONE || page == Page.DISPLAY
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { back() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack,
                        if (page == Page.HOME) "Back to trip" else "Back to Settings")
                }
                Text(page.title, style = if (page == Page.HOME) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            key(page) {
                ScrollableOptions(Modifier.weight(1f)) {
                    when (page) {
                        Page.HOME -> {
                            Group("Alarms") {
                                SettingsRow(Icons.Rounded.PhoneAndroid, Page.DISPLAY.title, global.label, true) {
                                    draftDisplay = global
                                    page = Page.DISPLAY
                                }
                                DividerLine()
                                SettingsRow(Icons.Rounded.MusicNote, Page.TONE.title, tone.label, true) {
                                    draftTone = tone
                                    page = Page.TONE
                                }
                            }
                            Group("Device settings") {
                                SettingsRow(Icons.Rounded.BatteryChargingFull, Page.BATTERY.title, battery.label) { page = Page.BATTERY }
                                DividerLine()
                                SettingsRow(Icons.Rounded.Lock, Page.ACCESS.title,
                                    if (fullAccess) "Allowed by Android" else "Off") { page = Page.ACCESS }
                                DividerLine()
                                SettingsRow(Icons.Rounded.Notifications, Page.NOTIFICATIONS.title, notificationState) { page = Page.NOTIFICATIONS }
                            }
                            Group("Appearance") {
                                Row(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
                                    Appearance.entries.forEach { option ->
                                        val selected = LocalAppearance.current == option
                                        Box(Modifier.weight(1f).background(if (selected) colors.primaryContainer
                                            else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(18.dp))
                                            .selectable(selected, role = Role.RadioButton) {
                                                prefs.edit().putString("appearance", option.name).apply()
                                            }.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                                            Text(option.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }
                            }
                            Group("App") {
                                SettingsRow(Icons.Rounded.Info, Page.ABOUT.title, "") { page = Page.ABOUT }
                            }
                        }
                        Page.DISPLAY -> {
                            Text("Trips use this default unless you choose a different display in Trip options.")
                            Group("Default alarm display") {
                                Box(Modifier.padding(14.dp)) { DisplayChoices(draftDisplay, null) { it?.let { draftDisplay = it } } }
                            }
                            if (draftDisplay.fullScreen(true)) Text("Anyone holding your locked phone can see the destination and dismiss the alarm.")
                            if (draftDisplay.fullScreen(false)) Text("Android may show a banner over other apps. Tap it to open the alarm.")
                            if (!fullAccess && draftDisplay != AlarmDisplay.NORMAL) Text("Full-screen access is off. Check Device settings to enable it.", color = colors.error)
                        }
                        Page.TONE -> TonePicker(draftTone) { draftTone = it }
                        Page.BATTERY -> {
                            Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceVariant) {
                                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.BatteryChargingFull, null, Modifier.size(40.dp), tint = colors.secondary)
                                    Text(battery.label, style = MaterialTheme.typography.titleLarge)
                                    Text(battery.detail)
                                }
                            }
                            Text("In App info, open Battery or Battery saver. If alerts are delayed, choose Unrestricted or No restrictions.")
                            Button(onClick = { appInfo() }, modifier = Modifier.fillMaxWidth()) { Text("Open app battery settings") }
                            TextButton(onClick = { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                                Text("Android battery optimization list")
                            }
                        }
                        Page.ACCESS -> {
                            Text(if (fullAccess) "Android allows full-screen alarms." else "Full-screen access is off. Alarms can still appear as notifications.")
                            if (Build.VERSION.SDK_INT >= 34) {
                                Button(onClick = { open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, appUri)) }) {
                                    Text(if (fullAccess) "Manage full-screen access" else "Allow full-screen alarms")
                                }
                            }
                            if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) {
                                Text("Xiaomi may also require Show on Lock screen. In App info, check Other permissions.")
                                TextButton(onClick = { appInfo() }) { Text("Open Xiaomi app info") }
                            }
                        }
                        Page.NOTIFICATIONS -> {
                            Text(notificationState, style = MaterialTheme.typography.titleLarge)
                            Text("Enable Trip alarms and choose high importance or pop-up alerts. Trip tracking stays quiet.")
                            Button(onClick = {
                                if (!manager.areNotificationsEnabled()) open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                else open(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .putExtra(Settings.EXTRA_CHANNEL_ID, ALARM_CHANNEL))
                            }) { Text("Alarm notification settings") }
                        }
                        Page.ABOUT -> Unit
                    }
                    if (error) Text("Open Android Settings → Apps → Location Alarm to review access.", color = colors.error)
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editor) TextButton(onClick = { back() }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(onClick = {
                    when (page) {
                        Page.TONE -> {
                            tone = draftTone
                            prefs.edit().putString(AlarmTone.KEY, tone.name).apply()
                        }
                        Page.DISPLAY -> change(draftDisplay)
                        else -> Unit
                    }
                    back()
                }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary)) {
                    Text(if (editor) "Save" else "Done", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun TonePicker(selected: AlarmTone, choose: (AlarmTone) -> Unit) {
    val context = LocalContext.current
    val player = remember { AlarmPlayback(context) }
    var playing by remember { mutableStateOf<AlarmTone?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun stop() {
        player.stop()
        playing = null
    }
    DisposableEffect(player) { onDispose { player.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { stop() }
    LaunchedEffect(playing) {
        if (playing != null) {
            delay(4000)
            stop()
        }
    }
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(88.dp).background(colors.surfaceVariant, RoundedCornerShape(20.dp)).padding(16.dp)) {
        repeat(44) { i ->
            val x = (i + .5f) * size.width / 44
            val amplitude = 2.dp.toPx() + abs(sin(i * .245f) * sin(i * 1.9f)) * size.height * .42f
            drawLine(if (i < 18) colors.primary else colors.secondary,
                Offset(x, center.y - amplitude), Offset(x, center.y + amplitude), 3.dp.toPx(), StrokeCap.Round)
        }
    }
    Text("Tap play to preview a tone. Your saved choice applies to all trips.")
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
        Column(Modifier.selectableGroup()) {
            AlarmTone.entries.forEachIndexed { index, tone ->
                if (index > 0) DividerLine()
                val active = playing == tone
                Row(Modifier.fillMaxWidth().background(if (tone == selected) colors.surfaceVariant else colors.surfaceContainer),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        stop()
                        failed = false
                        if (!active) {
                            playing = tone
                            player.play(tone, preview = true) { success ->
                                playing = null
                                failed = !success
                            }
                        }
                    }) {
                        Icon(if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            if (active) "Stop preview" else "Preview ${tone.label}", tint = colors.secondary)
                    }
                    Row(Modifier.weight(1f).selectable(selected == tone, role = Role.RadioButton) {
                        stop()
                        failed = false
                        choose(tone)
                    }.heightIn(min = 68.dp).padding(end = 14.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(tone.label, style = MaterialTheme.typography.titleMedium)
                            Text(tone.detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                        RadioButton(selected == tone, onClick = null)
                    }
                }
            }
        }
    }
    if (failed) Text("Couldn’t play this tone. Try another or check your phone’s alarm settings.", color = colors.error)
}
