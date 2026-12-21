package com.egredzija.wemail.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.i18n.t
import kotlinx.coroutines.launch

/**
 * Uvod pri prvom pokretanju: nekoliko slajdova s nacrtanim imitacijama sučelja i šaljivim objašnjenjima.
 * Ponovno se otvara iz Postavki („Pokaži uvod”).
 */
@Composable
fun Onboarding(store: Store) {
    val wm = LocalWm.current
    val slides = slides()
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    fun done() = store.settings { it.copy(onboarded = true) }
    androidx.activity.compose.BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else done() }
    Column(Modifier.fillMaxSize().background(wm.bg).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${pager.currentPage + 1} / ${slides.size}", color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp).weight(1f))
            Text(t("Preskoči"), color = wm.dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { done() }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
            val s = slides[i]
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { s.art() }
                Text(s.title, color = wm.fg, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(s.text, color = wm.dim, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(slides.size) { i ->
                    val on = i == pager.currentPage
                    Box(Modifier.height(8.dp).width(if (on) 22.dp else 8.dp).clip(CircleShape).background(if (on) wm.accentFill else wm.border))
                }
            }
            val last = pager.currentPage == slides.lastIndex
            PillButton(if (last) t("Kreni!") else t("Dalje"), modifier = Modifier.width(130.dp)) {
                if (last) done() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
        }
    }
}

private class Slide(val title: String, val text: String, val art: @Composable () -> Unit)

@Composable
private fun slides(): List<Slide> = listOf(
    Slide(t("Bok! Ja sam WeMail"), t("Tvoj poštar koji ne kasni, ne laje na pse i sve mailove nosi u jednoj torbi: Gmail, Hotmail i ostale. Hajde da ti pokažem kuću!")) { Mascot() },
    Slide(t("Novi gore, pročitani dolje"), t("Nepročitani mailovi sjede u zelenom vrtiću na vrhu. Kad ih pročitaš, presele se u narančastu sobu. Svi zajedno, a opet svatko na svom mjestu.")) { ListArt() },
    Slide(t("Povuci, drži, označi"), t("Povuci mail ulijevo i pojavi se kantica za smeće. Drži prst na mailu i iskoči izbornik pun trikova. Kockica s kvačicom gore desno označava više mailova odjednom.")) { SwipeArt() },
    Slide(t("Tajna ručka sa strane"), t("Ona narančasta ručka na rubu krije mape i račune. Dodirni je ili je povuci prema sredini, kao ladicu. U postavkama je možeš preseliti na drugu stranu.")) { HandleArt() },
    Slide(t("Razgovor kao chat"), t("Mailovi se slažu kao poruke. Dodirni nečije ime i odgovaraš samo toj osobi. Povuci ulijevo za cijele mailove, a strelice gore biraju je li najnoviji gore ili dolje.")) { ChatArt() },
    Slide(t("Pisanje bez stresa"), t("Upiši adresu i zarez i ona postane okrugli bombončić. Dok pišeš, adrese se skrivaju gore (strelicom ih vratiš). X te pita želiš li mail spremiti u Arhivu za poslije.")) { ComposeArt() },
    Slide(t("Povuci dolje, skoči gore"), t("Povuci listu prema dolje i WeMail pogleda ima li novih mailova. Zelena tipka te katapultira na vrh, narančasta na pročitane.")) { SyncArt() },
    Slide(t("Odjeljci i uskličnici"), t("Gore su Inbox, Prikvačeno i Obavijesti. Dodirni da se sakriju iza trake. Ako u sakrivenom nešto stigne, zasvijetli narančasti uskličnik. Sve je spremno, kreni!")) { SectionsArt() },
)

// ---------- Crteži (pojednostavljeno sučelje) ----------

@Composable
private fun Phone(w: Dp = 230.dp, h: Dp = 300.dp, content: @Composable BoxScope.() -> Unit) {
    val wm = LocalWm.current
    Box(Modifier.size(w, h).clip(RoundedCornerShape(26.dp)).background(wm.header).border(3.dp, wm.border, RoundedCornerShape(26.dp)).padding(10.dp), content = content)
}

@Composable
private fun Bar(width: Dp, color: Color, h: Dp = 7.dp) = Box(Modifier.width(width).height(h).clip(CircleShape).background(color))

@Composable
private fun MockRow(color: Color, faded: Boolean = false, bg: Color? = null) {
    val wm = LocalWm.current
    Row(Modifier.fillMaxWidth().background(bg ?: Color.Transparent).padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(color.copy(alpha = if (faded) 0.35f else 0.8f)))
        Spacer(Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Bar(70.dp, wm.fg.copy(alpha = if (faded) 0.35f else 0.8f))
            Bar(110.dp, wm.dim.copy(alpha = if (faded) 0.3f else 0.6f), 5.dp)
        }
    }
}

