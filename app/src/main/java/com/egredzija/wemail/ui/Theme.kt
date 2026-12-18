package com.egredzija.wemail.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.egredzija.wemail.data.Settings
import com.egredzija.wemail.data.ThemeFamily
import com.egredzija.wemail.data.ThemeMode

/** Boje svijetle i tamne teme iz Adwaite (GNOME) i Yarua (Ubuntu). */
data class WmColors(
    val dark: Boolean,
    val bg: Color, val view: Color, val header: Color, val card: Color,
    val fg: Color, val dim: Color, val border: Color,
    val accent: Color, val accentFill: Color, val accentText: Color
) {
    fun soft(c: Color, base: Color = view) = mix(c, base, if (dark) 0.78f else 0.86f)
    fun text(c: Color, base: Color = view) = fit(c, base, if (dark) Color.White else Color.Black)
}

val ACCENTS_ADWAITA = listOf(
    "blue" to 0xFF3584E4, "teal" to 0xFF2190A4, "green" to 0xFF3A944A, "yellow" to 0xFFC88800, "orange" to 0xFFED5B00,
    "red" to 0xFFE62D42, "pink" to 0xFFD56199, "purple" to 0xFF9141AC, "slate" to 0xFF6F8396
)
val ACCENTS_YARU = listOf(
    "ubuntu" to 0xFFE95420, "bark" to 0xFF787859, "sage" to 0xFF657B69, "olive" to 0xFF4B8501, "viridian" to 0xFF03875B,
    "prussian" to 0xFF308280, "ublue" to 0xFF0073E5, "upurple" to 0xFF7764D8, "magenta" to 0xFFB34CB3, "ured" to 0xFFDA3450
)

fun mix(a: Color, b: Color, k: Float) = Color(
    a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f
)

fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Pomakne boju prema [to] dok kontrast s [bg] ne dosegne 4,5:1. */
fun fit(c: Color, bg: Color, to: Color): Color {
    var k = 0f
    var o = c
    while (contrast(o, bg) < 4.5f && k < 1f) { k += 0.05f; o = mix(c, to, k) }
    return o
}

fun accentsFor(f: ThemeFamily) = if (f == ThemeFamily.YARU) ACCENTS_YARU else ACCENTS_ADWAITA

fun wmColors(s: Settings, systemDark: Boolean): WmColors {
    val dark = when (s.mode) { ThemeMode.SYSTEM -> systemDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val y = s.family == ThemeFamily.YARU
    val set = accentsFor(s.family)
    val a = Color(set.find { it.first == s.accent }?.second ?: set.first().second)
    fun c(v: Long) = Color(v)
    val base = if (y) {
        if (dark) listOf(0xFF2C2C2C, 0xFF262626, 0xFF303030, 0xFF383838, 0xFFF7F7F7, 0xFFABABAB, 0xFF444444)
        else listOf(0xFFFAFAFA, 0xFFFFFFFF, 0xFFEBEBEB, 0xFFFFFFFF, 0xFF3D3D3D, 0xFF6B6B6B, 0xFFD9D9D9)
    } else {
        if (dark) listOf(0xFF222226, 0xFF1D1D20, 0xFF2E2E32, 0xFF363639, 0xFFFFFFFF, 0xFFA3A3A6, 0xFF3D3D41)
        else listOf(0xFFFAFAFB, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF333336, 0xFF6E6E73, 0xFFE1E1E4)
    }.map(::c)
    return WmColors(
        dark, base[0], base[1], base[2], base[3], base[4], base[5], base[6],
        a, fit(a, Color.White, Color.Black), fit(a, base[1], if (dark) Color.White else Color.Black)
    )
}

val LocalWm = staticCompositionLocalOf { wmColors(Settings(), false) }

@Composable
fun WeMailTheme(settings: Settings, content: @Composable () -> Unit) {
    val wm = wmColors(settings, isSystemInDarkTheme())
    val scheme = if (wm.dark) darkColorScheme(
        primary = wm.accentFill, onPrimary = Color.White, background = wm.view, surface = wm.card,
        onBackground = wm.fg, onSurface = wm.fg, surfaceVariant = wm.header, onSurfaceVariant = wm.dim, outline = wm.border
    ) else lightColorScheme(
        primary = wm.accentFill, onPrimary = Color.White, background = wm.view, surface = wm.card,
        onBackground = wm.fg, onSurface = wm.fg, surfaceVariant = wm.header, onSurfaceVariant = wm.dim, outline = wm.border
    )
    CompositionLocalProvider(LocalWm provides wm) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
