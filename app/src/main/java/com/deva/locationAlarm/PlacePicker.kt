package com.deva.locationAlarm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.log2

private const val maxMapLatitude = 85.05112878

internal data class PickerPlace(val name: String, val lat: Double, val lon: Double, val detail: String = "", val accuracy: Float? = null) {
    fun isOnMap() = lat in -maxMapLatitude..maxMapLatitude

    fun mapPoint() = GeoPoint(lat.coerceIn(-maxMapLatitude, maxMapLatitude), lon)

    fun coordinateLabel() = String.format(Locale.US, "%.5f, %.5f", lat, lon)
}

private val pickerPlaceSaver = listSaver<PickerPlace?, Any>(
    save = { if (it == null) emptyList() else listOf(it.name, it.lat, it.lon, it.detail, it.accuracy ?: -1f) },
    restore = { PickerPlace(it[0] as String, it[1] as Double, it[2] as Double, it[3] as String, (it[4] as Float).takeIf { a -> a >= 0 }) }
)

@Composable
fun PlacePicker(initial: Trip?, radius: Int, saved: List<Trip>, onBack: () -> Unit, onPick: (String, Double, Double) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(stateSaver = pickerPlaceSaver) {
        mutableStateOf(initial?.let { PickerPlace(it.name, it.lat, it.lon) })
    }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showCoordinates by rememberSaveable { mutableStateOf(false) }
    var cameraRequest by remember { mutableIntStateOf(0) }
    var locating by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }
    var locationJob by remember { mutableStateOf<Job?>(null) }
    var origin by rememberSaveable(stateSaver = pickerPlaceSaver) { mutableStateOf<PickerPlace?>(null) }
    var askedForLocation by rememberSaveable { mutableStateOf(false) }

    fun select(place: PickerPlace, center: Boolean) {
        locationJob?.cancel()
        locating = false
        locationError = null
        selected = place
        if (center) cameraRequest++
    }

    fun locate() {
        if (locating) return
        locating = true
        locationError = null
        locationJob = scope.launch {
            val location = findPickerLocation(context)
            locating = false
            if (location == null) {
                val manager = context.getSystemService(LocationManager::class.java)
                locationError = if (manager != null && !LocationManagerCompat.isLocationEnabled(manager)) {
                    "Location is off. Search or tap the map."
                } else {
                    "No location fix. Search or tap the map."
                }
            } else {
                val here = PickerPlace("Current location", location.latitude, location.longitude,
                    accuracy = location.accuracy.takeIf { location.hasAccuracy() })
                origin = here
                select(here, center = true)
                if (!location.hasAccuracy()) locationError = "Unknown accuracy. Check the pin."
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPickerLocationPermission(context)) {
            locate()
        } else {
            locationError = "Location access is off. Search or tap the map."
        }
    }
    val useLocation: () -> Unit = {
        if (hasPickerLocationPermission(context)) {
            locate()
        } else {
            locationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    LaunchedEffect(Unit) {
        if (selected == null) {
            if (hasPickerLocationPermission(context)) locate()
            else if (!askedForLocation) {
                askedForLocation = true
                useLocation()
            }
        } else if (origin == null && hasPickerLocationPermission(context)) {
            findPickerLocation(context)?.let { location ->
                if (origin == null) origin = PickerPlace("Current location", location.latitude, location.longitude)
            }
        }
    }
    BackHandler(onBack = onBack)

    val headline: @Composable () -> Unit = {
        PickerHeader(onBack, { showSearch = true }, { showCoordinates = true })
    }
    val map: @Composable (Modifier) -> Unit = { modifier ->
        PickerMap(selected, radius, cameraRequest, locating, useLocation, { select(it, center = false) }, modifier)
    }
    val confirmation: @Composable () -> Unit = {
        PickerConfirmation(selected, radius, locating, locationError) { place ->
            onPick(place.name, place.lat, place.lon)
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            if (maxWidth >= 600.dp && maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(0.85f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        headline()
                        Spacer(Modifier.height(16.dp))
                        confirmation()
                    }
                    map(Modifier.weight(1.15f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    headline()
                    Spacer(Modifier.height(8.dp))
                    map(Modifier.fillMaxWidth().weight(1f))
                    confirmation()
                }
            }
        }
    }

    if (showSearch) {
        PickerSearchDialog(origin ?: selected, saved, onClose = { showSearch = false }) {
            select(it, center = true)
            showSearch = false
        }
    }
    if (showCoordinates) {
        PickerCoordinatesDialog(selected, onClose = { showCoordinates = false }) {
            select(it, center = true)
            showCoordinates = false
        }
    }
}

@Composable
private fun PickerHeader(onBack: () -> Unit, onSearch: () -> Unit, onCoordinates: () -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Surface(
                onClick = onSearch,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    Modifier.heightIn(min = 54.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Text("Search places", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        TextButton(onClick = onCoordinates, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Enter coordinates")
        }
    }
}

@Composable
private fun PickerConfirmation(
    place: PickerPlace?,
    radius: Int,
    locating: Boolean,
    locationError: String?,
    onPick: (PickerPlace) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (place == null && !locating && locationError == null) {
            Text("Tap the map to drop a pin", modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        if (place != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.secondaryContainer) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.LocationOn, contentDescription = null)
                }
            }
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    place.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    place.accuracy?.let {
                        "Accuracy ±" + metres(it) + if (pinWarning(it, radius) != null) " · Check the pin" else " · $radius m radius"
                    } ?: (place.coordinateLabel() + " · $radius m radius"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                if (!place.isOnMap()) {
                    Text(
                        "This latitude is outside the map’s coverage.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
        if (locating || locationError != null) {
            Text(
                if (locating) "Finding your location…" else locationError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (locating || locationError?.startsWith("Accuracy ±") == true) colors.onSurfaceVariant else colors.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        if (place != null) Button(
            onClick = { onPick(place) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text("Use this place")
        }
    }
}

@Composable
internal fun PickerMap(
    selected: PickerPlace?,
    radius: Int,
    cameraRequest: Int,
    locating: Boolean,
    onLocate: () -> Unit,
    onPin: (PickerPlace) -> Unit,
    modifier: Modifier,
    compact: Boolean = false,
    readOnly: Boolean = false
) {
    var map by remember { mutableStateOf<MapView?>(null) }
    val currentOnPin by rememberUpdatedState(onPin)
    val currentRadius by rememberUpdatedState(radius)
    val owner = LocalLifecycleOwner.current
    val colors = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val shape = RoundedCornerShape(20.dp)

    val dark = colors.background.luminance() < .5f
    val filter = remember(dark) {
        val matrix = android.graphics.ColorMatrix().apply { setSaturation(.32f) }
        if (dark) matrix.postConcat(android.graphics.ColorMatrix(floatArrayOf(
            -.72f,0f,0f,0f,218f, 0f,-.72f,0f,0f,223f, 0f,0f,-.72f,0f,218f, 0f,0f,0f,1f,0f
        )))
        android.graphics.ColorMatrixColorFilter(matrix)
    }
    DisposableEffect(map, owner) {
        val view = map
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val frameRadius = if (compact) {
        listOf(100, 250, 500, 1000, 2000, 5000, 10000, 20000, 50000).firstOrNull { it >= radius } ?: radius
    } else radius
    LaunchedEffect(map, cameraRequest, if (compact) selected else null, frameRadius) {
        val view = map ?: return@LaunchedEffect
        val place = selected ?: return@LaunchedEffect
        view.showPickerPlace(place, frameRadius)
    }

    Column(modifier) {
        Surface(Modifier.weight(1f).fillMaxWidth(), shape = shape, color = colors.surfaceVariant,
            border = BorderStroke(1.dp, colors.outlineVariant)) {
            Box(Modifier.fillMaxSize().clip(shape)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        createPickerMap(context).apply {
                            if (!readOnly) overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                                override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                                    val place = PickerPlace("Dropped pin", point.latitude, point.longitude)
                                    if (!compact && zoomLevelDouble < pickerZoom(place, currentRadius) - 2) {
                                        showPickerPlace(place, currentRadius)
                                    }
                                    currentOnPin(place)
                                    return true
                                }

                                override fun longPressHelper(point: GeoPoint): Boolean = singleTapConfirmedHelper(point)
                            }))
                            map = this
                        }
                    },
                    onRelease = { view ->
                        view.onPause()
                        view.onDetach()
                        map = null
                    },
                    update = { view ->
                        view.overlayManager.tilesOverlay.setColorFilter(filter)
                        view.overlayManager.tilesOverlay.setLoadingBackgroundColor(colors.surfaceVariant.toArgb())
                        view.overlayManager.tilesOverlay.setLoadingLineColor(colors.outlineVariant.toArgb())
                        updatePickerOverlays(view, selected, radius, colors.primary.toArgb())
                    }
                )
                if (compact) {
                    TextButton(onClick = { uri.openUri("https://www.openstreetmap.org/copyright") },
                        modifier = Modifier.align(Alignment.BottomStart)) {
                        Text("© OpenStreetMap contributors", Modifier.background(colors.surface.copy(alpha = .86f),
                            RoundedCornerShape(8.dp)).padding(4.dp), style = MaterialTheme.typography.labelSmall)
                    }
                    if (!readOnly) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) {
                        PickerMapControl(Icons.Default.OpenInFull, "Open map", true, onLocate)
                    }
                } else Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PickerMapControl(Icons.Default.Remove, "Zoom out", map != null) { map?.controller?.zoomOut() }
                    PickerMapControl(Icons.Default.Add, "Zoom in", map != null) { map?.controller?.zoomIn() }
                    PickerMapControl(Icons.Default.MyLocation, "Use current location", !locating, onLocate)
                }
            }
        }
        if (!compact) TextButton(
            onClick = { uri.openUri("https://www.openstreetmap.org/copyright") },
            modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
        ) {
            Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun PickerMapControl(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
            Icon(icon, contentDescription = label)
        }
    }
}

private fun createPickerMap(context: Context): MapView {
    val app = context.applicationContext
    val basePath = File(app.filesDir, "maps")
    val tilePath = File(basePath, "tiles").apply { mkdirs() }
    Configuration.getInstance().apply {
        load(app, app.getSharedPreferences("maps", Context.MODE_PRIVATE))
        osmdroidBasePath = basePath
        osmdroidTileCache = tilePath
        userAgentValue = "LocationAlarm (" + app.packageName + ")"
        tileFileSystemCacheMaxBytes = 128L * 1024 * 1024
        tileFileSystemCacheTrimBytes = 112L * 1024 * 1024
    }
    return MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setDestroyMode(false)
        setMultiTouchControls(true)
        setVerticalMapRepetitionEnabled(false)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        controller.setZoom(2.5)
        controller.setCenter(GeoPoint(20.0, 12.0))
        contentDescription = "Interactive map. Tap the map to drop a pin, or use search or coordinates."
    }
}

private fun MapView.pickerZoom(place: PickerPlace, radius: Int): Double {
    val metersPerPixelAtZoomZero = 156543.03 * cos(Math.toRadians(place.mapPoint().latitude))
    return log2(metersPerPixelAtZoomZero * 70 * resources.displayMetrics.density / radius.coerceAtLeast(1)).coerceIn(3.0, 19.0)
}

private fun MapView.showPickerPlace(place: PickerPlace, radius: Int) {
    controller.setZoom(pickerZoom(place, radius))
    controller.setCenter(place.mapPoint())
}

private fun updatePickerOverlays(view: MapView, place: PickerPlace?, radius: Int, color: Int) {
    if (place == null || !place.isOnMap()) {
        view.overlays.removeAll { it is Polygon || it is Marker }
        view.invalidate()
        return
    }
    val point = place.mapPoint()
    val boundary = view.overlays.filterIsInstance<Polygon>().firstOrNull() ?: Polygon(view).also {
        it.setOnClickListener { _, _, _ -> false }
        view.overlays.add(it)
    }
    boundary.points = Polygon.pointsAsCircle(point, radius.toDouble())
    boundary.fillPaint.color = (color and 0x00ffffff) or 0x30000000
    boundary.outlinePaint.color = color
    boundary.outlinePaint.strokeWidth = 2.5f * view.resources.displayMetrics.density
    val pin = view.overlays.filterIsInstance<Marker>().firstOrNull() ?: Marker(view).also {
        it.icon = view.context.getDrawable(R.drawable.mist_pin)?.mutate()
        it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        it.setOnMarkerClickListener { _, _ -> false }
        view.overlays.add(it)
    }
    pin.position = point
    view.invalidate()
}

@Composable
private fun PickerSearchDialog(
    origin: PickerPlace?,
    saved: List<Trip>,
    onClose: () -> Unit,
    onPick: (PickerPlace) -> Unit
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val input = remember { FocusRequester() }
    var query by rememberSaveable { mutableStateOf("") }
    var submit by remember { mutableIntStateOf(0) }
    val entry = query.trim()
    val coordinates = parseMapCoordinates(entry)
    var searching by remember(entry, origin) { mutableStateOf(false) }
    var results by remember(entry, origin) { mutableStateOf<List<PickerPlace>>(emptyList()) }
    var message by remember(entry, origin) { mutableStateOf<String?>(null) }
    val suggestions = remember(entry, origin, saved, results) {
        if (coordinates != null) listOf(PlaceSuggestion(PickerPlace("Coordinates", coordinates.first, coordinates.second, entry), null))
        else rankSuggestions(origin, entry, saved, results)
    }

    fun search() {
        if (entry.isEmpty()) return
        if (coordinates != null) onPick(suggestions.first().place)
        else {
            focus.clearFocus()
            submit++
        }
    }

    LaunchedEffect(entry, origin, submit) {
        if (entry.isEmpty() || coordinates != null || (entry.length < 2 && submit == 0)) return@LaunchedEffect
        if (submit == 0) delay(400)
        searching = true
        message = null
        val matches = searchPickerPlaces(context, entry, origin)
        results = matches.orEmpty()
        searching = false
        message = when {
            matches == null -> "Online search unavailable. Try coordinates or a saved place."
            matches.isEmpty() && suggestions.isEmpty() -> "No matches. Try a town or a full address."
            else -> null
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to map")
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it; submit = 0 },
                        modifier = Modifier.weight(1f).focusRequester(input),
                        placeholder = { Text("Search places", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = ""; submit = 0; input.requestFocus() }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() })
                    )
                }
                LaunchedEffect(Unit) { input.requestFocus() }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (entry.length < 2 && suggestions.isEmpty() && !searching && message == null) {
                        Text(if (origin != null) "Type a place or address to see nearby matches." else "Type a place or address.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    suggestions.forEach { suggestion ->
                        val place = suggestion.place
                        Surface(onClick = { onPick(place) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp)) {
                                Text(place.name, style = MaterialTheme.typography.titleMedium)
                                val detail = listOfNotNull(suggestion.distance?.let(::metres), place.detail.takeIf { it.isNotBlank() && it != place.name })
                                if (detail.isNotEmpty()) Text(detail.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        HorizontalDivider()
                    }
                    if (searching) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Searching…")
                    }
                    message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                }
            }
        }
    }
}