@Composable
private fun Band(text: String, tint: Color) {
    val wm = LocalWm.current
    Box(Modifier.fillMaxWidth().background(mix(wm.view, tint, 0.16f)).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(text, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(mix(wm.view, tint, 0.28f)).padding(horizontal = 8.dp, vertical = 1.dp))
    }
}

/** Ručica koja pokazuje kretnju (dodir ili povlačenje). */
@Composable
private fun Finger(dx: Dp = 0.dp, dy: Dp = 0.dp, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "f")
    val p by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "p")
    Icon(Icons.Outlined.TouchApp, null, tint = Color(0xFFE95420),
        modifier = modifier.offset(x = dx * p, y = dy * p).size(34.dp))
}

private val GREEN = Color(0xFF2EC27E)
private val ORANGE = Color(0xFFE95420)

@Composable
private fun Mascot() {
    val wm = LocalWm.current
    val tr = rememberInfiniteTransition(label = "m")
    val bob by tr.animateFloat(-6f, 6f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val wave by tr.animateFloat(-18f, 18f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "w")
    Box(Modifier.offset(y = bob.dp), contentAlignment = Alignment.Center) {
        // Kuverta s licem
        Box(Modifier.size(180.dp, 128.dp).clip(RoundedCornerShape(18.dp)).background(ORANGE)) {
            Box(Modifier.align(Alignment.TopCenter).offset(y = (-70).dp).size(130.dp).rotate(45f).background(mix(ORANGE, Color.White, 0.18f)))
            Row(Modifier.align(Alignment.Center).offset(y = 10.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                repeat(2) { Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White)) { Box(Modifier.align(Alignment.Center).size(8.dp).clip(CircleShape).background(Color(0xFF241F31))) } }
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).size(40.dp, 14.dp).clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)).background(Color.White))
        }
        Text("👋", fontSize = 40.sp, modifier = Modifier.offset(x = 108.dp, y = (-50).dp).rotate(wave))
        Text("WeMail", color = wm.fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.offset(y = 86.dp))
    }
}

@Composable
private fun ListArt() = Phone {
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(LocalWm.current.view)) {
        Band(t("Nepročitani · 2"), GREEN); MockRow(Color(0xFF3584E4)); MockRow(Color(0xFF9141AC))
        Band(t("Pročitani · 3"), ORANGE); MockRow(Color(0xFF2190A4), true); MockRow(Color(0xFFC88800), true); MockRow(Color(0xFF3A944A), true)
    }
}

@Composable
private fun SwipeArt() {
    val wm = LocalWm.current
    Phone {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(wm.view)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) { Icon(Icons.Outlined.LibraryAddCheck, null, tint = wm.fg, modifier = Modifier.size(20.dp)) }
            MockRow(Color(0xFF3584E4))
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.matchParentSizeFix().background(wm.errorBg), contentAlignment = Alignment.CenterEnd) {
                    Icon(Icons.Outlined.Delete, null, tint = Color.White, modifier = Modifier.padding(end = 14.dp).size(20.dp))
                }
                Box(Modifier.offset(x = (-52).dp).background(wm.view)) { MockRow(Color(0xFF9141AC)) }
            }
            MockRow(Color(0xFF2190A4))
            MockRow(Color(0xFFC88800))
        }
        Finger(dx = (-60).dp, modifier = Modifier.align(Alignment.CenterEnd).offset(x = (-10).dp, y = 10.dp))
    }
}

/** Pozadina koja popuni roditelja (Box bez fiksne visine). */
private fun Modifier.matchParentSizeFix(): Modifier = this.fillMaxWidth().height(38.dp)

