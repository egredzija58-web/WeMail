package com.egredzija.wemail.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.ACCOUNT_COLORS
import com.egredzija.wemail.data.ListLook
import com.egredzija.wemail.data.MAX_ACCOUNTS
import com.egredzija.wemail.data.NotifMode
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.data.ThemeMode
import com.egredzija.wemail.sync.SyncWorker

private val INTERVALS = listOf(0 to "Ručno", 15 to "Svakih 15 minuta", 30 to "Svakih 30 minuta", 60 to "Svaki sat", 120 to "Svaka 2 sata", 360 to "Svakih 6 sati")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(store: Store, back: () -> Unit, push: (Screen) -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val state by store.state.collectAsState()
    val s = state.settings
    var openAcc by remember { mutableStateOf<String?>(null) }
    var openNotif by remember { mutableStateOf<String?>(null) }
    var openInterval by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(wm.bg)) {
        HeaderBar("Postavke", start = { IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Natrag", onClick = back) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 24.dp)) {

            // ---- Računi i kartice ----
            GroupTitle("Računi i kartice na dnu")
            BoxedList {
                ActionRow(s.allTabName, "Prva kartica, svi računi zajedno", leading = { SolidBadge(s.allTabName, wm.accent, 30.dp) },
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim) }) { openAcc = if (openAcc == "all") null else "all" }
                if (openAcc == "all") Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    TextField("Naziv kartice", s.allTabName) { v -> store.settings { it.copy(allTabName = v.ifBlank { "Svi" }) } }
                }
                state.accounts.forEachIndexed { i, a ->
                    Divider()
                    ActionRow(a.name, "${a.email} · ${a.provider.label}", leading = { SolidBadge(a.name, Color(a.color), 30.dp) },
                        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.rotate(if (openAcc == a.id) 90f else 0f)) }) {
                        openAcc = if (openAcc == a.id) null else a.id
                    }
                    if (openAcc == a.id) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextField("Naziv kartice", a.name) { v -> store.updateAccount(a.id) { it.copy(name = v) } }
                        Text("Boja kartice", color = wm.dim, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ACCOUNT_COLORS.forEach { c -> ColorDot(Color(c), a.color == c) { store.updateAccount(a.id) { it.copy(color = c) } } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("Gore", primary = false, enabled = i > 0, modifier = Modifier.weight(1f)) { store.moveAccount(a.id, -1) }
                            PillButton("Dolje", primary = false, enabled = i < state.accounts.size - 1, modifier = Modifier.weight(1f)) { store.moveAccount(a.id, 1) }
                        }
                        PillButton("Ukloni račun", primary = false, modifier = Modifier.fillMaxWidth()) { store.removeAccount(a.id); openAcc = null }
                    }
                }
                Divider()
                val canAdd = state.accounts.size < MAX_ACCOUNTS
                ActionRow(if (canAdd) "Dodaj račun" else "Dodano je najviše računa", if (canAdd) "Još ${MAX_ACCOUNTS - state.accounts.size} od $MAX_ACCOUNTS" else "Testna verzija dopušta do $MAX_ACCOUNTS računa",
                    subColor = wm.dim) { if (canAdd) push(Screen.AddAccount) }
            }

            // ---- Izgled ----
            GroupTitle("Izgled")
            BoxedList {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Stil", color = wm.fg, fontSize = 15.sp)
                    Segmented(ThemeMode.entries.map { it.name to it.label }, s.mode.name) { v -> store.settings { it.copy(mode = ThemeMode.valueOf(v)) } }
                    Text("Boja naglaska", color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    val cur = ACCENTS.find { it.key == s.accent } ?: ACCENTS.first()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ACCENTS.forEach { ac -> ColorDot(Color(ac.bg), ac.key == cur.key) { store.settings { it.copy(accent = ac.key) } } }
                    }
                    Text(cur.name, color = wm.dim, fontSize = 12.sp)
                    Text("Prikaz razgovora", color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    Segmented(listOf("default" to "Zadano", "chat" to "Poruke", "full" to "Cijeli mail"), s.threadView) { v -> store.settings { it.copy(threadView = v) } }
                    Text(when (s.threadView) {
                        "chat" -> "Razgovor se otvara kao Poruke."
                        "full" -> "Razgovor se otvara kao Cijeli mailovi."
                        else -> "Kao dosad: razgovor se otvara kao Poruke."
                    } + " Gumbom na vrhu razgovora i dalje možeš promijeniti prikaz.", color = wm.dim, fontSize = 12.sp)
                }
            }

            // ---- Izgled liste ----
            GroupTitle("Izgled liste mailova")
            BoxedList {
                ListPreview(s.list)
                Divider()
                val L = s.list
                fun setL(f: (ListLook) -> ListLook) = store.settings { it.copy(list = f(it.list)) }
                LookRow("Stil liste", listOf("standard" to "Standardni", "rounded" to "Zaobljeni"), L.style) { v -> setL { it.copy(style = v) } }
                LookRow("Razmak između mailova", listOf("none" to "Bez", "small" to "Mali", "medium" to "Srednji", "large" to "Veliki"), L.gap) { v -> setL { it.copy(gap = v) } }
                LookRow("Razdjelnik", listOf("line" to "Siva linija", "color" to "Boja računa", "none" to "Bez"), L.divider) { v -> setL { it.copy(divider = v) } }
                LookRow("Veličina ikone", listOf("small" to "Mala", "medium" to "Srednja", "large" to "Velika"), L.iconSize) { v -> setL { it.copy(iconSize = v) } }
                LookRow("Oblik ikone", listOf("circle" to "Krug", "square" to "Kvadrat", "none" to "Samo slovo"), L.iconShape) { v -> setL { it.copy(iconShape = v) } }
                Text("Dugi pritisak na mail otvara izbornik: prikvači, boja sjenčanja, utišaj, obriši. Povlačenje maila ulijevo otkriva kantu.",
                    color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
            }

            // ---- Sinkronizacija ----
            GroupTitle("Sinkronizacija")
            BoxedList {
                SwitchRow("Sinkroniziraj pri pokretanju", "Ručno: tipka gore lijevo ili povuci listu i drži", s.syncOnLaunch) { v -> store.settings { it.copy(syncOnLaunch = v) } }
                Divider()
                ActionRow("Provjera novih mailova", INTERVALS.find { it.first == s.syncMinutes }?.second ?: "${s.syncMinutes} min", subColor = wm.accentText,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.rotate(if (openInterval) 90f else 0f)) }) { openInterval = !openInterval }
                if (openInterval) INTERVALS.forEach { (m, label) ->
                    ActionRow(label, if (m == 0) "Samo tipkom ili povlačenjem liste" else null, leading = { Radio(s.syncMinutes == m) }) {
                        store.settings { it.copy(syncMinutes = m) }
                        SyncWorker.schedule(ctx, store.value.settings)
                    }
                }
                Text("U testnoj verziji svaka automatska sinkronizacija doda jedan lažni mail i pošalje obavijest.", color = wm.dim, fontSize = 12.sp,
                    modifier = Modifier.padding(14.dp))
            }

            // ---- Obavijesti ----
            GroupTitle("Obavijesti")
            BoxedList {
                state.accounts.forEach { a ->
                    ActionRow(a.name, a.notif.label, subColor = if (a.notif == NotifMode.SYSTEM) wm.dim else wm.accentText,
                        leading = { SolidBadge(a.name, Color(a.color), 30.dp) },
                        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.rotate(if (openNotif == a.id) 90f else 0f)) }) {
                        openNotif = if (openNotif == a.id) null else a.id
                    }
                    if (openNotif == a.id) NotifMode.entries.forEach { m ->
                        ActionRow(m.label, m.sub, leading = { Radio(a.notif == m) }) { store.updateAccount(a.id) { it.copy(notif = m) } }
                    }
                    Divider()
                }
                SwitchRow("Noćni mod", if (s.nightEnabled) "${hhmm(s.nightFrom)} – ${hhmm(s.nightTo)}" else "Isključeno", s.nightEnabled) { v -> store.settings { it.copy(nightEnabled = v) } }
                if (s.nightEnabled) Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeBox("Od", s.nightFrom, Modifier.weight(1f)) { TimePickerDialog(ctx, { _, h, m -> store.settings { it.copy(nightFrom = h * 60 + m) } }, s.nightFrom / 60, s.nightFrom % 60, true).show() }
                        TimeBox("Do", s.nightTo, Modifier.weight(1f)) { TimePickerDialog(ctx, { _, h, m -> store.settings { it.copy(nightTo = h * 60 + m) } }, s.nightTo / 60, s.nightTo % 60, true).show() }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.accent, if (wm.dark) 0.14f else 0.07f)).padding(12.dp)) {
                        Icon(Icons.Outlined.Bedtime, null, tint = wm.accentText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("U tom periodu nema obavijesti. Ujutro te u centru obavijesti čeka jedna obavijest s brojem novih mailova, bez zvuka, vibracije i paljenja ekrana.",
                            color = wm.fg, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
                Divider()
                ActionRow("Sistemske postavke obavijesti", "Ton, zaključani zaslon, točkica na ikoni",
                    trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = wm.dim) }) {
                    ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
                Divider()
                Box(Modifier.fillMaxWidth().clickable {
                    state.accounts.forEach { a -> store.updateAccount(a.id) { it.copy(notif = NotifMode.SYSTEM) } }
                    store.settings { it.copy(nightEnabled = false, nightFrom = 22 * 60, nightTo = 7 * 60) }
                }.padding(14.dp), contentAlignment = Alignment.Center) {
                    Text("Vrati obavijesti na zadano", color = wm.accentText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            // ---- Blokirani pošiljatelji ----
            GroupTitle("Blokirani pošiljatelji")
            BoxedList {
                val bl = state.settings.blocked
                if (bl.isEmpty()) Text("Nitko nije blokiran. Pošiljatelja blokiraš dugim pritiskom na mail u listi ili preko tri crte u otvorenom mailu.",
                    color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                bl.forEachIndexed { i, b ->
                    if (i > 0) Divider()
                    ActionRow(b.name.ifBlank { b.email }, b.email,
                        leading = { Avatar(b.name.ifBlank { b.email }, wm.error, 36.dp) },
                        trailing = {
                            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("Odblokiraj", color = wm.accentText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }) { store.unblock(b.email) }
                }
            }
            if (state.settings.blocked.isNotEmpty()) Text("Odblokiranjem se njegovi razgovori vraćaju iz Neželjene pošte u Pristiglu.",
                color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))

            // ---- Testni podaci i poništavanje ----
            GroupTitle("Testna verzija")
            BoxedList {
                ActionRow("Obriši sve lažne mailove", "Računi ostaju") { store.update { it.copy(conversations = emptyList()) } }
                Divider()
                SwitchRow("Simuliraj neuspjelo slanje", "Svaki poslani mail završi kao „Nije poslano”, da isprobaš ponovni pokušaj i Izlaznu poštu", s.failSend) { v ->
                    store.settings { it.copy(failSend = v) }
                }
            }
            Spacer(Modifier.height(20.dp))
            val danger = wm.errorBg
            val dangerBg = mix(wm.card, danger, if (wm.dark) 0.2f else 0.1f)
            Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(dangerBg)
                .clickable(role = Role.Button) { if (confirmReset) { store.resetSettings(); SyncWorker.schedule(ctx, store.value.settings); confirmReset = false } else confirmReset = true },
                contentAlignment = Alignment.Center) {
                Text(if (confirmReset) "Dodirni još jednom za potvrdu" else "Poništi sve postavke", color = wm.error,
                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text("Vraća izgled, izgled liste, sinkronizaciju, obavijesti, noćni mod i boje kartica. Računi, mailovi i blokirani ostaju.",
                color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
            Spacer(Modifier.height(16.dp))
            Text("WeMail ${com.egredzija.wemail.BuildConfig.VERSION_NAME} · testna verzija s lažnim računima i mailovima", color = wm.dim, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun LookRow(label: String, opts: List<Pair<String, String>>, sel: String, onPick: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = LocalWm.current.fg, fontSize = 15.sp)
        Segmented(opts, sel, onPick)
    }
}

@Composable
private fun ListPreview(L: ListLook) {
    val wm = LocalWm.current
    val rounded = L.style == "rounded"
    val base = if (rounded) (if (wm.dark) mix(wm.view, Color.White, 0.06f) else mix(wm.view, wm.fg, 0.035f)) else wm.view
    val size = when (L.iconSize) { "small" -> 32.dp; "large" -> 48.dp; else -> 40.dp }
    Column(Modifier.fillMaxWidth().background(wm.view).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(gapDp(L.gap))) {
        listOf(Triple("Marko Horvat", "Plan za vikend", 0xFFE62D42), Triple("Ana Kovač", "Redizajn web stranice – ponuda", 0xFF3A944A)).forEach { (n, subj, c) ->
            val shape = if (rounded) RoundedCornerShape(12.dp) else RectangleShape
            val line = if (L.divider == "color") wm.text(Color(c)) else wm.border
            Row(
                Modifier.fillMaxWidth().padding(horizontal = if (rounded) 8.dp else 0.dp).clip(shape).background(base)
                    .then(if (L.divider != "none" && rounded) Modifier.border(1.5.dp, line, shape) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (L.iconShape) {
                    "none" -> Text(n.take(1), color = wm.text(Color(c)), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.width(20.dp))
                    "square" -> Avatar(n, Color(c), size, RoundedCornerShape(size * 0.22f))
                    else -> Avatar(n, Color(c), size)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(n, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(subj, color = wm.dim, fontSize = 12.sp, maxLines = 1)
                }
            }
            if (!rounded && L.divider != "none") Box(Modifier.fillMaxWidth().height(if (L.divider == "color") 2.dp else 1.dp).background(line))
        }
    }
}

@Composable
private fun ColorDot(c: Color, on: Boolean, onClick: () -> Unit) {
    val wm = LocalWm.current
    Box(Modifier.size(32.dp).clip(CircleShape).border(2.dp, if (on) wm.fg else Color.Transparent, CircleShape).padding(3.dp).clip(CircleShape)
        .background(c).clickable(role = Role.RadioButton, onClick = onClick), contentAlignment = Alignment.Center) {
        if (on) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun TextField(label: String, value: String, onChange: (String) -> Unit) {
    val wm = LocalWm.current
    var text by remember(value) { mutableStateOf(value) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.06f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(label, color = wm.dim, fontSize = 12.sp)
        BasicTextField(text, { text = it; onChange(it) }, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 15.sp),
            cursorBrush = SolidColor(wm.accentText), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
    }
}

@Composable
private fun TimeBox(label: String, minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    val wm = LocalWm.current
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.06f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, color = wm.dim, fontSize = 12.sp)
        Text(hhmm(minutes), color = wm.fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
