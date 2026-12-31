package com.deva.locationAlarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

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
internal fun ScrollableOptions(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val height = scroll.viewportSize.toFloat()
    val limit = scroll.maxValue.toFloat()
    val overflow = height > 0 && limit > 0
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(end = if (overflow) 24.dp else 0.dp).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
        if (overflow) {
            val minimum = with(LocalDensity.current) { 40.dp.toPx() }
            val thumb = (height * height / (height + limit)).coerceAtLeast(minimum).coerceAtMost(height * .9f)
            val travel = height - thumb
            val colors = MaterialTheme.colorScheme
            val drag = rememberDraggableState { delta -> scroll.dispatchRawDelta(delta * limit / travel) }
            Canvas(
                Modifier.matchParentSize().wrapContentWidth(Alignment.End).width(48.dp).offset(x = 12.dp)
                    .semantics {
                        contentDescription = "Scroll options"
                        progressBarRangeInfo = ProgressBarRangeInfo(scroll.value.toFloat(), 0f..limit)
                        setProgress { scroll.dispatchRawDelta(it.coerceIn(0f, limit) - scroll.value) != 0f }
                    }
                    .draggable(drag, Orientation.Vertical)
                    .pointerInput(thumb, limit) {
                        detectTapGestures { point ->
                            val target = ((point.y - thumb / 2) / travel).coerceIn(0f, 1f)
                            scroll.dispatchRawDelta(target * limit - scroll.value)
                        }
                    }
            ) {
                val top = travel * scroll.value / limit
                val x = size.width / 2
                val radius = 3.dp.toPx()
                drawLine(colors.outlineVariant, Offset(x, radius), Offset(x, height - radius), 3.dp.toPx(), StrokeCap.Round)
                drawLine(colors.primary, Offset(x, top + radius), Offset(x, top + thumb - radius), radius * 2, StrokeCap.Round)
            }
        }
    }
}
