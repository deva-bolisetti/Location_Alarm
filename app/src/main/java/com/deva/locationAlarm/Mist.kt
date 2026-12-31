package com.deva.locationAlarm

import android.app.Activity
import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.abs

internal val radiusStops = (50..1000 step 50).toList() + (1500..5000 step 500) +
    (6000..10000 step 1000) + (15000..50000 step 5000)

internal fun radiusPosition(metres: Int) = radiusStops.indices.minBy { abs(radiusStops[it] - metres) }
internal fun parseRadius(text: String) = text.toIntOrNull()?.takeIf { it in 50..50000 }

internal enum class Appearance(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

internal val LocalAppearance = staticCompositionLocalOf { Appearance.SYSTEM }

private fun mistColors(dark: Boolean): ColorScheme {
    fun shade(light: Long, night: Long) = Color(if (dark) night else light)
    val paper = shade(0xfff5f4ee, 0xff212422)
    val ink = shade(0xff242923, 0xfff5f4ee)
    val accent = shade(0xff415e48, 0xffcad9c3)
    val onAccent = shade(0xffffffff, 0xff1e261e)
    val panel = shade(0xfffdfdf8, 0xff313530)
    val tint = shade(0xffdce6d6, 0xff404e3c)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = accent, onPrimary = onAccent, secondary = accent, onSecondary = onAccent,
        primaryContainer = tint, secondaryContainer = tint, onPrimaryContainer = ink, onSecondaryContainer = ink,
        background = paper, onBackground = ink, surface = paper, onSurface = ink, surfaceTint = accent,
        surfaceContainer = panel, surfaceContainerHigh = panel, surfaceContainerHighest = tint,
        surfaceVariant = shade(0xffe6e9e0, 0xff383d38), onSurfaceVariant = shade(0xff51594f, 0xffc2c7be),
        outlineVariant = shade(0xffcdd2c7, 0xff51584f), outline = shade(0xff687565, 0xffa2ae9c)
    )
}

@Composable
internal fun MistTheme(content: @Composable () -> Unit) {
    val activity = LocalContext.current as Activity
    val prefs = remember { activity.getSharedPreferences("local", 0) }
    fun read() = Appearance.entries.find { it.name == prefs.getString("appearance", null) } ?: Appearance.SYSTEM
    var appearance by remember { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "appearance") appearance = read()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dark = when (appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    SideEffect {
        val window = activity.window
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalAppearance provides appearance) {
        MaterialTheme(colorScheme = remember(dark) { mistColors(dark) }) {
            val c = MaterialTheme.colorScheme
            Surface(Modifier.fillMaxSize(), color = c.background) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
                    c.background, c.primaryContainer.copy(alpha = .58f), c.background
                )))) { content() }
            }
        }
    }
}

@Composable
internal fun Modifier.mistPanel(): Modifier {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    return clip(shape).background(Brush.linearGradient(listOf(
        c.surfaceContainer.copy(alpha = .78f), c.surface.copy(alpha = .64f), c.surfaceContainer.copy(alpha = .86f)
    ))).border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .36f), c.outlineVariant.copy(alpha = .7f))), shape)
}
