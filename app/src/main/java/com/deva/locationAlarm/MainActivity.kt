package com.deva.locationAlarm

import android.Manifest.permission.*
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Vibrator
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat

class MainActivity: ComponentActivity() {
    private var backgroundRestricted by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        backgroundRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val night = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if(night) Dark else Light) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                    LocationAlarm(night, backgroundRestricted)
                }
            }
        }
    }
}

internal val Light = lightColorScheme(
    primary=Color(0xffac390e),onPrimary=Color.White,secondary=Color(0xff17463c),
    onSecondary=Color.White,background=Color(0xfffaf8f0),surface=Color(0xfffaf8f0),
    surfaceContainer=Color.White,surfaceVariant=Color(0xffe6ebe1),
    primaryContainer=Color(0xffffe2cb),onPrimaryContainer=Color(0xff80320e),
    onSurface=Color(0xff142f29),onBackground=Color(0xff142f29),
    onSurfaceVariant=Color(0xff50625a),outlineVariant=Color(0xffcdd5ca),outline=Color(0xff63756a)
)

internal val Dark = darkColorScheme(
    primary=Color(0xffffa479),onPrimary=Color(0xff471500),secondary=Color(0xffafe1cd),
    onSecondary=Color(0xff0c372d),background=Color(0xff0f201d),surface=Color(0xff0f201d),
    surfaceContainer=Color(0xff203530),surfaceVariant=Color(0xff2c453e),
    primaryContainer=Color(0xff603119),onPrimaryContainer=Color(0xffffd9bf),
    onSurface=Color(0xfff4f6eb),onBackground=Color(0xfff4f6eb),
    onSurfaceVariant=Color(0xffbfd2c7),outlineVariant=Color(0xff435e56),outline=Color(0xff9aaba2)
)

