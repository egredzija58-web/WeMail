package com.egredzija.wemail.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.data.Rule
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.i18n.t
import com.egredzija.wemail.mail.MailSync
import com.egredzija.wemail.sync.PushService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun sigToText(html: String): String = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
fun textToSig(text: String): String = text.trim().split("\n").joinToString("<br>") { android.text.TextUtils.htmlEncode(it) }

/** Instant obavijesti, grupiranje, potpisi, pravila i sigurnosna kopija. */
@Composable
fun ExtraSettings(store: Store) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = store.value
    val s = state.settings

    // ---- Instant obavijesti i grupiranje ----
    GroupTitle(t("Instant obavijesti i grupiranje"))
    BoxedList {
        SwitchRow(t("Instant obavijesti"), t("Stalna veza s poslužiteljem: mail stiže odmah, ne svakih 15 minuta. Android tada prikazuje tihu obavijest „WeMail čeka nove mailove”."), s.instant) { v ->
            store.settings { it.copy(instant = v) }; PushService.refresh(ctx)
        }
        Divider()
        SwitchRow(t("Grupiraj obavijesti i newslettere"), t("Temu, Alibaba, Google obavijesti i sl. skupljene u jedan red na vrhu liste."), s.groupBulk) { v ->
            store.settings { it.copy(groupBulk = v) }
        }
    }

    // ---- Potpisi ----
    GroupTitle(t("Potpisi"))
    var editing by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    BoxedList {
        state.accounts.forEachIndexed { i, a ->
            if (i > 0) Divider()
            ActionRow(a.name, if (a.signature.isBlank()) t("Bez potpisa") else sigToText(a.signature).lines().take(2).joinToString(" · "),
                leading = { SolidBadge(a.name, Color(a.color), 30.dp) }) {
                if (editing == a.id) editing = null else { editing = a.id; draft = sigToText(a.signature) }
            }
            if (editing == a.id) Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(draft, { draft = it }, textStyle = TextStyle(color = wm.fg, fontSize = 14.sp), cursorBrush = SolidColor(wm.accentText),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(12.dp))
                if (a.signature.contains("<img", true) || a.signature.contains("<a ", true))
                    Text(t("Potpis iz Gmaila ima slike ili poveznice. Spremanjem ovdje postaje običan tekst."), color = wm.dim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(t("Spremi"), modifier = Modifier.weight(1f)) {
                        store.updateAccount(a.id) { it.copy(signature = textToSig(draft)) }; editing = null
                    }
                    if (a.provider == Provider.GMAIL) PillButton(t("Iz Gmaila"), primary = false, modifier = Modifier.weight(1f)) {
                        scope.launch {
                            val sig = runCatching { MailSync.importSignature(ctx.applicationContext, store, a.id, force = true) }.getOrNull()
                            Toast.makeText(ctx, if (sig.isNullOrBlank()) t("U Gmailu nema potpisa") else t("Potpis je preuzet iz Gmaila"), Toast.LENGTH_SHORT).show()
                            editing = null
                        }
                    }
                }
            }
        }
    }
    Text(t("Potpis se dodaje na dno novih mailova i odgovora. Gmail svoj potpis dodaje samo u svojoj aplikaciji, pa ga WeMail preuzme jednom."),
        color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))

    // ---- Pravila ----
    GroupTitle(t("Pravila"))
    BoxedList {
        if (s.rules.isEmpty()) Text(t("Nema pravila. Pravilo najbrže napraviš dugim pritiskom na mail → Pravilo za pošiljatelja."),
            color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
        s.rules.forEachIndexed { i, r ->
            if (i > 0) Divider()
            val act = RULE_ACTIONS.find { it.first == r.action }?.second ?: r.action
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    ActionRow((if (r.field == "subject") t("Tema") else t("Pošiljatelj")) + ": " + r.text, "→ $act") { ActionUi.rule = r }
                }
                Switch(r.on, { v -> store.settings { st -> st.copy(rules = st.rules.map { if (it.id == r.id) it.copy(on = v) else it }) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = wm.accentFill), modifier = Modifier.padding(end = 12.dp))
            }
        }
        Divider()
        ActionRow(t("Dodaj pravilo"), leading = { Icon(Icons.Outlined.Add, null, tint = wm.accentText) }) {
            ActionUi.rule = Rule(java.util.UUID.randomUUID().toString(), "from", "", "archive")
        }
    }

    // ---- Sigurnosna kopija ----
    GroupTitle(t("Sigurnosna kopija"))
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportBackup().toByteArray()) } }.isSuccess
            }
            Toast.makeText(ctx, if (ok) t("Kopija je spremljena") else t("Kopija se ne može spremiti"), Toast.LENGTH_SHORT).show()
        }
    }
    val loader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { store.importBackup(ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }) }
            }
            res.onSuccess { n ->
                PushService.refresh(ctx, restart = true)
                Toast.makeText(ctx, if (n > 0) t("Kopija je vraćena. Prijavi se ponovno u {0} vraćena računa.", n) else t("Kopija je vraćena"), Toast.LENGTH_LONG).show()
            }.onFailure { Toast.makeText(ctx, t("Ovo nije WeMail kopija"), Toast.LENGTH_SHORT).show() }
        }
    }
    BoxedList {
        ActionRow(t("Spremi kopiju na telefon"), t("Postavke, računi (bez lozinki), potpisi, pravila, skice"),
            leading = { Icon(Icons.Outlined.Download, null, tint = wm.accentText) }) {
            saver.launch("WeMail-kopija-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()) + ".json")
        }
        Divider()
        ActionRow(t("Vrati iz kopije"), t("Računi se nakon vraćanja prijave ponovno"),
            leading = { Icon(Icons.Outlined.Upload, null, tint = wm.accentText) }) { loader.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }
    }
    Text(t("Kopija ne sadrži lozinke ni mailove: mailovi su na poslužitelju i ponovno se preuzmu nakon prijave."),
        color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
}
