package com.deva.locationAlarm

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.roundToInt
import kotlin.math.abs

private val c @Composable get()=MaterialTheme.colorScheme
private val round=RoundedCornerShape(18.dp)

@Composable private fun Page(body:@Composable ColumnScope.()->Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter){
        Column(Modifier.widthIn(max=550.dp).fillMaxHeight().verticalScroll(rememberScrollState())
            .padding(horizontal=14.dp).padding(top=10.dp,bottom=20.dp),content=body)
    }
}

@Composable private fun Header(actions:@Composable RowScope.()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(ImageVector.vectorResource(R.drawable.ic_launcher),null,Modifier.size(34.dp).clip(CircleShape),tint=Color.Unspecified)
        Spacer(Modifier.width(7.dp))
        Text("Location Alarm",Modifier.weight(1f),fontWeight=FontWeight.ExtraBold,letterSpacing=(-.6).sp,fontSize=21.sp)
        actions()
    }
}

@Composable private fun Label(s:String) {
    Text(s,fontWeight=FontWeight.SemiBold,fontSize=16.sp,letterSpacing=(-.2).sp)
}

@Composable private fun BigAction(label:String,icon:ImageVector,action:()->Unit){
    Button(action,Modifier.fillMaxWidth().heightIn(min=54.dp),shape=round,
        colors=ButtonDefaults.buttonColors(containerColor=c.secondary,contentColor=c.onSecondary)) {
        Text(label,fontSize=18.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Icon(icon,null)
    }
}

@Composable
internal fun TripHome(trip:Trip?, exit:Boolean, radius:Int, bookmarked:Boolean,sound:Boolean,vibrate:Boolean,
    onPick:()->Unit,onSaved:()->Unit,settings:()->Unit,tripOptions:()->Unit,onSave:()->Unit,onExit:(Boolean)->Unit,
    onRadius:(Int)->Unit,onPin:(PickerPlace)->Unit,start:()->Unit,clear:()->Unit,error:String, closeEditor: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        val mapHeight = (maxHeight - 494.dp).coerceIn(170.dp, 410.dp)
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box {
                PickerMap(trip?.let { PickerPlace(it.name, it.lat, it.lon) }, radius, 0, false, onPick, onPin,
                    Modifier.fillMaxWidth().height(mapHeight), compact = true)
                Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(c.background, c.background.copy(alpha = .82f), Color.Transparent))).padding(horizontal = 6.dp)) {
                    Header {
                        IconButton(onSaved, Modifier.background(c.surface.copy(alpha=.86f),CircleShape)){Icon(Icons.Rounded.Bookmarks,"Saved places")}
                        Spacer(Modifier.width(6.dp))
                        IconButton(settings, Modifier.background(c.surface.copy(alpha=.86f),CircleShape)){Icon(Icons.Rounded.Settings,"Settings")}
                    }
                }
            }
            if (closeEditor != null) TextButton(onClick = closeEditor) { Text("Back to active alerts") }
            Row(Modifier.fillMaxWidth().mistPanel().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick=onPick).heightIn(min=68.dp).padding(horizontal=10.dp,vertical=9.dp),
                    verticalArrangement=Arrangement.Center) {
                    Text(trip?.name ?: "Where to?", fontSize=21.sp, fontWeight=FontWeight.Bold,
                        maxLines=2, overflow=TextOverflow.Ellipsis, letterSpacing=(-.6).sp)
                    Text(trip?.let { PickerPlace(it.name,it.lat,it.lon).coordinateLabel() } ?: "Search or pick on map",
                        color=c.onSurfaceVariant, fontSize=13.sp, lineHeight=18.sp)
                }
                if (trip==null) IconButton(onPick) { Icon(Icons.Rounded.Search,"Search places") }
                else {
                    IconButton(onSave){Icon(if(bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        if(bookmarked)"Edit saved place" else "Save place",tint=c.primary)}
                    IconButton(clear){Icon(Icons.Rounded.Close,"Clear destination",Modifier.size(21.dp))}
                }
            }
            Column(Modifier.fillMaxWidth().mistPanel().padding(14.dp)) {
                Row(Modifier.fillMaxWidth().selectableGroup().background(c.surfaceVariant,round).padding(4.dp)){
                    listOf(false,true).forEach { leaving ->
                        val selected=exit==leaving
                        val shape = RoundedCornerShape(15.dp)
                        val tint = if (selected) c.primary else c.onSurfaceVariant
                        Row(Modifier.weight(1f).clip(shape).then(if (selected) Modifier.background(c.primaryContainer)
                            .border(1.dp,c.primary.copy(alpha=.45f),shape) else Modifier)
                            .selectable(selected,role=Role.RadioButton){onExit(leaving)}.heightIn(min=48.dp).padding(6.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                            Icon(if(leaving)Icons.Rounded.NorthEast else Icons.Rounded.SouthWest,null,Modifier.size(20.dp),tint=tint)
                            Spacer(Modifier.width(8.dp))
                            Text(if(leaving)"Leave" else "Arrive",fontWeight=FontWeight.Bold,color=tint)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                RadiusEditor(radius,onRadius)
                SettingsRow(Icons.Rounded.Tune,"Trip options",when {
                    sound && vibrate -> "Sound & vibration"
                    sound -> "Sound only"
                    else -> "Vibration only"
                },open=tripOptions)
                if(error.isNotEmpty()) Text(error,color=c.error)
                BigAction(if(trip==null)"Choose destination" else "Start trip",Icons.AutoMirrored.Rounded.ArrowForward,
                    if(trip==null)onPick else start)
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun RadiusEditor(radius:Int, onRadius:(Int)->Unit) {
    val focus = LocalFocusManager.current
    var input by remember(radius) { mutableStateOf(radius.toString()) }
    val valid = parseRadius(input) != null
    fun select(value:Int) {
        focus.clearFocus()
        input = value.toString()
        onRadius(value)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Label("Alarm radius") }
        OutlinedTextField(input, { text ->
            if (text.length <= 5 && text.all(Char::isDigit)) {
                input = text
                parseRadius(text)?.let(onRadius)
            }
        }, modifier = Modifier.width(142.dp).onFocusChanged { if (!it.isFocused) input = radius.toString() },
            suffix={ Text("m") }, trailingIcon={Icon(Icons.Rounded.Edit,"Distance in metres",Modifier.size(17.dp))},
            shape=round, singleLine=true, isError=!valid,
            textStyle=MaterialTheme.typography.titleMedium.copy(color=c.primary,fontWeight=FontWeight.Bold),
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number,imeAction=ImeAction.Done),
            keyboardActions=KeyboardActions(onDone={focus.clearFocus()}))
    }
    if (!valid) Text("Enter 50 to 50,000 m. Current radius: $radius m",color=c.error,style=MaterialTheme.typography.bodySmall)
    Slider(value=radiusPosition(radius).toFloat(),onValueChange={select(radiusStops[it.roundToInt()])},
        valueRange=0f..radiusStops.lastIndex.toFloat(),steps=radiusStops.size-2,
        modifier=Modifier.semantics { stateDescription="$radius metres" },
        thumb = {
            Box(Modifier.size(24.dp).background(c.primary.copy(alpha=.16f),CircleShape)
                .padding(2.dp).background(c.primary,CircleShape).border(2.dp,c.surface,CircleShape))
        },
        track = { slider ->
            Box(Modifier.fillMaxWidth().height(6.dp).background(c.outlineVariant,CircleShape)) {
                Box(Modifier.fillMaxWidth(slider.value / radiusStops.lastIndex).fillMaxHeight()
                    .background(c.primary,CircleShape))
            }
        })
    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
        listOf("50 m","1 km","50 km").forEach { Text(it,style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant) }
    }
    Spacer(Modifier.height(6.dp))
    RadiusOptions(radius,::select)
}

@Composable
private fun RadiusOptions(radius: Int, onRadius: (Int) -> Unit) {
    val options = listOf(50, 100, 500, 1000, 2000)
    Layout(modifier = Modifier.fillMaxWidth().selectableGroup(), content = {
        options.forEach { metres ->
            val selected = metres == radius
            Box(
                Modifier.clip(round)
                    .background(if (selected) c.primaryContainer else Color.Transparent)
                    .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outlineVariant, round)
                    .selectable(selected, role = Role.RadioButton) { onRadius(metres) }
                    .heightIn(min = 48.dp).padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (metres % 1000 == 0) "${metres / 1000} km" else "$metres m",
                    fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    color = if (selected) c.onPrimaryContainer else c.onSurface
                )
            }
        }
    }) { children, constraints ->
        val gap = 5.dp.roundToPx()
        val width = constraints.maxWidth
        val required = children.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val columns = listOf(5, 3, 2, 1).first { it == 1 || it * required + (it - 1) * gap <= width }
        val cellWidth = (width - (columns - 1) * gap) / columns
        val cells = children.map { it.measure(Constraints.fixedWidth(cellWidth)) }
        val rowHeight = cells.maxOf { it.height }
        val rows = (cells.size + columns - 1) / columns
        layout(width, rows * rowHeight + (rows - 1) * gap) {
            cells.forEachIndexed { index, cell ->
                val column = index % columns
                val row = index / columns
                cell.placeRelative(column * (cellWidth + gap), row * (rowHeight + gap))
            }
        }
    }
}