@Composable
fun LocationAlarm(night: Boolean, backgroundRestricted: Boolean) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("local",0) }
    val state by TripService.state.collectAsState()
    var places by remember { mutableStateOf(prefs.readPlaces()) }
    var draft by rememberSaveable { mutableStateOf(prefs.getString("draft",null)) }
    val current = remember(draft) { decode(draft) }
    var radius by rememberSaveable { mutableIntStateOf(current?.radius ?: 500) }
    var exit by rememberSaveable { mutableStateOf(current?.exit ?: false) }
    var vibrate by rememberSaveable { mutableStateOf(current?.vibrate ?: true) }
    var sound by rememberSaveable { mutableStateOf(current?.sound ?: true) }
    var global by remember { mutableStateOf(context.defaultAlarmDisplay()) }
    var display by rememberSaveable { mutableStateOf(current?.display) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var issue by rememberSaveable { mutableStateOf("") }
    val trip = current?.copy(radius=radius,exit=exit,vibrate=vibrate,sound=sound,display=display)
    var adding by rememberSaveable { mutableStateOf(false) }
    val active = state.alerts
    val ringing = active.filter { it.ringing }.map { it.id }
    var batteryDeferred by rememberSaveable(backgroundRestricted) { mutableStateOf(false) }
    fun appSettings() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    if (dialog.isEmpty() && issue.isEmpty() && state.shouldWarnAboutBattery(backgroundRestricted, batteryDeferred)) {
        BatteryWarning(onLater = { batteryDeferred = true }, openSettings = { context.startActivity(appSettings()) })
    }
    var lastRinging by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    LaunchedEffect(ringing) {
        if (ringing.any { it !in lastRinging }) {
            adding = false
            dialog = ""
            issue = ""
        }
        lastRinging = ArrayList(ringing)
    }
    fun choose(t: Trip?) {
        draft=t?.encode()
        display=t?.display
        if(t!=null) {
            radius=t.radius
            exit=t.exit
            vibrate=t.vibrate
            sound=t.sound
        }
        dialog=""
        issue=""
    }
    LaunchedEffect(trip) { prefs.edit().putString("draft",trip?.encode()).apply() }
    fun update(items: List<Trip>) {
        places=items
        prefs.writePlaces(items)
    }
    fun has(p:String) = context.checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED
    fun launchTrip() {
        if(trip == null) return
        val location=context.getSystemService(LocationManager::class.java)
        val audible = context.getSystemService(AudioManager::class.java)
            .getStreamVolume(AudioManager.STREAM_ALARM) > 0 &&
            RingtoneManager.getActualDefaultRingtoneUri(context,RingtoneManager.TYPE_ALARM) != null
        @Suppress("DEPRECATION")
        val haptic = context.getSystemService(Vibrator::class.java).hasVibrator()
        issue = when {
            !trip.hasOutput(audible,haptic) -> "No alert output. Check alarm volume and ringtone, or enable vibration."
            !has(ACCESS_FINE_LOCATION) -> "Allow precise location while using the app so your alarm can track the boundary."
            !NotificationManagerCompat.from(context).areNotificationsEnabled() -> "Allow notifications for trip updates and alarm controls."
            !location.isProviderEnabled(LocationManager.GPS_PROVIDER) -> "Turn on GPS to start your trip."
            active.any { it.trip == trip } -> { adding = false; "" }
            else -> {
                TripService.start(context,trip)
                adding = false
                ""
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { launchTrip() }
    fun start() {
        val permissions=buildList {
            if(!has(ACCESS_FINE_LOCATION)) {add(ACCESS_COARSE_LOCATION);add(ACCESS_FINE_LOCATION)}
            if(Build.VERSION.SDK_INT>=33 && !has(POST_NOTIFICATIONS)) add(POST_NOTIFICATIONS)
        }
        if(permissions.isEmpty()) launchTrip() else permission.launch(permissions.toTypedArray())
    }
    val expanded = state.expandedAlarms
    var managing by remember(ringing) { mutableStateOf(false) }
    if (expanded.isNotEmpty() && !managing && !adding && dialog.isEmpty()) {
        BackHandler { managing = true }
        AlarmPanel(expanded, manage = { managing = true }) { TripService.stop(context, it) }
        return
    }
    if (dialog == "about") {
        AboutPage { dialog = "" }
        return
    }
    if (active.isNotEmpty() && !adding) {
        ActiveTrips(state, night, onAdd = {
            choose(null)
            adding = true
        }, onAbout = { dialog = "about" }, stop = { TripService.stop(context, it) })
        return
    }
    if(dialog=="picker") {
        PlacePicker(trip,radius,places,{dialog=""}) {name,lat,lon ->
            choose(Trip(name,lat,lon,radius,exit,vibrate,sound,display))
        }
        return
    }
    val closeEditor: (() -> Unit)? = if (adding && active.isNotEmpty()) {
        { adding = false; dialog = ""; issue = "" }
    } else null
    if (closeEditor != null) BackHandler(onBack = closeEditor)
    TripHome(night,trip,exit,radius,places.any{it.samePin(trip)},sound,vibrate,
        {dialog="picker"},{dialog="saved"},{dialog="settings"},{dialog="tripOptions"},{dialog="save"},
        {exit=it},{radius=it},{dialog="radius"},{start()},{choose(null)},
        state.error,closeEditor)
    if(issue.isNotEmpty()) AlertDialog(onDismissRequest={issue=""},title={Text("Before you start")},
        text={Text(issue)},confirmButton={TextButton(onClick={
            val intent=if(issue.startsWith("No alert")) Intent(Settings.ACTION_SOUND_SETTINGS)
                else if(issue.startsWith("Turn on")) Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                else appSettings()
            issue=""
            context.startActivity(intent)
        }){Text("Open settings")}},dismissButton={TextButton(onClick={issue=""}){Text("Cancel")}})
    when(dialog){
        "settings" -> DisplaySettings(global, { mode ->
            global = mode
            prefs.edit().putString(AlarmDisplay.KEY, mode.name).apply()
        }, { dialog = "about" }, { dialog = "" })
        "tripOptions" -> AlertDialog(onDismissRequest={dialog=""},title={Text("Trip options")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                DisplayChoices(display, global) { display = it }
                Option("Play alarm sound",sound) {sound=it;if(!it) vibrate=true}
                Option("Vibrate",vibrate) {vibrate=it;if(!it) sound=true}
                Text("After 1 minute without dismissal, the alarm uses maximum alarm volume and vibrates, even in vibration-only mode. This also affects other alarms until you dismiss it.",fontSize=15.sp)
            }
        },confirmButton={TextButton(onClick={dialog=""}){Text("Done")}})
        "save" -> if(trip!=null) {
            var name by rememberSaveable { mutableStateOf(trip.name.take(60)) }
            AlertDialog(onDismissRequest={dialog=""},title={Text("Save place")},text={
                OutlinedTextField(name,{name=it.take(60)},label={Text("Place name")},singleLine=true)
            },confirmButton={TextButton(enabled=name.isNotBlank(),onClick={
                val named=trip.copy(name=name.trim())
                update(savePlace(places,named))
                choose(named)
            }){Text("Save")}},dismissButton={TextButton(onClick={dialog=""}){Text("Cancel")}})
        }
        "saved" -> AlertDialog(onDismissRequest={dialog=""},title={Text("Saved places")},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if(places.isEmpty()) Text("Choose a destination, then tap the bookmark to save it here.")
                places.forEach {p->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable{choose(p)}.padding(vertical=12.dp)){
                            Text(p.name,fontWeight=FontWeight.Bold)
                            Text((if(p.exit)"Leaving" else "Arriving")+" · "+metres(p.radius.toFloat()))
                        }
                        IconButton(onClick={update(places-p)}){Icon(Icons.Rounded.BookmarkRemove,"Remove "+p.name)}
                    }
                }
            }
        },confirmButton={TextButton(onClick={dialog=""}){Text("Close")}})
        "radius" -> CustomRadius(radius,{dialog=""}) {radius=it;dialog=""}
    }
}

