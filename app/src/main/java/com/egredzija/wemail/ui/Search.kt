package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.Conversation
import java.text.Normalizer

/** Usporedba bez razlike velikih/malih slova i dijakritika (č, ć, š, ž, đ). */
private fun fold(s: String): String =
    Normalizer.normalize(s.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

private data class Hit(val conv: Conversation, val where: String, val snippet: String)

/**
 * Mali prozor za pretragu ispod gornjeg panela.
 * Traži po pošiljatelju, temi i tekstu, uz filtre za račun, nepročitane, priloge i vrijeme.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchWindow(
    conversations: List<Conversation>, accounts: List<Account>, startAccount: String?,
    onOpen: (Conversation) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier
) {
    val wm = LocalWm.current
    var query by rememberSaveable { mutableStateOf("") }
    var field by rememberSaveable { mutableStateOf("all") }        // all | from | subject | body
    var account by rememberSaveable { mutableStateOf(startAccount) }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    var withAtt by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf("any") }       // any | today | week | month
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val q = fold(query.trim())
    val now = System.currentTimeMillis()
    val minTime = when (period) {
        "today" -> java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        "week" -> now - 7L * 86_400_000
        "month" -> now - 30L * 86_400_000
        else -> 0L
    }
    val filtersOn = account != null || unreadOnly || withAtt || period != "any"
    val hits: List<Hit> = if (q.isEmpty() && !filtersOn) emptyList() else conversations.asSequence()
        .filter { it.folder != "trash" }
        .filter { account == null || it.accountId == account }
        .filter { !unreadOnly || it.unread }
        .filter { !withAtt || it.messages.any { m -> m.attachments.isNotEmpty() } }
        .filter { it.last.time >= minTime }
        .mapNotNull { c ->
            if (q.isEmpty()) return@mapNotNull Hit(c, "", c.last.body)
            val fromHit = c.messages.firstOrNull { m -> fold(m.from.name + " " + m.from.email).contains(q) }
            val subjHit = fold(c.subject).contains(q)
            val bodyHit = c.messages.lastOrNull { m -> fold(m.body).contains(q) }
            when {
                (field == "all" || field == "from") && fromHit != null -> Hit(c, t("Pošiljatelj"), fromHit.body)
                (field == "all" || field == "subject") && subjHit -> Hit(c, t("Tema"), c.last.body)
                (field == "all" || field == "body") && bodyHit != null -> {
                    val i = fold(bodyHit.body).indexOf(q)
                    val start = (i - 30).coerceAtLeast(0)
                    Hit(c, t("Tekst"), (if (start > 0) "…" else "") + bodyHit.body.substring(start))
                }
                else -> null
            }
        }.toList()

    val maxH = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
    Column(
        modifier.padding(horizontal = 8.dp).fillMaxWidth().heightIn(max = maxH).clip(RoundedCornerShape(16.dp)).background(wm.popover)
            .border(1.dp, wm.border, RoundedCornerShape(16.dp))
    ) {
        // Polje za upis
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, tint = wm.dim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(t("Traži mailove…"), color = wm.dim, fontSize = 16.sp)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 16.sp),
                    cursorBrush = SolidColor(wm.accentText), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus))
            }
            if (query.isNotEmpty()) IconBtn(Icons.Filled.Close, t("Obriši upit")) { query = "" }
            Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClose).padding(horizontal = 10.dp, vertical = 10.dp)) {
                Text(t("Zatvori"), color = wm.accentText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        Divider()

        // Filtri
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Segmented(listOf("all" to t("Sve"), "from" to t("Pošiljatelj"), "subject" to t("Tema"), "body" to t("Tekst")), field) { field = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(t("Svi računi"), account == null) { account = null }
                accounts.forEach { a -> Chip(a.name, account == a.id, dot = Color(a.color)) { account = if (account == a.id) null else a.id } }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(t("Nepročitani"), unreadOnly) { unreadOnly = !unreadOnly }
                Chip(t("S prilozima"), withAtt) { withAtt = !withAtt }
                listOf("any" to t("Bilo kad"), "today" to t("Danas"), "week" to t("7 dana"), "month" to t("30 dana")).forEach { (k, l) ->
                    Chip(l, period == k) { period = k }
                }
            }
        }
        Divider()

        // Rezultati
        if (q.isEmpty() && !filtersOn) {
            Text(t("Upiši ime, temu ili riječ iz maila. Velika i mala slova te kvačice (č, ć, š, ž, đ) nisu bitni."),
                color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        } else {
            Text(if (hits.isEmpty()) t("Nema rezultata") else if (hits.size % 10 == 1 && hits.size % 100 != 11 && !(com.egredzija.wemail.i18n.I18n.lang == "en" && hits.size != 1)) t("{0} rezultat", hits.size) else t("{0} rezultata", hits.size),
                color = wm.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp))
            LazyColumn(Modifier.fillMaxWidth()) {
                items(hits, key = { it.conv.id }) { h ->
                    val c = h.conv
                    val acc = accounts.find { it.id == c.accountId }
                    val sender = c.messages.lastOrNull { !it.mine }?.from ?: c.last.from
                    Row(Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
                        Avatar(sender.name, Color(sender.color), 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(highlight(sender.name, q, wm.accentText), color = wm.fg, fontSize = 14.sp,
                                    fontWeight = if (c.unread) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f))
                                if (c.messages.any { it.attachments.isNotEmpty() }) Icon(Icons.Outlined.AttachFile, t("Ima priloge"), tint = wm.dim, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(timeLabel(c.last.time), color = wm.dim, fontSize = 11.sp)
                            }
                            Text(highlight(c.subject, q, wm.accentText), color = wm.fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(highlight(h.snippet, q, wm.accentText), color = wm.dim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (acc != null) MiniTag(acc.name, Color(acc.color))
                                if (h.where.isNotEmpty()) MiniTag(t("Pronađeno: {0}", h.where), wm.dim)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Označi pronađeni dio teksta bojom isticanja. */
private fun highlight(text: String, q: String, color: Color) = buildAnnotatedString {
    if (q.isEmpty()) { append(text); return@buildAnnotatedString }
    val f = fold(text)
    var i = 0
    while (i < text.length) {
        val j = f.indexOf(q, i)
        if (j < 0 || j + q.length > text.length) { append(text.substring(i)); break }
        append(text.substring(i, j))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(text.substring(j, j + q.length)) }
        i = j + q.length
    }
}

@Composable
private fun Chip(label: String, on: Boolean, dot: Color? = null, onClick: () -> Unit) {
    val wm = LocalWm.current
    val bg = if (on) wm.soft(wm.accent, wm.card) else mix(wm.card, wm.fg, 0.07f)
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(bg)
            .then(if (on) Modifier.border(1.dp, wm.text(wm.accent, wm.card), RoundedCornerShape(16.dp)) else Modifier)
            .clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dot != null) { Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(dot)); Spacer(Modifier.width(6.dp)) }
        Text(label, color = if (on) wm.text(wm.accent, bg) else wm.fg, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun MiniTag(text: String, color: Color) {
    val wm = LocalWm.current
    val bg = wm.soft(color, wm.card)
    Box(Modifier.height(18.dp).clip(RoundedCornerShape(9.dp)).background(bg).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
        Text(text, color = wm.text(color, bg), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
