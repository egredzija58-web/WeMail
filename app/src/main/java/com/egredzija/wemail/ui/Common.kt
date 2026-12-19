package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.WeMailApp
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.sync.Notifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Tekst bez dodatnog razmaka fonta, da slova i brojevi stoje točno u sredini kruga. */
val CenteredText = androidx.compose.ui.text.TextStyle(
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
    ),
    textAlign = TextAlign.Center
)

// Ikona kao u gWorku: podloga #2C2C2C, trake #FFFFFF, #9A9A9A, #E95420
val ORANGE = Color(0xFFE95420)
val ORANGE_BACK = Color(0xFF9A9A9A)
val TILE = Color(0xFF2C2C2C)
val ICON_WHITE = Color(0xFFFFFFFF)

@Composable
fun AppIcon(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(TILE), contentAlignment = Alignment.Center) {
        // Isti crtež kao ikona aplikacije (koordinate 0–108), povećan za cijelu pločicu.
        Canvas(Modifier.requiredSize(size * 1.5f)) {
            val k = this.size.width / 108f
            // Pisma na 80 % oko središta (54, 54), kao u ikoni aplikacije.
            fun p(v: Float) = (54f + (v - 54f) * 0.8f) * k
            val z = 0.8f * k
            fun flap(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, w: Float) =
                drawPath(Path().apply { moveTo(p(x1), p(y1)); lineTo(p(x2), p(y2)); lineTo(p(x3), p(y3)) }, TILE,
                    style = Stroke(width = w * z, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawRoundRect(ORANGE_BACK, Offset(p(34f), p(30f)), Size(50 * z, 34 * z), CornerRadius(7 * z))
            flap(38f, 35f, 59f, 49f, 80f, 35f, 4f)
            drawRoundRect(ORANGE, Offset(p(24f), p(44f)), Size(54 * z, 36 * z), CornerRadius(8 * z))
            flap(28.5f, 49f, 51f, 65f, 73.5f, 49f, 5f)
        }
    }
}

/**
 * Početni zaslon kao u gWorku: na podlozi samo ikona sa sjenom, koja za 0,45 s naraste s 82 % na punu veličinu.
 * Traje do 1,5 s od pokretanja (u međuvremenu teče sinkronizacija), pa nestane u 0,3 s.
 */
@Composable
fun SplashScreen() {
    val wm = LocalWm.current
    val scale = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0.82f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        scale.animateTo(1f, androidx.compose.animation.core.tween(450, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize().background(if (wm.dark) Color(0xFF1D1D1D) else Color(0xFFFAFAFB)), contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .shadow(16.dp, RoundedCornerShape(132.dp * 0.24f))) { AppIcon(132.dp) }
    }
}

enum class SyncMode { LAUNCH, BUTTON, PULL }

/** Sinkronizacija s Gmailom, račun po račun, s oblačićem i kvačicom kao prije. */
class SyncController(private val store: Store, private val ctx: android.content.Context) {
    private val scope = MainScope()
    private var job: Job? = null
    var scopeId by mutableStateOf<String?>(null); private set
    var running by mutableStateOf(false); private set
    var mode by mutableStateOf<SyncMode?>(null); private set
    val done = mutableStateListOf<String>()
    var popup by mutableStateOf(false); private set
    var popupDone by mutableStateOf(false); private set
    var syncedLabel by mutableStateOf<String?>(null); private set
    /** Broj računa u tekućoj sinkronizaciji (za zelenu traku napretka). */
    var total by mutableStateOf(0); private set
    /** Račun koji se upravo sinkronizira (ispod kruga u prozoru sinkronizacije). */
    var current by mutableStateOf<String?>(null); private set
    /** Greška za prozor sinkronizacije (ostaje dok se ne zatvori). */
    var error by mutableStateOf<String?>(null); private set

    fun closePopup() { popup = false; popupDone = false; error = null }

    /** [accountId] null = svi računi. */
    fun start(accountId: String?, m: SyncMode) {
        if (running) return
        val ids = store.value.accounts.map { it.id }.filter { accountId == null || it == accountId }
        if (ids.isEmpty()) return
        running = true; mode = m; scopeId = accountId; done.clear(); syncedLabel = null; total = ids.size
        popup = m == SyncMode.BUTTON || m == SyncMode.PULL; popupDone = false; error = null
        job = scope.launch {
            val errors = mutableListOf<String>()
            for (id in ids) {
                val name = store.value.accounts.find { it.id == id }?.name ?: ""
                current = name
                try {
                    com.egredzija.wemail.mail.MailSync.syncAccount(ctx, store, id)
                } catch (e: com.egredzija.wemail.mail.NeedsAuth) {
                    errors += t("{0}: potrebna je ponovna prijava", name)
                } catch (e: Exception) {
                    errors += t("{0}: {1}", name, e.message ?: t("greška"))
                }
                done.add(id)
            }
            current = null
            if (errors.isNotEmpty() && !popup) android.widget.Toast.makeText(ctx, t("Sinkronizacija nije uspjela\n") + errors.joinToString("\n"), android.widget.Toast.LENGTH_LONG).show()
            delay(250)
            running = false
            syncedLabel = if (accountId == null) t("Svi računi") else store.value.accounts.find { it.id == accountId }?.name
            if (popup) {
                if (errors.isNotEmpty()) error = errors.joinToString("\n")
                else { popupDone = true; delay(1200); closePopup() }
            }
            delay(1000)
            syncedLabel = null
        }
    }
}

fun timeLabel(time: Long): String {
    val z = ZoneId.systemDefault()
    val d = Instant.ofEpochMilli(time).atZone(z)
    val today = LocalDate.now(z)
    return when (d.toLocalDate()) {
        today -> d.format(DateTimeFormatter.ofPattern("HH:mm"))
        today.minusDays(1) -> t("Jučer")
        else -> d.format(DateTimeFormatter.ofPattern("d. M."))
    }
}

fun clockLabel(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(
    if (com.egredzija.wemail.i18n.I18n.lang == "en") DateTimeFormatter.ofPattern("d MMM 'at' HH:mm", java.util.Locale.ENGLISH)
    else DateTimeFormatter.ofPattern("d. M. 'u' HH:mm"))

@Composable
fun Avatar(letter: String, color: Color, size: Dp, shape: Shape = CircleShape, modifier: Modifier = Modifier) {
    val wm = LocalWm.current
    val bg = wm.soft(color)
    Box(modifier.size(size).clip(shape).background(bg), contentAlignment = Alignment.Center) {
        Text(letter.take(1).uppercase(), color = wm.text(color, bg), fontWeight = FontWeight.Bold, fontSize = (size.value * 0.4f).sp,
            lineHeight = (size.value * 0.4f).sp, style = CenteredText)
    }
}

@Composable
fun SolidBadge(letter: String, color: Color, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(fit(color, Color.White, Color.Black)), contentAlignment = Alignment.Center) {
        Text(letter.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.5f).sp,
            lineHeight = (size.value * 0.5f).sp, style = CenteredText)
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, tint: Color = LocalWm.current.fg, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** GTK header bar: naslov u sredini, tipke lijevo i desno. */
@Composable
fun HeaderBar(title: String, subtitle: String? = null, subtitleColor: Color? = null, start: @Composable RowScope.() -> Unit = {}, end: @Composable RowScope.() -> Unit = {}) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxWidth().background(wm.bg)) {
        Box(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 4.dp)) {
            Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, content = start)
            Column(Modifier.align(Alignment.Center).padding(horizontal = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                if (subtitle != null) Text(subtitle, color = subtitleColor ?: wm.dim, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = end)
        }
    }
}

