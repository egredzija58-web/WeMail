package com.egredzija.wemail.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Rule
import com.egredzija.wemail.data.Rules
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.i18n.t
import com.egredzija.wemail.mail.MailSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Prozori koje otvaraju izbornici iz liste i iz razgovora (odjava s newslettera, pravilo). */
object ActionUi {
    var unsub by mutableStateOf<Conversation?>(null)
    var rule by mutableStateOf<Rule?>(null)
}

val RULE_ACTIONS: List<Pair<String, String>> get() = listOf(
    "archive" to t("Arhiviraj"), "read" to t("Označi pročitano"), "bulk" to t("U obavijesti"), "spam" to t("Neželjena pošta"),
    "pin" to t("Prikvači"), "mute" to t("Utišaj"), "shade" to t("Sjenčaj"), "trash" to t("Obriši")
)

@Composable
fun ActionDialogs(store: Store, push: (Screen) -> Unit) {
    ActionUi.unsub?.let { c -> UnsubscribeDialog(store, c, push) { ActionUi.unsub = null } }
    ActionUi.rule?.let { r -> RuleDialog(store, r) { ActionUi.rule = null } }
}

@Composable
private fun DialogCard(content: @Composable () -> Unit) {
    val wm = LocalWm.current
    Column(Modifier.width(300.dp).clip(RoundedCornerShape(20.dp)).background(wm.card).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
}

private class Unsub(val oneClick: String?, val web: String?, val mail: String?)

private fun parseUnsub(h: Map<String, String>): Unsub {
    val links = Regex("<([^>]+)>").findAll(h["list-unsubscribe"].orEmpty()).map { it.groupValues[1].trim() }.toList()
    val web = links.firstOrNull { it.startsWith("https://", true) || it.startsWith("http://", true) }
    val mail = links.firstOrNull { it.startsWith("mailto:", true) }
    val one = if (web != null && h["list-unsubscribe-post"].orEmpty().contains("One-Click", true)) web else null
    return Unsub(one, web, mail)
}

/** Odjava: jednim dodirom (RFC 8058), preko stranice pošiljatelja ili mailom; po želji i pravilo za buduće mailove. */
@Composable
private fun UnsubscribeDialog(store: Store, c: Conversation, push: (Screen) -> Unit, onClose: () -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<Unsub?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var alsoArchive by remember { mutableStateOf(true) }
    val sender = c.messages.lastOrNull { !it.mine }?.from
    LaunchedEffect(c.id) {
        info = runCatching { parseUnsub(MailSync.unsubscribeInfo(ctx.applicationContext, store, c)) }.getOrNull()
        loading = false
    }
    fun ruleAfter() {
        if (alsoArchive && sender != null) {
            val r = Rule(java.util.UUID.randomUUID().toString(), "from", sender.email, "archive")
            store.settings { it.copy(rules = it.rules + r) }
            Rules.apply(store, listOf(c.id))
        }
    }
    Dialog(onDismissRequest = onClose) {
        DialogCard {
            Text(t("Odjava s newslettera"), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(sender?.let { "${it.name} · ${it.email}" } ?: c.subject, color = wm.dim, fontSize = 13.sp, textAlign = TextAlign.Center)
            val u = info
            when {
                loading -> CircularProgressIndicator(color = wm.accentFill, modifier = Modifier.size(28.dp))
                u == null || (u.web == null && u.mail == null) ->
                    Text(t("Ovaj mail nema poveznicu za odjavu. Možeš napraviti pravilo da se njegovi mailovi sami arhiviraju."), color = wm.fg, fontSize = 13.sp, textAlign = TextAlign.Center)
                else -> {
                    Text(when {
                        u.oneClick != null -> t("Pošiljatelj podržava odjavu jednim dodirom.")
                        u.web != null -> t("Otvorit će se stranica pošiljatelja za odjavu.")
                        else -> t("Odjava ide mailom pošiljatelju.")
                    }, color = wm.fg, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
            if (sender != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { alsoArchive = !alsoArchive }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(if (alsoArchive) wm.accentFill else Color.Transparent)
                    .border(2.dp, if (alsoArchive) wm.accentFill else wm.dim, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                    if (alsoArchive) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(t("Buduće mailove ovog pošiljatelja odmah arhiviraj"), color = wm.fg, fontSize = 13.sp)
            }
            Spacer(Modifier.height(2.dp))
            if (u != null && u.oneClick != null) PillButton(if (busy) t("Odjavljujem…") else t("Odjavi me"), enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            val con = URL(u.oneClick).openConnection() as HttpURLConnection
                            con.requestMethod = "POST"; con.doOutput = true; con.connectTimeout = 15_000; con.readTimeout = 15_000
                            con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                            con.outputStream.use { it.write("List-Unsubscribe=One-Click".toByteArray()) }
                            val code = con.responseCode; con.disconnect(); code in 200..399
                        }.getOrDefault(false)
                    }
                    busy = false
                    if (ok) { ruleAfter(); Toast.makeText(ctx, t("Odjava je poslana"), Toast.LENGTH_SHORT).show(); onClose() }
                    else Toast.makeText(ctx, t("Odjava jednim dodirom nije uspjela. Pokušaj preko stranice."), Toast.LENGTH_LONG).show()
                }
            }
            if (u?.web != null && (u.oneClick == null || !busy)) PillButton(t("Otvori stranicu za odjavu"), primary = u.oneClick == null, modifier = Modifier.fillMaxWidth()) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                ruleAfter(); onClose()
            }
            if (u?.mail != null && u.web == null) PillButton(t("Napiši mail za odjavu"), modifier = Modifier.fillMaxWidth()) {
                val mu = Uri.parse(u.mail)
                val to = u.mail.removePrefix("mailto:").substringBefore("?")
                val subject = mu.getQueryParameter("subject") ?: "unsubscribe"
                ruleAfter(); onClose()
                push(Screen.Compose(c.accountId, to, subject, mu.getQueryParameter("body") ?: "unsubscribe"))
            }
            if (!loading && (u == null || (u.web == null && u.mail == null)) && sender != null) PillButton(t("Napravi pravilo"), modifier = Modifier.fillMaxWidth()) {
                onClose(); ActionUi.rule = Rule(java.util.UUID.randomUUID().toString(), "from", sender.email, "archive")
            }
            PillButton(t("Odustani"), primary = false, modifier = Modifier.fillMaxWidth()) { onClose() }
        }
    }
}

/** Uređivanje pravila: polje, tekst, radnja; spremi ili spremi i primijeni na postojeće mailove. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(store: Store, initial: Rule, onClose: () -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    var field by remember { mutableStateOf(initial.field) }
    var text by remember { mutableStateOf(initial.text) }
    var action by remember { mutableStateOf(initial.action) }
    var shade by remember { mutableStateOf(initial.shade ?: SHADES.firstNotNullOfOrNull { it.first }) }
    val exists = store.value.settings.rules.any { it.id == initial.id }
    fun save(applyNow: Boolean) {
        val r = initial.copy(field = field, text = text.trim(), action = action, shade = if (action == "shade") shade else null)
        store.settings { s -> s.copy(rules = if (exists) s.rules.map { if (it.id == r.id) r else it } else s.rules + r) }
        if (applyNow) {
            val ids = store.value.conversations.filter { it.folder == "inbox" && Rules.matches(r, it) }.map { it.id }
            Rules.apply(store, ids)
            Toast.makeText(ctx, t("Pravilo je primijenjeno na {0} razgovora", ids.size), Toast.LENGTH_SHORT).show()
        }
        onClose()
    }
    Dialog(onDismissRequest = onClose) {
        DialogCard {
            Text(if (exists) t("Uredi pravilo") else t("Novo pravilo"), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(t("Kad stigne mail u kojem"), color = wm.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            Segmented(listOf("from" to t("Pošiljatelj"), "subject" to t("Tema")), field) { field = it }
            Text(t("sadrži"), color = wm.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            BasicTextField(text, { text = it }, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 15.sp), cursorBrush = SolidColor(wm.accentText),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(12.dp))
            Text(t("napravi:"), color = wm.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RULE_ACTIONS.forEach { (k, l) ->
                    val on = action == k
                    Text(l, color = if (on) Color.White else wm.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) wm.accentFill else mix(wm.card, wm.fg, 0.08f))
                            .clickable { action = k }.padding(horizontal = 12.dp, vertical = 7.dp))
                }
            }
            if (action == "shade") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SHADES.mapNotNull { it.first }.forEach { col ->
                    Box(Modifier.size(28.dp).clip(CircleShape).background(mix(wm.card, Color(col), 0.5f))
                        .border(2.dp, if (shade == col) wm.accentFill else wm.border, CircleShape).clickable { shade = col })
                }
            }
            Spacer(Modifier.height(2.dp))
            PillButton(t("Spremi i primijeni na postojeće"), enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { save(true) }
            PillButton(t("Spremi"), primary = false, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { save(false) }
            if (exists) Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(wm.errorBg)
                .clickable { store.settings { s -> s.copy(rules = s.rules.filter { it.id != initial.id }) }; onClose() }, contentAlignment = Alignment.Center) {
                Text(t("Obriši pravilo"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            PillButton(t("Odustani"), primary = false, modifier = Modifier.fillMaxWidth()) { onClose() }
        }
    }
}