internal data class PlaceSuggestion(val place: PickerPlace, val distance: Float?)

internal fun rankSuggestions(origin: PickerPlace?, entry: String, saved: List<Trip>, online: List<PickerPlace>): List<PlaceSuggestion> {
    val bookmarks = saved.filter { it.name.contains(entry, ignoreCase = true) }
        .map { PickerPlace(it.name, it.lat, it.lon, "Saved place") }
    val distance = FloatArray(1)
    return (bookmarks + online).distinctBy { it.lat to it.lon }.map { place ->
        PlaceSuggestion(place, origin?.let {
            Location.distanceBetween(it.lat, it.lon, place.lat, place.lon, distance)
            distance[0]
        })
    }.sortedBy { it.distance }.take(8)
}

@Composable
private fun PickerCoordinatesDialog(selected: PickerPlace?, onClose: () -> Unit, onPick: (PickerPlace) -> Unit) {
    var entry by rememberSaveable { mutableStateOf(selected?.let { it.lat.toString() + ", " + it.lon }.orEmpty()) }
    var invalid by rememberSaveable { mutableStateOf(false) }

    fun submit() {
        val coordinates = parseMapCoordinates(entry)
        if (coordinates == null) {
            invalid = true
        } else {
            onPick(PickerPlace("Coordinates", coordinates.first, coordinates.second))
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Enter coordinates") },
        text = {
            OutlinedTextField(
                value = entry,
                onValueChange = {
                    entry = it
                    invalid = false
                },
                label = { Text("Latitude, longitude") },
                placeholder = { Text("19.0760, 72.8777") },
                supportingText = {
                    Text(if (invalid) "Use latitude −90 to 90 and longitude −180 to 180." else "Separate the numbers with a comma.")
                },
                isError = invalid,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() })
            )
        },
        confirmButton = { TextButton(onClick = { submit() }) { Text("Show on map") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}

private val decimalCoordinate = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")

internal fun parseMapCoordinates(text: String): Pair<Double, Double>? {
    val terms = text.split(',', limit = 3).map(String::trim)
    if (terms.size != 2 || terms.any { !decimalCoordinate.matches(it) }) return null
    val lat = terms[0].toDoubleOrNull() ?: return null
    val lon = terms[1].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return lat to lon
}

private suspend fun searchPickerPlaces(context: Context, query: String, origin: PickerPlace?): List<PickerPlace>? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    suspend fun lookup(near: PickerPlace?): List<Address>? {
        val span = near?.let { 0.25 / cos(Math.toRadians(it.lat)).coerceAtLeast(0.01) } ?: 0.0
        val south = near?.let { (it.lat - 0.25).coerceAtLeast(-90.0) } ?: -90.0
        val north = near?.let { (it.lat + 0.25).coerceAtMost(90.0) } ?: 90.0
        val west = near?.let { (it.lon - span).coerceAtLeast(-180.0) } ?: -180.0
        val east = near?.let { (it.lon + span).coerceAtMost(180.0) } ?: 180.0
        return if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocationName(query, 6, south, west, north, east, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) = continuation.resume(addresses)
                    override fun onError(errorMessage: String?) = continuation.resume(null)
                })
            }
        } else {
            @Suppress("DEPRECATION")
            runInterruptible(Dispatchers.IO) { geocoder.getFromLocationName(query, 6, south, west, north, east) }
        }
    }
    val addresses = try {
        withTimeoutOrNull(8_000) {
            val nearby = lookup(origin)
            if (origin != null && nearby != null && nearby.isEmpty()) lookup(null) else nearby
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
    return addresses?.filter { it.hasLatitude() && it.hasLongitude() }?.map { address ->
        val detail = address.getAddressLine(0).orEmpty()
        val name = address.featureName?.takeIf { it.isNotBlank() && it != address.subThoroughfare }
            ?: detail.substringBefore(',').ifBlank { query }
        PickerPlace(name, address.latitude, address.longitude, detail)
    }
}

private fun hasPickerLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private suspend fun findPickerLocation(context: Context): Location? {
    if (!hasPickerLocationPermission(context)) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val enabled = manager.getProviders(true)
    val precise = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val now = SystemClock.elapsedRealtimeNanos()
    val recent = enabled.mapNotNull { provider ->
        try {
            manager.getLastKnownLocation(provider)
        } catch (_: SecurityException) {
            null
        }
    }.filter { now - it.elapsedRealtimeNanos in 0..15_000_000_000L && it.hasAccuracy() && it.accuracy <= 50f }
        .minByOrNull { it.accuracy }
    if (recent != null) return recent
    val provider = when {
        Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in enabled -> LocationManager.FUSED_PROVIDER
        precise && LocationManager.GPS_PROVIDER in enabled -> LocationManager.GPS_PROVIDER
        LocationManager.NETWORK_PROVIDER in enabled -> LocationManager.NETWORK_PROVIDER
        else -> return null
    }
    return try {
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                LocationManagerCompat.getCurrentLocation(
                    manager, provider, cancellation, ContextCompat.getMainExecutor(context)
                ) { continuation.resume(it) }
            }
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
