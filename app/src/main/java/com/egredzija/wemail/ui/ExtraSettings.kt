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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.clickable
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
    var loadingSig by remember { mutableStateOf<String?>(null) }
    var imageFor by remember { mutableStateOf<String?>(null) }
    // Slika u potpisu: smanji na najviše 480 px širine i spremi u potpis (pri slanju postaje ugrađena slika maila).
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = imageFor; imageFor = null
        if (uri != null && id != null) scope.launch {
            val img = withContext(Dispatchers.IO) { runCatching { sigImage(ctx, uri) }.getOrNull() }
            if (img == null) Toast.makeText(ctx, t("Slika se ne može učitati"), Toast.LENGTH_SHORT).show()
            else store.updateAccount(id) { it.copy(signature = (if (it.signature.isBlank()) "" else it.signature + "<br>") + img) }
        }
    }
    BoxedList {
        state.accounts.forEachIndexed { i, a ->
            if (i > 0) Divider()
            val imgs = sigImages(a.signature)
            ActionRow(a.name, if (a.signature.isBlank()) t("Bez potpisa") else sigToText(a.signature).lines().filter { it.isNotBlank() }.take(2).joinToString(" · ")
                .ifBlank { t("Samo slika") } + if (imgs.isNotEmpty()) "  🖼" else "",
                leading = { SolidBadge(a.name, Color(a.color), 30.dp) }) {
                if (editing == a.id) editing = null else { editing = a.id; draft = sigToText(a.signature) }
            }
            if (loadingSig == a.id) Row(Modifier.padding(start = 58.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.CircularProgressIndicator(color = wm.accentFill, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                Text(t("Učitavam…"), color = wm.dim, fontSize = 13.sp)
            }
            if (editing == a.id) Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(draft, { draft = it }, textStyle = TextStyle(color = wm.fg, fontSize = 14.sp), cursorBrush = SolidColor(wm.accentText),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(12.dp))
                // Slike u potpisu (pregled; dodir uklanja).
                imgs.forEach { tag ->
                    val bmp = remember(tag) { sigBitmap(tag) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (bmp != null) androidx.compose.foundation.Image(bmp.asImageBitmap(), null, modifier = Modifier.heightIn(max = 90.dp).weight(1f, fill = false))
                        else Text(t("Slika s poveznicom"), color = wm.dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                        Text(t("Ukloni"), color = wm.error, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { store.updateAccount(a.id) { it.copy(signature = it.signature.replace(tag, "")) } }.padding(8.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(t("Spremi"), modifier = Modifier.weight(1f)) {
                        // Tekst se zamijeni, slike ostaju.
                        store.updateAccount(a.id) { it.copy(signature = (textToSig(draft) + sigImages(it.signature).joinToString("") { "<br>$it" }).removePrefix("<br>")) }
                        editing = null
                    }
                    PillButton(t("Slika"), primary = false, modifier = Modifier.weight(1f)) { imageFor = a.id; picker.launch("image/*") }
                }
                if (a.provider == Provider.GMAIL) PillButton(t("Preuzmi iz Gmaila"), primary = false, enabled = loadingSig == null, modifier = Modifier.fillMaxWidth()) {
                    editing = null; loadingSig = a.id
                    scope.launch {
                        val sig = runCatching { MailSync.importSignature(ctx.applicationContext, store, a.id, force = true) }.getOrNull()
                        loadingSig = null
                        Toast.makeText(ctx, if (sig.isNullOrBlank()) t("U Gmailu nema potpisa") else t("Potpis je preuzet iz Gmaila"), Toast.LENGTH_SHORT).show()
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

    // ---- Animacija ----
    GroupTitle(t("Animacija"))
    BoxedList {
        SwitchRow(t("Animacija prijelaza"), t("Novi sloj (mapa, razgovor, cijeli mail) uklizne s desnog ruba"), s.layerAnim) { v -> store.settings { it.copy(layerAnim = v) } }
        if (s.layerAnim) {
            Divider()
            var ms by androidx.compose.runtime.remember(s.layerAnimMs) { androidx.compose.runtime.mutableFloatStateOf(s.layerAnimMs.toFloat()) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Trajanje"), color = wm.fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(if (ms < 1f) t("Bez animacije") else String.format(java.util.Locale.ROOT, "%.1f s", ms / 1000f), color = wm.accentText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                androidx.compose.material3.Slider(value = ms, onValueChange = { ms = kotlin.math.round(it / 100f) * 100f },
                    onValueChangeFinished = { val v = ms.toInt(); store.settings { it.copy(layerAnimMs = v) } },
                    valueRange = 0f..2000f, steps = 19,
                    colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = wm.accentFill, activeTrackColor = wm.accentFill, inactiveTrackColor = wm.border,
                        activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
            }
        }
    }

    // ---- Uvod ----
    GroupTitle(t("Pomoć"))
    BoxedList {
        ActionRow(t("Pokaži uvod"), t("Slajdovi s osnovnim kretnjama u aplikaciji")) { store.settings { it.copy(onboarded = false) } }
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

/** Oznake <img> u potpisu. */
fun sigImages(html: String): List<String> = Regex("<img[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()

/** Pregled slike iz potpisa (samo za data: slike). */
fun sigBitmap(tag: String): android.graphics.Bitmap? = runCatching {
    val data = Regex("base64,([^\"']+)").find(tag)!!.groupValues[1]
    val b = android.util.Base64.decode(data, android.util.Base64.DEFAULT)
    android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)
}.getOrNull()

/** Slika iz galerije → <img> s data: sadržajem, najviše 480 px široka. */
fun sigImage(ctx: android.content.Context, uri: android.net.Uri): String {
    val src = ctx.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) } ?: error("slika")
    val w = minOf(480, src.width)
    val bmp = if (src.width > w) android.graphics.Bitmap.createScaledBitmap(src, w, src.height * w / src.width, true) else src
    val out = java.io.ByteArrayOutputStream()
    val png = bmp.hasAlpha()
    bmp.compress(if (png) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
    val b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
    return "<img src=\"data:image/${if (png) "png" else "jpeg"};base64,$b64\" width=\"${bmp.width / 2}\" style=\"max-width:100%\">"
}
