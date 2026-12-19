package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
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
import com.egredzija.wemail.data.ThemeMode

/**
 * Boje kao u gWorku (od 0.1.51): svijetla = GNOME Adwaita, tamna = Ubuntu Yaru dark.
 * Naglasak radi kao u GNOME-u: odabrana boja je podloga, a za tekst i ikone koristi se njezina svjetlija/tamnija inačica.
 */
data class WmColors(
    val dark: Boolean,
    /** pozadina prozora */ val bg: Color,
    /** liste i kartice */ val view: Color,
    /** gornja i donja traka */ val header: Color,
    /** kartice, izbornici, prozori */ val card: Color,
    val fg: Color, val dim: Color, val border: Color,
    /** podloga naglaska */ val accent: Color,
    val accentFill: Color,
    /** naglasak za tekst i ikone */ val accentText: Color,
    val faint: Color = dim,
    val popover: Color = card,
    val error: Color = Color.Red, val errorBg: Color = Color.Red,
    val success: Color = Color.Green, val successBg: Color = Color.Green,
    val warningBg: Color = Color.Yellow,
    /** tamna obavijest na dnu (npr. „Poništi”) */ val toast: Color = Color.DarkGray
) {
    fun soft(c: Color, base: Color = view) = mix(c, base, if (dark) 0.78f else 0.84f)
    fun text(c: Color, base: Color = view) = fit(c, base, if (dark) Color.White else Color.Black)
}

/** Boje naglaska: ključ, naziv, podloga, tekst u svijetloj, tekst u tamnoj. */
data class Accent(val key: String, val name: String, val bg: Long, val light: Long, val dark: Long)

val ACCENTS get() = listOf(
    Accent("ubuntu", t("Ubuntu narančasta"), 0xFFE95420, 0xFFB71F00, 0xFFFF9A6A),
    Accent("blue", t("Plava"), 0xFF3584E4, 0xFF0461BE, 0xFF81D0FF),
    Accent("teal", t("Tirkizna"), 0xFF2190A4, 0xFF007184, 0xFF7BDFF4),
    Accent("green", t("Zelena"), 0xFF3A944A, 0xFF15772E, 0xFF8DE698),
    Accent("yellow", t("Žuta"), 0xFFC88800, 0xFF905300, 0xFFFFC057),
    Accent("orange", t("Narančasta"), 0xFFED5B00, 0xFFB62200, 0xFFFF9C5B),
    Accent("red", t("Crvena"), 0xFFE62D42, 0xFFC00023, 0xFFFF888C),
    Accent("pink", t("Ružičasta"), 0xFFD56199, 0xFFA2326C, 0xFFFFA0D8),
    Accent("purple", t("Ljubičasta"), 0xFF9141AC, 0xFF8939A4, 0xFFFBA7FF),
    Accent("slate", t("Škriljevac"), 0xFF6F8396, 0xFF526678, 0xFFBBD1E5)
)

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
    val ac = ACCENTS.find { it.key == s.accent } ?: ACCENTS.first()
    val a = Color(ac.bg)
    return if (dark) {
        val card = Color(0xFF363636)
        WmColors(
            true, bg = Color(0xFF2C2C2C), view = card, header = Color(0xFF242424), card = card,
            fg = Color(0xFFF7F7F7), dim = Color(0xFFABABAB), border = mix(card, Color.White, 0.08f),
            accent = a, accentFill = a, accentText = Color(ac.dark), faint = Color(0xFF7B7B7B), popover = Color(0xFF1D1D1D),
            error = Color(0xFFF0596B), errorBg = Color(0xFFC7162B), success = Color(0xFF5BD06E), successBg = Color(0xFF0E8420),
            warningBg = Color(0xFFF99B11), toast = Color(0xFF1D1D1D)
        )
    } else {
        WmColors(
            false, bg = Color(0xFFFAFAFB), view = Color.White, header = Color.White, card = Color.White,
            fg = Color(0xFF323235), dim = Color(0xFF6B6B6F), border = mix(Color.White, Color(0xFF000006), 0.07f),
            accent = a, accentFill = a, accentText = Color(ac.light), faint = Color(0xFF929296), popover = Color.White,
            error = Color(0xFFC01C28), errorBg = Color(0xFFE01B24), success = Color(0xFF1B7A4F), successBg = Color(0xFF2EC27E),
            warningBg = Color(0xFFE5A50A), toast = Color(0xFF3D3D40)
        )
    }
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
