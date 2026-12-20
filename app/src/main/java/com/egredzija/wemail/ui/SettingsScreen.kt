package com.egredzija.wemail.ui

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.egredzija.wemail.i18n.t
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
import com.egredzija.wemail.data.NotifMode
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.data.ThemeMode
import com.egredzija.wemail.sync.SyncWorker

private val INTERVALS get() = listOf(0 to t("Ručno"), 15 to t("Svakih 15 minuta"), 30 to t("Svakih 30 minuta"), 60 to t("Svaki sat"), 120 to t("Svaka 2 sata"), 360 to t("Svakih 6 sati"))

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
        HeaderBar(t("Postavke"), start = { IconBtn(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag"), onClick = back) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 24.dp)) {

            // ---- Računi i kartice ----
            GroupTitle(t("Računi i kartice na dnu"))
            BoxedList {
                ActionRow(allTabLabel(s.allTabName), t("Prva kartica, svi računi zajedno"), leading = { SolidBadge(allTabLabel(s.allTabName), wm.accent, 30.dp) },
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim) }) { openAcc = if (openAcc == "all") null else "all" }
                if (openAcc == "all") Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    TextField(t("Naziv kartice"), allTabLabel(s.allTabName)) { v -> store.settings { it.copy(allTabName = v.ifBlank { "Svi" }) } }
                }
                state.accounts.forEachIndexed { i, a ->
                    Divider()
                    ActionRow(a.name, "${a.email} · ${a.provider.label}", leading = { SolidBadge(a.name, Color(a.color), 30.dp) },
                        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.rotate(if (openAcc == a.id) 90f else 0f)) }) {
                        openAcc = if (openAcc == a.id) null else a.id
                    }
                    if (openAcc == a.id) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextField(t("Naziv kartice"), a.name) { v -> store.updateAccount(a.id) { it.copy(name = v) } }
                        Text(t("Boja kartice"), color = wm.dim, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ACCOUNT_COLORS.forEach { c -> ColorDot(Color(c), a.color == c) { store.updateAccount(a.id) { it.copy(color = c) } } }
                        }
                        if (a.needsAuth) ReauthButton(store, a.id)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(t("Gore"), primary = false, enabled = i > 0, modifier = Modifier.weight(1f)) { store.moveAccount(a.id, -1) }
                            PillButton(t("Dolje"), primary = false, enabled = i < state.accounts.size - 1, modifier = Modifier.weight(1f)) { store.moveAccount(a.id, 1) }
                        }
                        PillButton(t("Ukloni račun"), primary = false, modifier = Modifier.fillMaxWidth()) { store.removeAccount(a.id); openAcc = null }
                    }
                }
                Divider()
                ActionRow(t("Dodaj račun"), t("Gmail, Outlook, Yahoo ili drugi IMAP"), subColor = wm.dim) { push(Screen.AddAccount) }
            }

            // ---- Izgled ----
            GroupTitle(t("Izgled"))
            BoxedList {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Jezik"), color = wm.fg, fontSize = 15.sp)
                    Segmented(listOf("hr" to "Hrvatski", "en" to "English"), s.lang) { v -> store.settings { it.copy(lang = v) } }
                    Text(t("Stil"), color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    Segmented(ThemeMode.entries.map { it.name to it.label }, s.mode.name) { v -> store.settings { it.copy(mode = ThemeMode.valueOf(v)) } }
                    Text(t("Boja naglaska"), color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    val cur = ACCENTS.find { it.key == s.accent } ?: ACCENTS.first()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ACCENTS.forEach { ac -> ColorDot(Color(ac.bg), ac.key == cur.key) { store.settings { it.copy(accent = ac.key) } } }
                    }
                    Text(cur.name, color = wm.dim, fontSize = 12.sp)
                    Text(t("Prikaz razgovora"), color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    Segmented(listOf("default" to t("Zadano"), "chat" to t("Poruke"), "full" to t("Cijeli mail")), s.threadView) { v -> store.settings { it.copy(threadView = v) } }
                    Text(when (s.threadView) {
                        "chat" -> t("Razgovor se otvara kao Poruke.")
                        "full" -> t("Razgovor se otvara kao Cijeli mailovi.")
                        else -> t("Kao dosad: razgovor se otvara kao Poruke.")
                    } + t(" Gumbom na vrhu razgovora i dalje možeš promijeniti prikaz."), color = wm.dim, fontSize = 12.sp)
                    Text(t("Redoslijed mailova u razgovoru"), color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    Segmented(listOf("new" to t("Najnoviji gore"), "old" to t("Najnoviji dolje")), if (s.newestFirst) "new" else "old") { v -> store.settings { it.copy(newestFirst = v == "new") } }
                    Text(t("Ručka izbornika s mapama"), color = wm.fg, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    Segmented(listOf("left" to t("Lijevi rub"), "right" to t("Desni rub")), s.drawerSide) { v -> store.settings { it.copy(drawerSide = v) } }
                    Text(t("Dodirni ručku ili je povuci prema sredini za izbornik s mapama i računima."), color = wm.dim, fontSize = 12.sp)
                }
            }

            // ---- Izgled liste ----
            GroupTitle(t("Izgled liste mailova"))
            BoxedList {
                ListPreview(s.list)
                Divider()
                val L = s.list
                fun setL(f: (ListLook) -> ListLook) = store.settings { it.copy(list = f(it.list)) }
                LookRow(t("Stil liste"), listOf("standard" to t("Standardni"), "rounded" to t("Zaobljeni")), L.style) { v -> setL { it.copy(style = v) } }
                LookRow(t("Razmak između mailova"), listOf("none" to t("Bez"), "small" to t("Mali"), "medium" to t("Srednji"), "large" to t("Veliki")), L.gap) { v -> setL { it.copy(gap = v) } }
                LookRow(t("Razdjelnik"), listOf("line" to t("Siva linija"), "color" to t("Boja računa"), "none" to t("Bez")), L.divider) { v -> setL { it.copy(divider = v) } }
                LookRow(t("Veličina ikone"), listOf("small" to t("Mala"), "medium" to t("Srednja"), "large" to t("Velika")), L.iconSize) { v -> setL { it.copy(iconSize = v) } }
                LookRow(t("Veličina naslova"), listOf("small" to t("Mali"), "medium" to t("Srednji"), "large" to t("Veliki"), "xlarge" to t("Najveći")), L.textSize) { v -> setL { it.copy(textSize = v) } }
                LookRow(t("Oblik ikone"), listOf("circle" to t("Krug"), "square" to t("Kvadrat"), "none" to t("Samo slovo")), L.iconShape) { v -> setL { it.copy(iconShape = v) } }
                Text(t("Dugi pritisak na mail otvara izbornik: prikvači, boja sjenčanja, utišaj, obriši. Povlačenje maila ulijevo otkriva kantu."),
                    color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
            }

            // ---- Sinkronizacija ----
            GroupTitle(t("Sinkronizacija"))
            BoxedList {
                SwitchRow(t("Sinkroniziraj pri pokretanju"), t("Ručno: tipka gore lijevo ili povuci listu i drži"), s.syncOnLaunch) { v -> store.settings { it.copy(syncOnLaunch = v) } }
                Divider()
                ActionRow(t("Provjera novih mailova"), INTERVALS.find { it.first == s.syncMinutes }?.second ?: t("{0} min", s.syncMinutes), subColor = wm.accentText,
                    trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.rotate(if (openInterval) 90f else 0f)) }) { openInterval = !openInterval }
                if (openInterval) INTERVALS.forEach { (m, label) ->
                    ActionRow(label, if (m == 0) t("Samo tipkom ili povlačenjem liste") else null, leading = { Radio(s.syncMinutes == m) }) {
                        store.settings { it.copy(syncMinutes = m) }
                        SyncWorker.schedule(ctx, store.value.settings)
                    }
                }
                Divider()
                run {
                    @Suppress("UNUSED_VARIABLE") val tick = Battery.tick
                    val ok = Battery.allowed(ctx)
                    ActionRow(t("Rad u pozadini"), if (ok) t("Dopušten, štednja baterije isključena za WeMail") else t("Ograničen štednjom baterije. Dodirni za dopuštenje."),
                        subColor = if (ok) wm.dim else wm.accentText,
                        trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = wm.dim) }) {
                        if (ok) runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } else Battery.request(ctx)
                    }
                }
                Text(t("Automatska sinkronizacija preuzima nove mailove u pozadini (Android je može malo odgoditi radi baterije) i šalje obavijest."), color = wm.dim, fontSize = 12.sp,
                    modifier = Modifier.padding(14.dp))
            }

            // ---- Obavijesti ----
            GroupTitle(t("Obavijesti"))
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
                SwitchRow(t("Noćni mod"), if (s.nightEnabled) "${hhmm(s.nightFrom)} – ${hhmm(s.nightTo)}" else t("Isključeno"), s.nightEnabled) { v -> store.settings { it.copy(nightEnabled = v) } }
                if (s.nightEnabled) Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeBox(t("Od"), s.nightFrom, Modifier.weight(1f)) { TimePickerDialog(ctx, { _, h, m -> store.settings { it.copy(nightFrom = h * 60 + m) } }, s.nightFrom / 60, s.nightFrom % 60, true).show() }
                        TimeBox(t("Do"), s.nightTo, Modifier.weight(1f)) { TimePickerDialog(ctx, { _, h, m -> store.settings { it.copy(nightTo = h * 60 + m) } }, s.nightTo / 60, s.nightTo % 60, true).show() }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.accent, if (wm.dark) 0.14f else 0.07f)).padding(12.dp)) {
                        Icon(Icons.Outlined.Bedtime, null, tint = wm.accentText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(t("U tom periodu nema obavijesti. Ujutro te u centru obavijesti čeka jedna obavijest s brojem novih mailova, bez zvuka, vibracije i paljenja ekrana."),
                            color = wm.fg, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
                Divider()
                ActionRow(t("Sistemske postavke obavijesti"), t("Ton, zaključani zaslon, točkica na ikoni"),
                    trailing = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = wm.dim) }) {
                    ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
                Divider()
                Box(Modifier.fillMaxWidth().clickable {
                    state.accounts.forEach { a -> store.updateAccount(a.id) { it.copy(notif = NotifMode.SYSTEM) } }
                    store.settings { it.copy(nightEnabled = false, nightFrom = 22 * 60, nightTo = 7 * 60) }
                }.padding(14.dp), contentAlignment = Alignment.Center) {
                    Text(t("Vrati obavijesti na zadano"), color = wm.accentText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            ExtraSettings(store)

            // ---- Blokirani pošiljatelji ----
            GroupTitle(t("Blokirani pošiljatelji"))
            BoxedList {
                val bl = state.settings.blocked
                if (bl.isEmpty()) Text(t("Nitko nije blokiran. Pošiljatelja blokiraš dugim pritiskom na mail u listi ili preko tri crte u otvorenom mailu."),
                    color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                bl.forEachIndexed { i, b ->
                    if (i > 0) Divider()
                    ActionRow(b.name.ifBlank { b.email }, b.email,
                        leading = { Avatar(b.name.ifBlank { b.email }, wm.error, 36.dp) },
                        trailing = {
                            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(t("Odblokiraj"), color = wm.accentText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }) { store.unblock(b.email) }
                }
            }
            if (state.settings.blocked.isNotEmpty()) Text(t("Odblokiranjem se njegovi razgovori vraćaju iz Neželjene pošte u Pristiglu."),
                color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))

            // ---- Ažuriranje ----
            GroupTitle(t("Ažuriranje"))
            BoxedList {
                val u = Updater
                ActionRow(t("Provjeri ažuriranje"), when {
                    u.checking -> t("Provjeravam…")
                    u.available != null -> t("Dostupna je verzija {0} (sad imaš {1})", u.available!!.version, com.egredzija.wemail.BuildConfig.VERSION_NAME)
                    u.upToDate -> t("Imaš najnoviju verziju ({0})", com.egredzija.wemail.BuildConfig.VERSION_NAME)
                    else -> t("Sad imaš verziju {0}", com.egredzija.wemail.BuildConfig.VERSION_NAME)
                }) { u.check() }
                if (u.available != null) Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val p = u.progress
                    if (p != null) {
                        androidx.compose.material3.LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = wm.accentText, trackColor = mix(wm.card, wm.fg, 0.1f))
                        Text(t("Preuzimanje… {0} %", (p * 100).toInt()), color = wm.dim, fontSize = 12.sp)
                    } else PillButton(t("Preuzmi i instaliraj {0}", u.available!!.version), modifier = Modifier.fillMaxWidth()) { u.downloadAndInstall(ctx) }
                }
                u.error?.let { Text(it, color = wm.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) }
                Divider()
                SwitchRow(t("Provjeri pri pokretanju"), t("Javi kad je na GitHubu nova verzija"), s.autoUpdate) { v -> store.settings { it.copy(autoUpdate = v) } }
            }

            Spacer(Modifier.height(20.dp))
            val danger = wm.errorBg
            val dangerBg = mix(wm.card, danger, if (wm.dark) 0.2f else 0.1f)
            // Prvi dodir naoruža tipku; zatim je treba držati 3 sekunde (traka se puni), da se ne aktivira slučajno.
            val hold = remember { androidx.compose.animation.core.Animatable(0f) }
            val holdScope = rememberCoroutineScope()
            Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(dangerBg)
                .drawBehind { drawRect(danger.copy(alpha = 0.55f), size = size.copy(width = size.width * hold.value)) }
                .pointerInput(confirmReset) {
                    detectTapGestures(onPress = {
                        if (!confirmReset) { tryAwaitRelease(); confirmReset = true; return@detectTapGestures }
                        val job = holdScope.launch {
                            hold.snapTo(0f)
                            hold.animateTo(1f, androidx.compose.animation.core.tween(3000, easing = androidx.compose.animation.core.LinearEasing))
                            store.resetSettings(); SyncWorker.schedule(ctx, store.value.settings); confirmReset = false
                            android.widget.Toast.makeText(ctx, t("Postavke su poništene"), android.widget.Toast.LENGTH_SHORT).show()
                            hold.snapTo(0f)
                        }
                        tryAwaitRelease()
                        if (job.isActive) { job.cancel(); holdScope.launch { hold.animateTo(0f, androidx.compose.animation.core.tween(250)) } }
                    })
                },
                contentAlignment = Alignment.Center) {
                Text(if (confirmReset) t("Drži 3 sekunde za potvrdu") else t("Poništi sve postavke"), color = wm.error,
                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(t("Vraća izgled, izgled liste, sinkronizaciju, obavijesti, noćni mod i boje kartica. Računi, mailovi i blokirani ostaju."),
                color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
            Spacer(Modifier.height(16.dp))
            Text("WeMail ${com.egredzija.wemail.BuildConfig.VERSION_NAME}", color = wm.dim, fontSize = 12.sp,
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
                    val ts = when (L.textSize) { "small" -> 0.9f; "large" -> 1.15f; "xlarge" -> 1.3f; else -> 1f }
                    Text(n, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = (14 * ts).sp)
                    Text(subj, color = wm.dim, fontSize = (12 * ts).sp, maxLines = 1)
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