internal fun MonitorState.shouldWarnAboutBattery(restricted: Boolean, deferred: Boolean) =
    restricted && !deferred && alerts.none { it.ringing }

@Composable
private fun BatteryWarning(onLater: () -> Unit, openSettings: () -> Unit) {
    var unavailable by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Battery restrictions detected") },
        text = {
            Text(if (unavailable) "Open Settings → Apps → Location Alarm → Battery and allow background activity."
                else "Android is restricting Location Alarm. Tracking may stop when the screen is off. In the app’s battery settings, allow background activity or select Unrestricted.")
        },
        confirmButton = {
            if (!unavailable) TextButton(onClick = {
                try {
                    openSettings()
                } catch (_: ActivityNotFoundException) {
                    unavailable = true
                } catch (_: SecurityException) {
                    unavailable = true
                }
            }) { Text("Open settings") }
        },
        dismissButton = { TextButton(onClick = onLater) { Text("Later") } }
    )
}

@Composable private fun Option(label:String,value:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Switch(value,onChange,modifier=Modifier.semantics { contentDescription=label })
    }
}

@Composable
private fun AboutPage(back: () -> Unit) {
    val context = LocalContext.current
    val email = "devaraju.bolisetti@gmail.com"
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    var noMail by remember { mutableStateOf(false) }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("About", style = MaterialTheme.typography.titleLarge)
        }
        RailJourney(isSystemInDarkTheme(), Modifier.clip(RoundedCornerShape(26.dp)))
        Text("Location Alarm", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("Version $version", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Set alerts for arriving at or leaving a place. Each alert keeps ringing until you dismiss it.")
        HorizontalDivider()
        Text("Developer contact", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.text.selection.SelectionContainer { Text(email) }
        Button(onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
            } catch (_: android.content.ActivityNotFoundException) {
                noMail = true
            }
        }) { Text("Email developer") }
        if (noMail) Text("No email app found. Press and hold the address to copy it.")
        Text("Map data © OpenStreetMap contributors", style = MaterialTheme.typography.bodySmall)
    }
}
