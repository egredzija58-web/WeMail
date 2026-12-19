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
import androidx.compose.foundation.lazy.itemsIndexed
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.shape.CircleShape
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
    store: com.egredzija.wemail.data.Store, conversations: List<Conversation>, accounts: List<Account>, startAccount: String?,
    onOpen: (Conversation) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier
) {
    val wm = LocalWm.current
    // Stanje pretrage živi izvan ekrana, pa ostaje i kad se otvori mail i vrati natrag.
    val S = SearchState
    if (S.account == SearchState.UNSET) S.account = startAccount
    var query by S::query
    var field by S::field
    var by by S::by
    var account by S::account
    var unreadOnly by S::unreadOnly
    var withAtt by S::withAtt
    var period by S::period
    val keyboard = LocalSoftwareKeyboardController.current
    var optionsOpen by S::optionsOpen
    var scope by S::scope
    var serverIds by S::serverIds
    var searching by S::searching
    var serverError by S::serverError
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = androidx.compose.runtime.rememberCoroutineScope()
    fun runSearch() {
        keyboard?.hide()
        if (scope == "phone" || (query.isBlank() && !(unreadOnly || withAtt || period != "any"))) return
        searching = true; serverError = false
        cs.launch {
            val days = when (period) { "today" -> 1; "week" -> 7; "month" -> 30; else -> 0 }
            val ids = account?.let { listOf(it) } ?: accounts.map { it.id }
            runCatching { com.egredzija.wemail.mail.MailSync.searchServer(ctx.applicationContext, store, ids, query.trim(), field, unreadOnly, withAtt, days, by == "addr") }
                .onSuccess { serverIds = serverIds + it }.onFailure { serverError = true }
            searching = false
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val q = fold(query.trim())
    val now = System.currentTimeMillis()
    val minTime = when (period) {
        "today" -> java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        "week" -> now - 7L * 86_400_000
        "month" -> now - 30L * 86_400_000
        else -> 0L
    }
    val filtersOn = field != "all" || account != null || unreadOnly || withAtt || period != "any"
    val hits: List<Hit> = if (q.isEmpty() && !filtersOn) emptyList() else conversations.asSequence()
        .filter { it.folder != "trash" }
        // Gdje tražiti: sve, primljeni, poslani ili spam.
        .filter { c -> when (field) {
            "inbox" -> c.folder == "inbox" || (c.folder == "archive" && c.messages.any { !it.mine })
            "sent" -> c.folder == "sent" || c.messages.any { it.mine }
            "spam" -> c.folder == "spam"
            else -> true
        } }
        .filter { scope != "server" || it.id in serverIds }
        .filter { account == null || it.accountId == account }
        .filter { !unreadOnly || it.unread }
        .filter { !withAtt || it.messages.any { m -> m.attachments.isNotEmpty() } }
        .filter { it.last.time >= minTime }
        .mapNotNull { c ->
            if (q.isEmpty()) return@mapNotNull Hit(c, "", c.last.body)
            val fromHit = c.messages.firstOrNull { m -> !m.mine && fold(if (by == "addr") m.from.email else m.from.name + " " + m.from.email).contains(q) }
            // Primatelji, da se nađu i moji poslani mailovi.
            val toHit = c.messages.firstOrNull { m -> m.to.any { fold(it).contains(q) } }
            if (by == "addr") return@mapNotNull when {
                fromHit != null -> Hit(c, t("Pošiljatelj"), fromHit.body)
                toHit != null -> Hit(c, t("Primatelj"), toHit.body)
                else -> null
            }
            val subjHit = fold(c.subject).contains(q)
            val bodyHit = c.messages.lastOrNull { m -> fold(m.body).contains(q) }
            when {
                fromHit != null -> Hit(c, t("Pošiljatelj"), fromHit.body)
                toHit != null -> Hit(c, t("Primatelj"), toHit.body)
                subjHit -> Hit(c, t("Tema"), c.last.body)
                bodyHit != null -> {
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
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus))
            }
            if (query.isNotEmpty()) IconBtn(EraserIcon, t("Obriši upit")) { query = "" }
            // Gumb za traženje je uvijek vidljiv.
            Box(Modifier.padding(horizontal = 4.dp).size(40.dp).clip(CircleShape).background(wm.accentFill).clickable(onClickLabel = t("Traži")) { runSearch() },
                contentAlignment = Alignment.Center) {
                if (searching) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Search, t("Traži"), tint = Color.White, modifier = Modifier.size(20.dp))
            }
            IconBtn(Icons.Filled.Close, t("Zatvori"), onClick = onClose)
        }
        Divider()

        // Opcije (zadano sklopljene)
        Row(Modifier.fillMaxWidth().clickable { optionsOpen = !optionsOpen }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Opcije"), color = wm.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            val summary = listOfNotNull(
                when (scope) { "phone" -> t("Na telefonu"); "server" -> t("Na poslužitelju"); else -> t("Telefon i poslužitelj") },
                accounts.find { it.id == account }?.name,
                if (by == "addr") t("Adrese") else null,
                if (unreadOnly) t("Nepročitani") else null, if (withAtt) t("S prilozima") else null,
                when (period) { "today" -> t("Danas"); "week" -> t("7 dana"); "month" -> t("30 dana"); else -> null }
            ).joinToString(" · ")
            Text(summary, color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(if (optionsOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = wm.dim)
        }
        if (optionsOpen) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Gdje tražiti"), color = wm.dim, fontSize = 12.sp)
            Segmented(listOf("phone" to t("Telefon"), "server" to t("Poslužitelj"), "both" to t("Oboje")), scope) { scope = it }
            Text(t("Mape"), color = wm.dim, fontSize = 12.sp)
            Segmented(listOf("all" to t("Sve"), "inbox" to t("Primljeni"), "sent" to t("Poslani"), "spam" to t("Spam")), field) { field = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(t("Svi računi"), account == null) { account = null }
                accounts.forEach { a -> Chip(a.name, account == a.id, dot = Color(a.color)) { account = if (account == a.id) null else a.id } }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("today" to t("Danas"), "week" to t("7 dana"), "month" to t("30 dana"), "any" to t("Bilo kad")).forEach { (k, l) ->
                    Chip(l, period == k) { period = k }
                }
            }
            // Adrese: traži samo po e-mail adresama pošiljatelja i primatelja. Pojmovi (zadano): posvuda.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(t("Adrese"), by == "addr") { by = "addr" }
                Chip(t("Pojmovi"), by == "terms") { by = "terms" }
                Chip(t("Nepročitani"), unreadOnly) { unreadOnly = !unreadOnly }
                Chip(t("S prilozima"), withAtt) { withAtt = !withAtt }
            }
        }
        Divider()

        if (serverError) Text(t("Pretraga na poslužitelju nije uspjela."), color = wm.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
        // Rezultati
        if (q.isEmpty() && !filtersOn) {
            Text(t("Upiši ime, temu ili riječ iz maila. Velika i mala slova te kvačice (č, ć, š, ž, đ) nisu bitni."),
                color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        } else {
            Text(if (hits.isEmpty()) t("Nema rezultata") else if (hits.size % 10 == 1 && hits.size % 100 != 11 && !(com.egredzija.wemail.i18n.I18n.lang == "en" && hits.size != 1)) t("{0} rezultat", hits.size) else t("{0} rezultata", hits.size),
                color = wm.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp))
            LazyColumn(Modifier.fillMaxWidth()) {
                itemsIndexed(hits, key = { _, h -> h.conv.id }) { i, h ->
                    // Linija između rezultata radi lakšeg snalaženja.
                    if (i > 0) Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(1.dp).background(wm.border))
                    val c = h.conv
                    val acc = accounts.find { it.id == c.accountId }
                    val sender = c.messages.lastOrNull { !it.mine }?.from ?: c.last.from
                    // Već pregledani rezultat dobije svjetliji ton.
                    val seen = c.id in S.viewed
                    Row(Modifier.fillMaxWidth().background(if (seen) mix(wm.popover, wm.fg, 0.08f) else Color.Transparent)
                        .clickable { S.viewed = S.viewed + c.id; onOpen(c) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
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
                            Text(highlight(cleanPreview(h.snippet), q, wm.accentText), color = wm.dim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (acc != null) MiniTag(acc.name, Color(acc.color))
                                if (h.where.isNotEmpty()) MiniTag(t("Pronađeno: {0}", h.where), wm.dim)
                                if (c.id in serverIds) MiniTag(t("Poslužitelj"), wm.accentText)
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

/** Pretraga (upit, filtri, rezultati s poslužitelja, pregledani) – ostaje dok se prozor pretrage ne zatvori. */
object SearchState {
    const val UNSET = "\u0000"
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var field by mutableStateOf("all")
    /** terms (zadano, traži posvuda) | addr (samo e-mail adrese). */
    var by by mutableStateOf("terms")
    var account by mutableStateOf<String?>(UNSET)
    var unreadOnly by mutableStateOf(false)
    var withAtt by mutableStateOf(false)
    var period by mutableStateOf("any")
    var optionsOpen by mutableStateOf(false)
    var scope by mutableStateOf("both")
    var serverIds by mutableStateOf<Set<String>>(emptySet())
    var searching by mutableStateOf(false)
    var serverError by mutableStateOf(false)
    var viewed by mutableStateOf<Set<String>>(emptySet())

    /** Zatvaranje pretrage briše upit i oznake pregledanih. */
    fun close() {
        open = false; query = ""; account = UNSET; serverIds = emptySet(); viewed = emptySet(); serverError = false; optionsOpen = false
    }
}

/** Ikona gumice za brisanje upisanog pojma. */
val EraserIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("Eraser", 24.dp, 24.dp, 24f, 24f).apply {
        // Tijelo gumice (nakošeno) s trakom, i linija ispod.
        addPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString(
            "M16.24,3.56L21.19,8.5C21.97,9.29 21.97,10.55 21.19,11.34L12,20.53C10.44,22.09 7.91,22.09 6.34,20.53L2.81,17C2.03,16.21 2.03,14.95 2.81,14.16L13.41,3.56C14.2,2.78 15.46,2.78 16.24,3.56M4.22,15.58L7.76,19.11C8.54,19.9 9.8,19.9 10.59,19.11L14.12,15.58L9.17,10.63L4.22,15.58Z"
        ).toNodes(), fill = androidx.compose.ui.graphics.SolidColor(Color.Black))
    }.build()
}
