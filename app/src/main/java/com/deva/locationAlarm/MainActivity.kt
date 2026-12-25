package com.deva.locationAlarm

import android.Manifest.permission.*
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val night = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if(night) Dark else Light) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
                    LocationAlarm(night)
                }
            }
        }
    }
}

private val Light = lightColorScheme(
    primary=Color(0xffac390e),onPrimary=Color.White,secondary=Color(0xff17463c),
    onSecondary=Color.White,background=Color(0xfffaf8f0),surface=Color(0xfffaf8f0),
    surfaceContainer=Color.White,surfaceVariant=Color(0xffe6ebe1),
    primaryContainer=Color(0xffffe2cb),onPrimaryContainer=Color(0xff80320e),
    onSurface=Color(0xff142f29),onBackground=Color(0xff142f29),
    onSurfaceVariant=Color(0xff50625a),outlineVariant=Color(0xffcdd5ca),outline=Color(0xff63756a)
)

private val Dark = darkColorScheme(
    primary=Color(0xffffa479),onPrimary=Color(0xff471500),secondary=Color(0xffafe1cd),
    onSecondary=Color(0xff0c372d),background=Color(0xff0f201d),surface=Color(0xff0f201d),
    surfaceContainer=Color(0xff203530),surfaceVariant=Color(0xff2c453e),
    primaryContainer=Color(0xff603119),onPrimaryContainer=Color(0xffffd9bf),
    onSurface=Color(0xfff4f6eb),onBackground=Color(0xfff4f6eb),
    onSurfaceVariant=Color(0xffbfd2c7),outlineVariant=Color(0xff435e56),outline=Color(0xff9aaba2)
)

@Composable
fun LocationAlarm(night: Boolean) {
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
    var dialog by rememberSaveable { mutableStateOf("") }
    var issue by rememberSaveable { mutableStateOf("") }
    val trip = current?.copy(radius=radius,exit=exit,vibrate=vibrate,sound=sound)
    fun choose(t: Trip?) {
        draft=t?.encode()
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
            else -> {TripService.start(context,trip); ""}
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
    if (state.trip!=null) {
        ActiveTrip(state,night) { TripService.stop(context) }
        return
    }
    if(dialog=="picker") {
        PlacePicker(trip,radius,places,{dialog=""}) {name,lat,lon ->
            choose(Trip(name,lat,lon,radius,exit,vibrate,sound))
        }
        return
    }
    TripHome(night,trip,exit,radius,places.any{it.samePin(trip)},sound,vibrate,
        {dialog="picker"},{dialog="saved"},{dialog="settings"},{dialog="save"},
        {exit=it},{radius=it},{dialog="radius"},{start()},{choose(null)},
        if(state.stage=="Ready") "" else state.stage)
    if(issue.isNotEmpty()) AlertDialog(onDismissRequest={issue=""},title={Text("Before you start")},
        text={Text(issue)},confirmButton={TextButton(onClick={
            val intent=if(issue.startsWith("No alert")) Intent(Settings.ACTION_SOUND_SETTINGS)
                else if(issue.startsWith("Turn on")) Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:"+context.packageName))
            issue=""
            context.startActivity(intent)
        }){Text("Open settings")}},dismissButton={TextButton(onClick={issue=""}){Text("Cancel")}})
    when(dialog){
        "settings" -> AlertDialog(onDismissRequest={dialog=""},title={Text("Alarm options")},text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Option("Play alarm sound",sound) {sound=it;if(!it) vibrate=true}
                Option("Vibrate",vibrate) {vibrate=it;if(!it) sound=true}
                Text("Sound uses your phone’s alarm volume. Location monitoring ends when you stop the trip.",fontSize=15.sp)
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

@Composable private fun Option(label:String,value:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Switch(value,onChange,modifier=Modifier.semantics { contentDescription=label })
    }
}