@Composable
fun ActiveTrips(monitor: MonitorState, onAdd: () -> Unit, onAbout: () -> Unit, stop: (Int) -> Unit) {
    val alerts = monitor.alerts.sortedByDescending { it.ringing }
    var detailId by rememberSaveable { mutableIntStateOf(0) }
    val detail = alerts.singleOrNull() ?: alerts.find { it.id == detailId }
    LaunchedEffect(alerts.filter { it.ringing }.map { it.id }) { detailId = 0 }
    if (detail != null && alerts.size > 1) androidx.activity.compose.BackHandler { detailId = 0 }
    key(detail?.id, alerts.firstOrNull { it.ringing }?.id) {
        Page {
            Header {
                IconButton(onAbout) { Icon(Icons.Rounded.Info, "About Location Alarm") }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (detail != null && alerts.size > 1) {
                    TextButton(onClick = { detailId = 0 }, modifier = Modifier.weight(1f)) { Text("All alerts") }
                } else {
                    Text(if (alerts.size == 1) "1 active alert" else "${alerts.size} active alerts",
                        Modifier.weight(1f), fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(onClick = onAdd) {
                    Icon(Icons.Rounded.Add, null)
                    Text("Add alert")
                }
            }
            if (monitor.error.isNotBlank()) Text(monitor.error, color = c.error)
            Spacer(Modifier.height(12.dp))
            if (detail != null) {
                if (detail.ringing) BigAction("Dismiss alarm", Icons.Rounded.StopCircle) { stop(detail.id) }
                ActiveTripDetail(detail) { stop(detail.id) }
            } else {
                alerts.forEach { state ->
                    val trip = state.trip
                    Surface(shape = round, color = if (state.ringing) c.primaryContainer else c.surfaceContainer,
                        border = BorderStroke(1.dp, c.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(state.stage, color = c.primary, fontWeight = FontWeight.Bold)
                            Text(trip.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text((if (trip.exit) "Leave" else "Arrive") + " · " + metres(trip.radius.toFloat()) + " radius")
                            if (!state.ringing) state.distance?.let { Text(metres(remaining(trip, it)) + " to boundary") }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton({ detailId = state.id }, Modifier.weight(1f)) { Text("Details") }
                                Button({ stop(state.id) }, Modifier.weight(1f)) {
                                    Text(if (state.ringing) "Dismiss" else "Stop")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ActiveTripDetail(state:TripStatus,stop:()->Unit){
    val t=state.trip
    val d=state.distance
    val lost=state.stage=="GPS signal lost" || state.stage=="Turn on location"

    Spacer(Modifier.height(12.dp))
    PickerMap(PickerPlace(t.name, t.lat, t.lon), t.radius, 0, false, {}, {},
        Modifier.fillMaxWidth().height(218.dp), compact = true, readOnly = true)
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().mistPanel().padding(18.dp)) {
        Text(state.stage,Modifier.background(c.primaryContainer,CircleShape).padding(horizontal=16.dp,vertical=8.dp),
            fontWeight=FontWeight.Bold,color=c.onPrimaryContainer)
        Spacer(Modifier.height(16.dp))
        Text(t.name,fontSize=29.sp,lineHeight=35.sp,letterSpacing=(-.7).sp,fontWeight=FontWeight.Bold)
        Text((if(t.exit)"Leave" else "Arrive")+" · "+metres(t.radius.toFloat())+" radius",color=c.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        val left=d?.let { remaining(t,it) }
        val waiting=state.stage.endsWith("to arm")
        val headline=when {
            state.ringing->if(t.exit)"You’ve left" else "You’re here"
            lost || left==null->"—"
            waiting->metres(abs(d-t.radius))
            else->metres(left)
        }
        Text(headline,fontWeight=FontWeight.ExtraBold,fontSize=if(state.ringing)45.sp else 57.sp,lineHeight=62.sp,letterSpacing=(-2).sp)
        Text(when{
            state.ringing->"Location alarm"
            lost->"Looking for a fresh location"
            waiting->"to the boundary"
            left==0f->"Checking your location"
            else->"to the alarm boundary"
        },color=c.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        val first=state.initial?.let{remaining(t,it)}?:0f
        val progress=when{
            state.ringing->1f
            waiting || left==null || lost->0f
            first>0->(1f-left/first).coerceIn(0f,1f)
            else->(1f-left/t.radius).coerceIn(0f,1f)
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Rounded.TripOrigin,null,tint=c.secondary)
            BoxWithConstraints(Modifier.weight(1f).padding(horizontal=6.dp),contentAlignment=Alignment.CenterStart){
                Box(Modifier.fillMaxWidth().height(5.dp).background(c.surfaceVariant,CircleShape))
                Box(Modifier.fillMaxWidth(progress).height(5.dp).background(c.secondary,CircleShape))
                Icon(Icons.Rounded.DirectionsTransit,null,Modifier.offset(x=(maxWidth-38.dp)*progress)
                    .size(38.dp).background(c.primaryContainer,CircleShape).padding(7.dp),tint=c.primary)
            }
            Icon(Icons.Rounded.LocationOn,null,tint=c.primary)
        }
        Spacer(Modifier.height(20.dp))
        if(state.accuracy!=null && !lost) Text("GPS accuracy  ±"+metres(state.accuracy),color=c.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        if (!state.ringing) BigAction("End trip",Icons.Rounded.StopCircle,stop)
    }
}
