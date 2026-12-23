@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.egredzija.wemail.ui

import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.isImeVisible
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.egredzija.wemail.i18n.t
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.egredzija.wemail.data.Store

@Composable
fun ComposeScreen(store: Store, args: Screen.Compose, back: () -> Unit) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val state by store.state.collectAsState()
    if (state.accounts.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { back() }; return }
    val replyConv = args.replyConv?.let { id -> state.conversations.find { it.id == id } }
    var from by remember { mutableStateOf(replyConv?.accountId ?: args.accountId ?: state.accounts.first().id) }
    var pickFrom by remember { mutableStateOf(false) }
    val chips = remember { androidx.compose.runtime.mutableStateListOf<String>().apply {
        args.to.split(',', ';').map { cleanAddr(it) }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.forEach { add(it) } } }
    var toInput by remember { mutableStateOf("") }
    // Poznati ljudi iz dosadašnjih mailova, za prijedloge i imena na čipovima.
    val people by androidx.compose.runtime.produceState(emptyList<com.egredzija.wemail.data.Person>(), state.conversations) {
        val convs = state.conversations; val own = state.accounts.map { it.email.lowercase() }.toSet()
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { collectContacts(convs, own) }
    }
    val toList = chips.toList() + listOfNotNull(cleanAddr(toInput).takeIf { isEmail(it) })
    val to = toList.joinToString(", ")
    var subject by remember { mutableStateOf(args.subject) }
    val editor = remember { EditorState() }
    val atts = remember { androidx.compose.runtime.mutableStateListOf<com.egredzija.wemail.data.Attachment>().apply {
        // Skica: vrati i njezine privitke.
        args.draftId?.let { id -> state.conversations.find { it.id == id }?.messages?.lastOrNull()?.attachments?.let { addAll(it) } }
        // Datoteke podijeljene iz druge aplikacije.
        addAll(args.atts)
    } }
    val acc = state.accounts.find { it.id == from } ?: state.accounts.first()
    val canSend = toList.isNotEmpty() && chips.all { isEmail(it) } && (toInput.isBlank() || isEmail(cleanAddr(toInput)))
    // Odabir privitaka (jedan ili više); dozvola čitanja ostaje dok se mail ne pošalje.
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { u ->
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            var name = "file"; var size = 0L
            ctx.contentResolver.query(u, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                    c.getColumnIndex(android.provider.OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
                }
            }
            val mime = ctx.contentResolver.getType(u) ?: "application/octet-stream"
            val human = when { size >= 1_048_576 -> String.format(java.util.Locale.ROOT, "%.1f MB", size / 1_048_576.0); size >= 1024 -> "${size / 1024} KB"; else -> "$size B" }
            if (atts.none { it.local == u.toString() }) atts += com.egredzija.wemail.data.Attachment(name, com.egredzija.wemail.data.AttKind.FILE, human, mime = mime, local = u.toString())
        }
    }

    // Početni sadržaj: tekst (prazan red za pisanje) i potpis računa na dnu; skica se otvara kakva je spremljena.
    val initialHtml = remember {
        val base = args.html.ifEmpty { textToHtml(args.body) }
        val sig = state.accounts.find { it.id == from }?.signature.orEmpty()
        if (args.draftId == null && sig.isNotBlank()) (if (base.isBlank()) "<div><br></div>" else base) + sigBlock(sig) else base
    }
    // Promjena računa „Od”: zamijeni potpis.
    var lastFrom by remember { mutableStateOf(from) }
    androidx.compose.runtime.LaunchedEffect(from) {
        if (from != lastFrom) { editor.setSignature(state.accounts.find { it.id == from }?.signature.orEmpty()); lastFrom = from }
    }
    // Zaglavlje (Od, Za, Tema) se skloni dok pišeš; traka za uređivanje ostaje na vrhu.
    var headerShown by remember { mutableStateOf(true) }
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    androidx.compose.runtime.LaunchedEffect(imeOpen) { if (!imeOpen) headerShown = true }
    var preview by remember { mutableStateOf<Pair<com.egredzija.wemail.data.Attachment, java.io.File>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var askExit by remember { mutableStateOf(false) }
    // Nema adrese: kursor u polje Za; inače u tekst maila. Tipkovnica se otvara odmah.
    val toFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val focusTo = remember { chips.isEmpty() }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (focusTo) { kotlinx.coroutines.delay(250); runCatching { toFocus.requestFocus() } } }
    androidx.activity.compose.BackHandler(enabled = true) { if (preview != null) preview = null else askExit = true }
    // Spremanje skice u Arhivu; stara skica (ako je mail otvoren iz nje) se zamijeni.
    fun saveDraft() {
        editor.html { html ->
            val plain = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT).toString().replace("\uFFFC", "").trim()
            args.draftId?.let { store.dropConv(it) }
            store.saveDraft(acc.id, to, if (replyConv != null) "Re: " + replyConv.subject.removePrefix("Re: ") else subject.trim(), plain, html, atts.toList(), replyConv?.id)
            android.widget.Toast.makeText(ctx, t("Skica je spremljena u Arhivu"), android.widget.Toast.LENGTH_SHORT).show()
            back()
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(wm.view).imePadding()) {
        HeaderBar(if (replyConv != null) t("Odgovor") else t("Novi mail"),
            start = {
                IconBtn(Icons.Filled.Close, t("Odustani")) { askExit = true }
                // Strelica gore: skloni Od/Za/Tema; strelica dolje: vrati ih.
                IconBtn(if (headerShown) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    if (headerShown) t("Sakrij adrese") else t("Prikaži adrese")) { headerShown = !headerShown }
            },
            end = {
                Box(Modifier.padding(end = 4.dp).height(36.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (canSend) wm.accentFill else mix(wm.header, wm.fg, 0.12f))
                    .clickable(enabled = canSend) {
                        editor.html { html ->
                            val plain = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT).toString().replace("\uFFFC", "").trim()
                            val cleanHtml = if (plain.isEmpty() && html.replace(Regex("<[^>]+>"), "").isBlank()) "" else html
                            args.draftId?.let { store.dropConv(it) }
                            if (replyConv != null) store.reply(replyConv.id, plain, cleanHtml, atts.toList(), toList)?.let { mid ->
                                Outbox.send(store, ctx, Outbox.Item(replyConv.id, mid, acc.id, acc.name, to.trim(), replyConv.subject, plain, newConv = false))
                            }
                            else store.newConversation(acc.id, to.trim(), subject.trim(), plain, cleanHtml, atts.toList())?.let { (cid, mid) ->
                                Outbox.send(store, ctx, Outbox.Item(cid, mid, acc.id, acc.name, to.trim(), subject.trim().ifBlank { t("(bez teme)") }, plain, newConv = true))
                            }
                            back()
                        }
                    }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(t("Pošalji"), color = if (canSend) Color.White else wm.dim, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            })
        androidx.compose.animation.AnimatedVisibility(headerShown, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().clickable(enabled = replyConv == null) { pickFrom = !pickFrom }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Od"), color = wm.dim, fontSize = 14.sp, modifier = Modifier.width(52.dp))
                SolidBadge(acc.name, Color(acc.color), 22.dp)
                Spacer(Modifier.width(8.dp))
                Text("${acc.name} · ${acc.email}", color = wm.fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = wm.dim)
            }
            if (pickFrom) state.accounts.forEach { a ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { from = a.id; pickFrom = false }.padding(start = 52.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    SolidBadge(a.name, Color(a.color), 22.dp); Spacer(Modifier.width(8.dp))
                    Text("${a.name} · ${a.email}", color = wm.fg, fontSize = 14.sp)
                }
            }
            Divider()
            RecipientField(t("Za"), chips, toInput, { toInput = it }, people, focus = toFocus)
            Divider()
            // U odgovoru tema ostaje tema razgovora (da mail ostane u istom razgovoru).
            if (replyConv != null) Text((if (replyConv.subject.startsWith("Re:", true)) "" else "Re: ") + replyConv.subject, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.padding(vertical = 14.dp))
            else Field(t("Tema"), subject, { subject = it }, bold = true)
            Divider()
        }
        }
        // Povlačenje trake prema dolje vraća zaglavlje, prema gore ga sklanja.
        Box(Modifier.pointerInput(Unit) {
            var acc = 0f
            detectVerticalDragGestures(onDragStart = { acc = 0f }) { ch, dy ->
                acc += dy
                if (acc > 30f) { headerShown = true; acc = 0f } else if (acc < -30f) { headerShown = false; acc = 0f }
                ch.consume()
            }
        }) { EditorToolbar(editor) { picker.launch(arrayOf("*/*")) } }
        // Privici koji idu s mailom
        if (atts.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            atts.forEach { a ->
                // Dodir na privitak: pregled prije slanja.
                Row(Modifier.clip(RoundedCornerShape(16.dp)).background(mix(wm.view, wm.fg, 0.08f))
                    .clickable(onClickLabel = t("Pregledaj {0}", a.name)) {
                        scope.launch {
                            runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { localCopy(ctx, a) } }
                                .onSuccess { f ->
                                    if (viewKind(a) != null) preview = a to f
                                    else runCatching {
                                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse(a.local), a.mime.ifEmpty { "*/*" })
                                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                        }
                    }
                    .padding(start = 10.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AttachFile, null, tint = wm.dim, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${a.name} · ${a.size}", color = wm.fg, fontSize = 13.sp, maxLines = 1, modifier = Modifier.widthIn(max = 220.dp),
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    IconBtn(Icons.Filled.Close, t("Ukloni privitak {0}", a.name)) { atts.remove(a) }
                }
            }
        }
        RichEditor(editor, initialHtml, t("Napiši poruku…"), Modifier.weight(1f).fillMaxWidth(), autoFocus = !focusTo,
            onTyped = { if (imeOpen) headerShown = false })
        if (!imeOpen) Text(t("5 sekundi nakon slanja mail možeš poništiti."), color = wm.dim, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().background(wm.header).padding(14.dp))
    }
    preview?.let { (a, f) -> FileViewer(a, f) { preview = null } }
    // Mali prozor s tipkama.
    if (askExit) androidx.compose.ui.window.Dialog(onDismissRequest = { askExit = false }) {
        Column(Modifier.width(280.dp).clip(RoundedCornerShape(20.dp)).background(wm.card).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("Zatvoriti mail?"), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(t("Skicu možeš dovršiti kasnije iz Arhive."), color = wm.dim, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            PillButton(t("Spremi u arhivu"), modifier = Modifier.fillMaxWidth()) { askExit = false; saveDraft() }
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(wm.errorBg)
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { askExit = false; back() }, contentAlignment = Alignment.Center) {
                Text(t("Izađi"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            PillButton(t("Nastavi pisati"), primary = false, modifier = Modifier.fillMaxWidth()) { askExit = false }
        }
    }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, bold: Boolean = false) {
    val wm = LocalWm.current
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = wm.dim, fontSize = 14.sp, modifier = Modifier.width(52.dp))
        BasicTextField(value, onChange, singleLine = true,
            textStyle = TextStyle(color = wm.fg, fontSize = 15.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            cursorBrush = SolidColor(wm.accentText), modifier = Modifier.weight(1f))
    }
}