@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalWm.current.fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp))
}

/** Libadwaita „boxed list”. */
@Composable
fun BoxedList(content: @Composable () -> Unit) {
    val wm = LocalWm.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(wm.card)
            .then(Modifier.background(Color.Transparent))
    ) { content() }
}

@Composable
fun Divider() { Box(Modifier.fillMaxWidth().height(1.dp).background(LocalWm.current.border)) }

@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    val wm = LocalWm.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(3.dp)
    ) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (on) (if (wm.dark) mix(wm.card, Color.White, 0.14f) else Color.White) else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onPick(key) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = wm.fg, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val wm = LocalWm.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = wm.fg, fontSize = 15.sp)
            if (sub != null) Text(sub, color = wm.dim, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(46.dp, 26.dp).clip(RoundedCornerShape(13.dp))
                .background(if (checked) wm.accentFill else mix(wm.card, wm.fg, 0.45f))
        ) {
            Box(
                Modifier.padding(start = if (checked) 23.dp else 3.dp, top = 3.dp).size(20.dp).clip(CircleShape).background(Color.White)
            )
        }
    }
}

@Composable
fun ActionRow(title: String, sub: String? = null, subColor: Color? = null, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val wm = LocalWm.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = wm.fg, fontSize = 15.sp)
            if (sub != null) Text(sub, color = subColor ?: wm.dim, fontSize = 12.sp)
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun Radio(on: Boolean) {
    val wm = LocalWm.current
    Box(
        Modifier.size(20.dp).clip(CircleShape).background(if (on) wm.accentText else wm.dim).padding(2.dp).clip(CircleShape).background(wm.card),
        contentAlignment = Alignment.Center
    ) { if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(wm.accentText)) }
}

@Composable
fun PillButton(text: String, primary: Boolean = true, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val wm = LocalWm.current
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
            .background(if (!enabled) mix(wm.card, wm.fg, 0.12f) else if (primary) wm.accentFill else mix(wm.header, wm.fg, 0.1f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (!enabled) wm.dim else if (primary) Color.White else wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

/** Pregled teksta u listi: bez crta od znakova (----, ====) i suvišnih razmaka/redaka. */
fun cleanPreview(s: String): String =
    s.replace(Regex("[-_=*~#.·•]{4,}"), " ").replace(Regex("\\s+"), " ").trim()
