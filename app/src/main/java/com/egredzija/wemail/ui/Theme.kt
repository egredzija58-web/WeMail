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

/** Boje teme. Izvor: VVall-e paleta (orange_egro, egro_green); svijetle verzije izvedene iz istih tonova. */
data class WmColors(
    val dark: Boolean,
    val bg: Color, val view: Color, val header: Color, val card: Color,
    val fg: Color, val dim: Color, val border: Color,
    val accent: Color, val accentFill: Color, val accentText: Color
) {
    fun soft(c: Color, base: Color = view) = mix(c, base, if (dark) 0.78f else 0.8f)
    // U svijetlom načinu jači kontrast (6:1) radi lakše orijentacije.
    fun text(c: Color, base: Color = view) = if (dark) fit(c, base, Color.White) else fit(c, base, Color.Black, 6f)
}

/** VVall-e paleta oznaka; koristi se za boju isticanja, račune i sjenčanje. */
val VV_TAGS = listOf(
    "orange" to 0xFFFF7800, "red" to 0xFFE01B24, "yellow" to 0xFFF6D32D, "green" to 0xFF33D17A,
    "cyan" to 0xFF33C7DE, "blue" to 0xFF3584E4, "purple" to 0xFFC061CB, "pink" to 0xFFFF4FA3
)

private fun themeAccent(f: ThemeFamily) = if (f == ThemeFamily.EGRO_GREEN) 0xFF1D6B3C else 0xFFBC5A34

/** Prva je zadana boja teme, zatim boje oznaka. */
fun accentsFor(f: ThemeFamily) = listOf("auto" to themeAccent(f)) + VV_TAGS

fun mix(a: Color, b: Color, k: Float) = Color(
    a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f
)

fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Pomakne boju prema [to] dok kontrast s [bg] ne dosegne 4,5:1. */
fun fit(c: Color, bg: Color, to: Color, ratio: Float = 4.5f): Color {
    var k = 0f
    var o = c
    while (contrast(o, bg) < ratio && k < 1f) { k += 0.05f; o = mix(c, to, k) }
    return o
}


fun wmColors(s: Settings, systemDark: Boolean): WmColors {
    val dark = when (s.mode) { ThemeMode.SYSTEM -> systemDark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val green = s.family == ThemeFamily.EGRO_GREEN
    val set = accentsFor(s.family)
    val a = Color(set.find { it.first == s.accent }?.second ?: set.first().second)
    // bg (podloga postavki), view (lista), header (trake), card (kartice, izbornici), fg, dim, border
    val base = if (green) {
        if (dark) listOf(0xFF09090A, 0xFF0F1011, 0xFF17181A, 0xFF17181A, 0xFFE2E6E1, 0xFF8A918B, 0xFF26292B)
        else listOf(0xFFDDE3DE, 0xFFF7F9F7, 0xFFE6ECE7, 0xFFFFFFFF, 0xFF161B18, 0xFF4C5550, 0xFFBCC7BF)
    } else {
        if (dark) listOf(0xFF121315, 0xFF18191C, 0xFF24262A, 0xFF24262A, 0xFFE7E2DC, 0xFF9B958E, 0xFF34373D)
        else listOf(0xFFE6E0D8, 0xFFFAF7F3, 0xFFEDE6DE, 0xFFFFFFFF, 0xFF1E1A17, 0xFF574F48, 0xFFC9BFB3)
    }.map { Color(it) }
    return WmColors(
        dark, base[0], base[1], base[2], base[3], base[4], base[5], base[6],
        a, fit(a, Color(0xFFFFF6EE), Color.Black, if (dark) 4.5f else 5f),
        if (dark) fit(a, base[1], Color.White) else fit(a, base[1], Color.Black, 6f)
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