@Composable
private fun HandleArt() {
    val wm = LocalWm.current
    Phone {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(wm.view)) { repeat(6) { MockRow(Color(0xFF3584E4 + it * 0x101010)) } }
        Row(Modifier.align(Alignment.CenterEnd).offset(x = 10.dp).clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
            .background(mix(wm.card, Color.White, 0.08f)).border(2.dp, ORANGE, RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                listOf(Color(0xFF3584E4) to "P", Color(0xFFE62D42) to "P", Color(0xFF2190A4) to "H").forEach { (c, l) ->
                    Box(Modifier.size(16.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { Text(l, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold) }
                }
                Icon(Icons.Outlined.Settings, null, tint = wm.dim, modifier = Modifier.size(14.dp))
            }
        }
        Finger(dx = (-50).dp, modifier = Modifier.align(Alignment.CenterEnd).offset(x = (-4).dp, y = 44.dp))
    }
}

@Composable
private fun ChatArt() {
    val wm = LocalWm.current
    Phone {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(wm.view).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Icon(Icons.Filled.KeyboardArrowUp, null, tint = wm.accentText, modifier = Modifier.size(18.dp))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = wm.accentText, modifier = Modifier.size(18.dp))
            }
            Text(t("Primljeno"), color = ORANGE, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF9141AC)))
                Spacer(Modifier.width(6.dp)); Text("Ana", color = Color(0xFFB57EDC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.padding(start = 14.dp).clip(RoundedCornerShape(12.dp)).background(wm.card).padding(10.dp)) { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Bar(110.dp, wm.fg.copy(alpha = .7f)); Bar(80.dp, wm.fg.copy(alpha = .7f)) } }
            Text(t("Poslano"), color = GREEN, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.End))
            Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(12.dp)).background(mix(wm.card, ORANGE, 0.3f)).padding(10.dp)) { Bar(90.dp, wm.fg.copy(alpha = .7f)) }
        }
        Finger(modifier = Modifier.align(Alignment.CenterStart).offset(x = 44.dp, y = (-6).dp))
    }
}

@Composable
private fun ComposeArt() {
    val wm = LocalWm.current
    Phone {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(wm.view).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✕", color = wm.fg, fontSize = 14.sp); Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.KeyboardArrowUp, null, tint = wm.fg, modifier = Modifier.size(18.dp)); Spacer(Modifier.weight(1f))
                Text(t("Pošalji"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(ORANGE).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Za"), color = wm.dim, fontSize = 11.sp); Spacer(Modifier.width(8.dp))
                Row(Modifier.clip(CircleShape).background(mix(wm.view, wm.fg, 0.1f)).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF3A944A)), contentAlignment = Alignment.Center) { Text("A", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(4.dp)); Text("Ana", color = wm.fg, fontSize = 10.sp)
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(wm.header).padding(6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("📎", "B", "I", "U", "A").forEach { Text(it, color = wm.fg, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Bar(150.dp, wm.fg.copy(alpha = .6f)); Bar(120.dp, wm.fg.copy(alpha = .6f)); Bar(90.dp, wm.fg.copy(alpha = .6f)) }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(wm.card).padding(8.dp), contentAlignment = Alignment.Center) {
                Text(t("Spremi u arhivu"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(ORANGE).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun SyncArt() {
    val wm = LocalWm.current
    val tr = rememberInfiniteTransition(label = "s")
    val pull by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "p")
    Phone {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(wm.view)) {
            Box(Modifier.fillMaxWidth().height((40 * pull).dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Refresh, null, tint = GREEN, modifier = Modifier.size(22.dp).rotate(360f * pull))
            }
            Band(t("Nepročitani · 1"), GREEN); MockRow(Color(0xFF3584E4)); Band(t("Pročitani · 4"), ORANGE); MockRow(Color(0xFF9141AC), true); MockRow(Color(0xFF2190A4), true)
        }
        Column(Modifier.align(Alignment.BottomEnd), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
            Box(Modifier.size(44.dp, 28.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF26A269)), contentAlignment = Alignment.Center) { Text("↑✉", color = Color.White, fontSize = 11.sp) }
            Box(Modifier.size(44.dp, 28.dp).clip(RoundedCornerShape(8.dp)).background(ORANGE), contentAlignment = Alignment.Center) { Text("↓✉", color = Color.White, fontSize = 11.sp) }
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(ORANGE).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Edit, null, tint = Color.White, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp))
                Text(t("Novi mail"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Finger(dy = 40.dp, modifier = Modifier.align(Alignment.TopCenter).offset(y = 30.dp))
    }
}

@Composable
private fun SectionsArt() {
    val wm = LocalWm.current
    Phone {
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(wm.view)) {
            Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(Triple(t("Inbox"), false, true), Triple(t("Prikv."), true, false), Triple(t("Obav."), false, true)).forEach { (l, on, alert) ->
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(mix(wm.view, wm.fg, 0.08f)).padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(l, color = wm.fg, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Icon(if (on) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = ORANGE, modifier = Modifier.size(12.dp))
                        if (alert) Box(Modifier.size(11.dp).clip(CircleShape).background(ORANGE), contentAlignment = Alignment.Center) { Text("!", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold) }
                    }
                }
            }
            MockRow(Color(0xFFE62D42), bg = mix(wm.view, Color(0xFFE62D42), 0.2f))
            Spacer(Modifier.height(20.dp))
            Text("🎉", fontSize = 44.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
