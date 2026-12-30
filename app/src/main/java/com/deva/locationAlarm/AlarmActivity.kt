package com.deva.locationAlarm

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

class AlarmActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < 27) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        enableEdgeToEdge()
        setContent {
            val monitor by TripService.state.collectAsState()
            val alarms = monitor.expandedAlarms
            if (alarms.isEmpty()) {
                LaunchedEffect(Unit) { finish() }
            } else {
                MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) {
                    Surface(Modifier.fillMaxSize()) {
                        AlarmPanel(alarms) { TripService.stop(this@AlarmActivity, it) }
                    }
                }
            }
        }
    }
}

internal val MonitorState.expandedAlarms get() = alerts.filter { it.ringing && it.fullScreen }

@Composable
internal fun AlarmPanel(alarms: List<TripStatus>, manage: (() -> Unit)? = null, dismiss: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val swing by rememberInfiniteTransition(label = "Bell").animateFloat(
        -13f, 13f, infiniteRepeatable(tween(340), RepeatMode.Reverse), label = "Ring"
    )
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AndroidView(factory = { TextClock(it).apply { textSize = 32f } },
            update = { it.setTextColor(colors.onSurface.toArgb()) })
        Spacer(Modifier.height(24.dp))
        Icon(Icons.Rounded.NotificationsActive, null,
            Modifier.size(96.dp).background(colors.primaryContainer, CircleShape).padding(20.dp).rotate(swing),
            tint = colors.onPrimaryContainer)
        alarms.forEach { alarm ->
            key(alarm.id) {
                Spacer(Modifier.height(24.dp))
                Text(if (alarm.trip.exit) "You left the area" else "You arrived", color = colors.primary,
                    style = MaterialTheme.typography.titleLarge)
                Text(alarm.trip.name, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center)
                alarm.distance?.let { Text("${metres(it)} from the pin at trigger", color = colors.onSurfaceVariant) }
                if (alarm.stage == "Alarm sound unavailable") Text(alarm.stage, color = colors.error)
                Spacer(Modifier.height(20.dp))
                Button(onClick = { dismiss(alarm.id) }, modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth().heightIn(min = 64.dp)) {
                    Text("Dismiss alarm", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (manage != null) TextButton(onClick = manage) { Text("Manage alerts") }
    }
}
