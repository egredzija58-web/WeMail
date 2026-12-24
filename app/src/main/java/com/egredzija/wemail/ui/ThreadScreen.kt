package com.egredzija.wemail.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.outlined.ReplyAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.SwapVert
import com.egredzija.wemail.i18n.t
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.AttKind
import com.egredzija.wemail.data.Attachment
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Message
import com.egredzija.wemail.data.Person
import com.egredzija.wemail.data.Store
import kotlinx.coroutines.delay

@Composable
fun ThreadScreen(store: Store, convId: String, back: () -> Unit, push: (Screen) -> Unit) {
    val wm = LocalWm.current
    val state by store.state.collectAsState()
    val conv = state.conversations.find { it.id == convId }
    if (conv == null) { LaunchedEffect(Unit) { back() }; return }
    val acc = state.accounts.find { it.id == conv.accountId }
    var chat by remember { mutableStateOf(state.settings.threadView != "full") }
    var askFor by remember { mutableStateOf<Person?>(null) }
    var single by remember { mutableStateOf<Int?>(null) }
    // Odakle se skočilo preko citata, da Natrag vrati na mail na kojem si bio.
    val jumps = remember { androidx.compose.runtime.mutableStateListOf<Int>() }
    fun openSingle(i: Int) = LayerFx.go(true) { jumps.clear(); single = i }
    fun jumpTo(target: Int) = LayerFx.go(true) { single?.let { jumps.add(it) }; single = target }
    fun closeSingle() = LayerFx.go(false) { single = jumps.removeLastOrNull() }
    var viewer by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var realView by remember { mutableStateOf<Pair<Attachment, java.io.File>?>(null) }
    var fileLoading by remember { mutableStateOf(false) }
    val viewScope = rememberCoroutineScope()
    val ctx = LocalContext.current
    // Pravi privitak (Gmail) se preuzme i otvori u vanjskoj aplikaciji; ugrađeni preglednik je za sada samo za stare primjere.
    fun openAtt(mi: Int, ai: Int) {
        val a = conv.messages.getOrNull(mi)?.attachments?.getOrNull(ai) ?: return
        val real = a.local.isNotEmpty() || a.remoteId.isNotEmpty()
        when {
            !real -> viewer = mi to ai
            // Slike, PDF, tekst i video otvaraju se u aplikaciji.
            viewKind(a) != null -> {
                fileLoading = true
                viewScope.launch {
                    val f = runCatching {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            if (a.local.isNotEmpty()) localCopy(ctx, a) else com.egredzija.wemail.mail.MailSync.attachmentFile(ctx, store, conv.accountId, a)
                        }
                    }
                    fileLoading = false
                    f.onSuccess { realView = a to it }.onFailure { Toast.makeText(ctx, t("Preuzimanje nije uspjelo: {0}", it.message), Toast.LENGTH_LONG).show() }
                }
            }
            a.local.isNotEmpty() -> runCatching {
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse(a.local), a.mime.ifEmpty { "*/*" })
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> com.egredzija.wemail.mail.MailSync.openAttachment(ctx, store, conv.accountId, a)
        }
    }
    var menu by remember { mutableStateOf(false) }
    var orderMenu by remember { mutableStateOf(false) }
    val newestFirst = state.settings.newestFirst
    // Odgovor se uvijek piše na ekranu za pisanje (privici, uređivanje teksta).
    fun replyTo(emails: List<String>) = push(Screen.Compose(conv.accountId, emails.joinToString(", "), "Re: " + conv.subject, replyConv = conv.id))
    fun replyAll() {
        val me = acc?.email?.lowercase()
        val lastIn = conv.messages.lastOrNull { !it.mine }
        val list = (listOfNotNull(lastIn?.from?.email) + conv.messages.flatMap { m -> m.to + (if (!m.mine) listOf(m.from.email) else emptyList()) })
            .map { it.trim() }.filter { it.contains("@") && it.lowercase() != me }.distinctBy { it.lowercase() }
        replyTo(list)
    }
    // Natrag (tipka ili gesta s ruba) zatvara korak po korak: prilog, pitanje, cijeli mail, pa tek onda razgovor.
    androidx.activity.compose.BackHandler(enabled = orderMenu || menu || realView != null || viewer != null || askFor != null || single != null) {
        when {
            realView != null -> realView = null
            orderMenu -> orderMenu = false
            menu -> menu = false
            viewer != null -> viewer = null
            askFor != null -> askFor = null
            else -> closeSingle()
        }
    }

    Box(Modifier.fillMaxSize().background(wm.view)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            HeaderBar(conv.subject, t("{0} poruka · {1}", conv.messages.size, acc?.name ?: ""),
                start = { IconBtn(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag"), onClick = back) },
                end = {
                    IconBtn(Icons.Outlined.SwapVert, t("Redoslijed mailova")) { orderMenu = true }
                    IconBtn(Icons.Outlined.Menu, t("Izbornik razgovora")) { menu = true }
                })
            // Poruke = stranica 0, Cijeli mailovi = stranica 1; povlačenje lijevo-desno mijenja prikaz.
            val pager = rememberPagerState(initialPage = if (chat) 0 else 1) { 2 }
            val pagerScope = rememberCoroutineScope()
            LaunchedEffect(pager.targetPage) { chat = pager.targetPage == 0 }
            Box(Modifier.fillMaxWidth().background(wm.bg).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)) {
                Segmented(listOf("chat" to t("Poruke"), "full" to t("Cijeli mailovi")), if (chat) "chat" else "full") { v ->
                    pagerScope.launch { pager.animateScrollToPage(if (v == "chat") 0 else 1) }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1, key = { it }) { page ->
            val isChat = page == 0
            LazyColumn(
                Modifier.fillMaxSize().background(if (isChat) (if (wm.dark) wm.view else mix(wm.view, wm.fg, 0.03f)) else wm.bg),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "who") { Participants(conv, acc?.email) { p -> askFor = p } }
                // Najnoviji gore (zadano) ili dolje; indeks i ostaje indeks u razgovoru.
                val order: List<Int> = conv.messages.indices.let { if (newestFirst) it.reversed().toList() else it.toList() }
                items(order, key = { conv.messages[it].id }) { i ->
                    val m = conv.messages[i]
                    val retry = { Outbox.retry(store, ctx, conv.id, m.id) }
                    if (isChat) Bubble(m, onName = { if (!m.mine) askFor = m.from }, onOpen = { if (m.status == "failed") retry() else openSingle(i) }, onAtt = { a -> openAtt(i, a) })
                    else FullCard(m, onName = { if (!m.mine) askFor = m.from }, onOpen = { if (m.status == "failed") retry() else openSingle(i) }, onAtt = { a -> openAtt(i, a) },
                        onQuote = quotedIndex(conv, i)?.let { t -> { openSingle(t) } })
                }
                if (isChat) item(key = "hint") {
                    Text(t("Dodirni ime za odgovor samo toj osobi · povuci lijevo za cijele mailove"), color = wm.dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            }
            Row(Modifier.fillMaxWidth().background(wm.header).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(mix(wm.header, wm.fg, 0.08f))
                    .clickable(onClickLabel = t("Odgovori svima")) { replyAll() }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.ReplyAll, null, tint = wm.dim, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(t("Odgovori svima…"), color = wm.dim, fontSize = 15.sp)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(44.dp).clip(CircleShape).background(wm.accentFill).clickable(onClickLabel = t("Odgovori svima")) { replyAll() },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Edit, t("Odgovori svima"), tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        single?.let { idx -> conv.messages.getOrNull(idx)?.let { m ->
            androidx.compose.runtime.key(idx) {
            SingleMail(conv, m, idx, web = state.settings.mailWeb, onToggleWeb = { store.settings { it.copy(mailWeb = !it.mailWeb) } }, loadInline = { a -> com.egredzija.wemail.mail.MailSync.attachmentFile(ctx, store, conv.accountId, a) }, onBack = { closeSingle() }, onQuote = quotedIndex(conv, idx)?.let { t -> { jumpTo(t) } }, onMenu = { menu = true }, onName = { if (!m.mine) askFor = m.from }, onAtt = { a -> openAtt(idx, a) },
                onReply = { if (m.mine) replyAll() else replyTo(listOf(m.from.email)) },
                onForward = { push(Screen.Compose(conv.accountId, "", "Fwd: " + conv.subject, m.body)) })
            }
        } }

        realView?.let { (a, f) -> FileViewer(a, f) { realView = null } }
        if (fileLoading) Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(color = Color.White)
        }
        viewer?.let { (mi, ai) -> conv.messages.getOrNull(mi)?.let { m ->
            AttachmentViewer(m, ai, onIndex = { viewer = mi to it }, onClose = { viewer = null })
        } }

        if (menu) {
            val shownMsg = single?.let { conv.messages.getOrNull(it) } ?: conv.last
            WmSheet(onDismiss = { menu = false }) { close ->
            ConvMenu(conv, store,
                title = if (single != null) t("Mail {0} od {1} · {2}", single!! + 1, conv.messages.size, conv.subject) else conv.subject,
                onClose = { close {} },
                onResult = { r ->
                    close {
                    when (r) {
                        is MenuResult.Deleted -> store.deleteConv(conv.id) // zaslon se sam zatvori kad razgovora nema
                        MenuResult.Handled -> {}
                        is MenuResult.Moved, is MenuResult.Blocked, MenuResult.Unread -> {
                            val msg = when (r) {
                                is MenuResult.Moved -> t("Premješteno: {0}", FOLDERS.find { it.first == r.folder }?.second ?: r.folder)
                                is MenuResult.Blocked -> t("Blokiran: {0}", r.person.name)
                                else -> t("Označeno kao nepročitano")
                            }
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                            back()
                        }
                    }
                    }
                },
                extra = {
                    if (!shownMsg.mine) MenuItem(Icons.AutoMirrored.Outlined.Reply, t("Odgovori: {0}", shownMsg.from.name), wm.fg) {
                        close { replyTo(listOf(shownMsg.from.email)) }
                    }
                    MenuItem(Icons.AutoMirrored.Outlined.Forward, t("Proslijedi"), wm.fg) {
                        close { push(Screen.Compose(conv.accountId, "", "Fwd: " + conv.subject, shownMsg.body)) }
                    }
                    MenuItem(Icons.Outlined.ContentCopy, t("Kopiraj tekst maila"), wm.fg) {
                        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText(conv.subject, shownMsg.body))
                        close { if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, t("Tekst je kopiran"), Toast.LENGTH_SHORT).show() }
                    }
                })
            }
        }

        if (orderMenu) WmSheet(onDismiss = { orderMenu = false }) { close ->
            Text(t("Redoslijed mailova u razgovoru"), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(12.dp))
            Text(t("Vrijedi za sve razgovore."), color = wm.dim, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
            MenuItem(Icons.Outlined.ArrowUpward, t("Najnoviji gore") + if (newestFirst) " ✓" else "", if (newestFirst) wm.accentText else wm.fg) {
                store.settings { it.copy(newestFirst = true) }; close {}
            }
            MenuItem(Icons.Outlined.ArrowDownward, t("Najnoviji dolje") + if (!newestFirst) " ✓" else "", if (!newestFirst) wm.accentText else wm.fg) {
                store.settings { it.copy(newestFirst = false) }; close {}
            }
        }

        askFor?.let { p ->
            WmSheet(onDismiss = { askFor = null }) { close ->
                Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Avatar(p.name, Color(p.color), 48.dp)
                    Text(t("Odgovoriti samo: {0}?", p.name), color = wm.fg, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text(t("Otvara se novi razgovor samo s ovom osobom. Ostali sudionici ga neće vidjeti."), color = wm.dim, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    PillButton(t("Novi razgovor samo s ovom osobom"), modifier = Modifier.fillMaxWidth()) {
                        close { push(Screen.Compose(conv.accountId, p.email, conv.subject)) }
                    }
                    PillButton(t("Odgovori svima u razgovoru"), primary = false, modifier = Modifier.fillMaxWidth()) { close { replyAll() } }
                    Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).clickable { close {} }, contentAlignment = Alignment.Center) {
                        Text(t("Odustani"), color = wm.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AttRow(a: Attachment, bg: Color, onClick: () -> Unit) {
    val wm = LocalWm.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg).clickable(onClickLabel = t("Otvori {0}", a.name), onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color(badgeColor(a.kind))), contentAlignment = Alignment.Center) {
            Text(if (a.remoteId.isNotEmpty() || a.local.isNotEmpty()) a.name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "DAT" } else a.kind.ext, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(a.name, color = wm.fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(metaOf(a), color = wm.dim, fontSize = 11.sp)
        }
    }
}

private fun badgeColor(k: AttKind) = when (k) {
    AttKind.IMAGE, AttKind.PNG -> 0xFF9141AC; AttKind.VIDEO -> 0xFFC01C28; AttKind.PDF -> 0xFFE01B24
    AttKind.DOC -> 0xFF1C71D8; AttKind.SHEET -> 0xFF26A269; AttKind.ZIP -> 0xFF77767B; AttKind.FILE -> 0xFF6F8396
}

private fun metaOf(a: Attachment) = if (a.remoteId.isNotEmpty() || a.local.isNotEmpty()) "${a.name.substringAfterLast('.', t("datoteka")).uppercase()} · ${a.size}" else when (a.kind) {
    AttKind.PDF -> t("PDF · {0} str. · {1}", a.pages.size, a.size)
    AttKind.VIDEO -> t("Video · {0} · {1}", a.duration, a.size)
    else -> "${a.kind.ext} · ${a.size}"
}

/** Ugrađena slika (referencirana iz HTML-a kao cid:). Gmail web stavlja Content-ID i na obične privitke. */
internal fun Message.isInline(a: Attachment): Boolean =
    a.cid.isNotEmpty() && html.contains("cid:" + a.cid, ignoreCase = true)

private fun isMedia(a: Attachment) = a.remoteId.isEmpty() && a.local.isEmpty() && a.kind == AttKind.IMAGE || a.kind == AttKind.PNG || a.kind == AttKind.VIDEO

/** Lažna slika: nebo i planine, ili skica stranice za PNG. */
@Composable
fun FakePicture(a: Attachment, modifier: Modifier) {
    Canvas(modifier.background(Color(a.c1))) {
        val w = size.width; val h = size.height
        if (a.kind == AttKind.PNG || a.kind == AttKind.VIDEO) {
            drawRect(Color.White.copy(alpha = 0.9f), size = androidx.compose.ui.geometry.Size(w, h * 0.13f))
            drawRect(Color(a.c2), topLeft = Offset(w * 0.06f, h * 0.24f), size = androidx.compose.ui.geometry.Size(w * 0.5f, h * 0.1f))
            drawRect(Color.White, topLeft = Offset(w * 0.06f, h * 0.4f), size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.06f))
            drawRect(Color(a.c2).copy(alpha = 0.85f), topLeft = Offset(w * 0.62f, h * 0.22f), size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.36f))
            for (i in 0..2) drawRect(Color.White, topLeft = Offset(w * (0.06f + i * 0.31f), h * 0.66f), size = androidx.compose.ui.geometry.Size(w * 0.26f, h * 0.26f))
        } else {
            drawCircle(Color(0xFFFFF3C4), radius = h * 0.11f, center = Offset(w * 0.76f, h * 0.26f))
            drawPath(Path().apply { moveTo(0f, h); lineTo(0f, h * 0.64f); lineTo(w * 0.25f, h * 0.35f); lineTo(w * 0.44f, h * 0.58f)
                lineTo(w * 0.62f, h * 0.29f); lineTo(w, h * 0.7f); lineTo(w, h); close() }, Color(a.c2))
            drawPath(Path().apply { moveTo(0f, h); lineTo(0f, h * 0.8f); lineTo(w * 0.31f, h * 0.64f); lineTo(w * 0.6f, h * 0.82f)
                lineTo(w * 0.81f, h * 0.67f); lineTo(w, h * 0.82f); lineTo(w, h); close() }, mix(Color(a.c2), Color.Black, 0.45f))
        }
    }
}

@Composable
private fun MediaGrid(m: Message, cols: Int, onAtt: (Int) -> Unit) {
    val items = m.attachments.withIndex().filter { isMedia(it.value) && !m.isInline(it.value) }
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { (i, a) ->
                    Box(Modifier.weight(1f).height(92.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = t("Otvori {0}", a.name)) { onAtt(i) }) {
                        FakePicture(a, Modifier.fillMaxSize())
                        if (a.kind == AttKind.VIDEO) {
                            Box(Modifier.align(Alignment.Center).size(36.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.PlayArrow, null, tint = Color.White)
                            }
                            Text(a.duration, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xA6000000)).padding(horizontal = 6.dp))
                        }
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Bubble(m: Message, onName: () -> Unit, onOpen: () -> Unit, onAtt: (Int) -> Unit) {
    val wm = LocalWm.current
    val threadBg = if (wm.dark) wm.view else mix(wm.view, wm.fg, 0.03f)
    val bubble = if (m.mine) wm.soft(wm.accent, threadBg) else if (wm.dark) mix(wm.view, Color.White, 0.1f) else Color.White
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
        // Oznaka iznad: Primljeno (narančasto, iznad kruga) ili Poslano (zeleno, iznad desnog kuta).
        Text(if (m.mine) t("Poslano") else t("Primljeno"), color = if (m.mine) wm.success else wm.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp))
        if (!m.mine) Row(Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = t("Odgovori samo osobi {0}", m.from.name), onClick = onName).padding(top = 3.dp, bottom = 5.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Avatar(m.from.name, Color(m.from.color), 30.dp)
            Spacer(Modifier.width(8.dp))
            Text(m.from.name, color = wm.text(Color(m.from.color), threadBg), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.widthIn(max = 300.dp).padding(start = if (m.mine) 0.dp else 20.dp, top = if (m.mine) 3.dp else 0.dp), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
            val shape = RoundedCornerShape(18.dp, 18.dp, if (m.mine) 6.dp else 18.dp, if (m.mine) 18.dp else 6.dp)
            val failed = m.mine && m.status == "failed"
            Column(Modifier.graphicsLayer { alpha = if (m.mine && m.status == "sending") 0.7f else 1f }.clip(shape)
                .background(if (failed) mix(threadBg, wm.error, 0.18f) else bubble)
                .then(if (failed) Modifier.border(1.5.dp, wm.error, shape) else Modifier)
                .clickable(onClickLabel = if (failed) t("Pošalji ponovno") else t("Otvori cijeli mail"), onClick = onOpen)) {
                LinkText(m.body.replace("\uFFFC", "").replace(Regex("\n{3,}"), "\n\n").trim(), color = wm.fg, fontSize = 15.sp, lineHeight = 21.sp,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 6.dp))
                Box(Modifier.padding(horizontal = 6.dp)) { MediaGrid(m, 2, onAtt) }
                m.attachments.withIndex().filter { !isMedia(it.value) && !m.isInline(it.value) }.forEach { (i, a) ->
                    Box(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) { AttRow(a, mix(bubble, wm.fg, 0.07f)) { onAtt(i) } }
                }
                Text(timeLabel(m.time), color = wm.dim, fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.End).padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 7.dp))
            }
            if (m.mine && m.status != "sent") SendStatus(m, Modifier.padding(top = 4.dp, end = 4.dp))
        }
    }
}

@Composable
private fun FullCard(m: Message, onName: () -> Unit, onOpen: () -> Unit, onAtt: (Int) -> Unit, onQuote: (() -> Unit)?) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(wm.card).border(1.dp, wm.border, RoundedCornerShape(12.dp))
        .clickable(onClickLabel = t("Otvori cijeli mail"), onClick = onOpen)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onName).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (m.mine) t("Poslano") else t("Primljeno"), color = if (m.mine) wm.success else wm.accentText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Avatar(m.from.name, Color(m.from.color), 36.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(if (m.mine) t("Ja") else m.from.name, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(m.from.email + " → " + m.to.joinToString(", "), color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(timeLabel(m.time), color = wm.dim, fontSize = 12.sp)
        }
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LinkText(m.body.replace("\uFFFC", "").replace(Regex("\n{3,}"), "\n\n").trim(), color = wm.fg, fontSize = 14.sp, lineHeight = 21.sp)
            if (m.mine && m.status != "sent") SendStatus(m)
            if (m.quote.isNotBlank()) Quote(m, onQuote)
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MediaGrid(m, 3, onAtt)
            m.attachments.withIndex().filter { !isMedia(it.value) && !m.isInline(it.value) }.forEach { (i, a) -> AttRow(a, mix(wm.card, wm.fg, 0.05f)) { onAtt(i) } }
        }
    }
}

@Composable
private fun Quote(m: Message, onClick: (() -> Unit)?) {
    val wm = LocalWm.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(mix(wm.card, wm.fg, 0.05f))
        .then(if (onClick != null) Modifier.clickable(onClickLabel = t("Otvori mail koji je citiran"), onClick = onClick) else Modifier)
        .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t("{0} je napisao/la:", m.quoteFrom), color = wm.dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(m.quote, color = wm.dim, fontSize = 13.sp, lineHeight = 19.sp)
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.size(20.dp))
        }
    }
}

/** Koji raniji mail u razgovoru je citiran u mailu [idx] (zadnji raniji s istim tekstom i pošiljateljem). */
private fun quotedIndex(conv: Conversation, idx: Int): Int? {
    val m = conv.messages.getOrNull(idx) ?: return null
    if (m.quote.isBlank()) return null
    val q = m.quote.trim().removeSuffix("…").trim()
    val earlier = (idx - 1 downTo 0)
    return earlier.firstOrNull { i -> val p = conv.messages[i]; p.from.name == m.quoteFrom && p.body.trim().startsWith(q.take(60)) }
        ?: earlier.firstOrNull { i -> conv.messages[i].body.trim().startsWith(q.take(60)) }
        ?: earlier.firstOrNull { i -> conv.messages[i].from.name == m.quoteFrom }
}

@Composable
private fun SingleMail(conv: Conversation, m: Message, idx: Int, web: Boolean, onToggleWeb: () -> Unit, loadInline: (Attachment) -> java.io.File?, onBack: () -> Unit, onQuote: (() -> Unit)?, onMenu: () -> Unit, onName: () -> Unit, onAtt: (Int) -> Unit, onReply: () -> Unit, onForward: () -> Unit) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxSize().background(wm.view).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
        HeaderBar(conv.subject, t("Mail {0} od {1}", idx + 1, conv.messages.size), start = { IconBtn(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag na razgovor"), onClick = onBack) },
            end = { IconBtn(Icons.Outlined.Menu, t("Izbornik maila"), onClick = onMenu) })
        if (web && m.html.isNotBlank()) {
            // Cijeli mail kao HTML (slike, tablice, gumbi); zaglavlje i privici ostaju izvan njega.
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth().clickable(onClick = onName).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(m.from.name, Color(m.from.color), 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(if (m.mine) t("Ja") else m.from.name, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(m.from.email + " · " + clockLabel(m.time), color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                HtmlView(m.html, m.attachments.filter { m.isInline(it) }, loadInline, Modifier.weight(1f).fillMaxWidth())
                val files = m.attachments.withIndex().filter { !m.isInline(it.value) }
                if (files.isNotEmpty()) Column(Modifier.fillMaxWidth().heightIn(max = 170.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    files.forEach { (i, a) -> AttRow(a, wm.card) { onAtt(i) } }
                }
            }
        } else
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onName).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(m.from.name, Color(m.from.color), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(if (m.mine) t("Ja") else m.from.name, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(m.from.email, color = wm.dim, fontSize = 12.sp)
                    Text("→ " + m.to.joinToString(", ") + " · " + clockLabel(m.time), color = wm.dim, fontSize = 12.sp)
                }
            }
            LinkText(m.body.replace("\uFFFC", "").replace(Regex("\n{3,}"), "\n\n").trim(), color = wm.fg, fontSize = 15.sp, lineHeight = 24.sp)
            if (m.signature.isNotBlank()) Text(m.signature, color = wm.dim, fontSize = 14.sp, lineHeight = 21.sp)
            if (m.quote.isNotBlank()) Quote(m, onQuote)
            MediaGrid(m, 2, onAtt)
            m.attachments.withIndex().filter { !isMedia(it.value) && !m.isInline(it.value) }.forEach { (i, a) -> AttRow(a, wm.card) { onAtt(i) } }
        }
        Row(Modifier.fillMaxWidth().background(wm.header).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(t("Odgovori"), modifier = Modifier.weight(1f), onClick = onReply)
            // Okrugli gumb: web prikaz (kao u pregledniku) ↔ samo tekst.
            val ctx = LocalContext.current
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (web && m.html.isNotBlank()) wm.accentFill else mix(wm.header, wm.fg, 0.1f))
                .clickable(onClickLabel = if (web) t("Prikaži kao tekst") else t("Prikaži kao web stranicu")) {
                    if (m.html.isBlank()) Toast.makeText(ctx, t("Ovaj mail je samo tekst; web prikaz nije dostupan."), Toast.LENGTH_SHORT).show()
                    else onToggleWeb()
                }, contentAlignment = Alignment.Center) {
                Icon(if (web && m.html.isNotBlank()) Icons.Outlined.Language else Icons.AutoMirrored.Outlined.Notes, null,
                    tint = if (web && m.html.isNotBlank()) Color.White else wm.fg, modifier = Modifier.size(22.dp))
            }
            PillButton(t("Proslijedi"), primary = false, modifier = Modifier.weight(1f), onClick = onForward)
        }
    }
}

@Composable
private fun AttachmentViewer(m: Message, index: Int, onIndex: (Int) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val a = m.attachments.getOrNull(index) ?: return
    var playing by remember(index) { mutableStateOf(false) }
    var pos by remember(index) { mutableFloatStateOf(0f) }
    val durS = a.duration.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }.coerceAtLeast(1)
    LaunchedEffect(playing, index) {
        while (playing && pos < durS) { delay(250); pos += 0.25f }
        if (pos >= durS) playing = false
    }
    val bg = if (a.kind == AttKind.PDF) Color(0xFF3D3846) else Color.Black
    Column(Modifier.fillMaxSize().background(bg).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
        Row(Modifier.fillMaxWidth().background(Color(0x59000000)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.from.name + " · " + metaOf(a), color = Color(0xFFC0BFBC), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${index + 1} / ${m.attachments.size}", color = Color(0xFFDEDDDA), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x24FFFFFF)).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (a.kind) {
                AttKind.IMAGE, AttKind.PNG -> FakePicture(a, Modifier.fillMaxWidth().aspectRatio(160f / 110f))
                AttKind.VIDEO -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(160f / 110f).clickable { playing = !playing }) {
                        FakePicture(a, Modifier.fillMaxSize())
                        if (!playing) Box(Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.PlayArrow, t("Pusti"), tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x24FFFFFF)).clickable { if (pos >= durS) pos = 0f; playing = !playing }, contentAlignment = Alignment.Center) {
                            Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) t("Pauziraj") else t("Pusti"), tint = Color.White)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("%d:%02d".format(pos.toInt() / 60, pos.toInt() % 60), color = Color(0xFFDEDDDA), fontSize = 12.sp)
                        Spacer(Modifier.width(10.dp))
                        // Vremenska crta: dodir ili klizanje premotava video
                        val accent = LocalWm.current.accent
                        BoxWithConstraints(
                            Modifier.weight(1f).height(36.dp)
                                .pointerInput(index) {
                                    detectTapGestures { o -> pos = (o.x / size.width).coerceIn(0f, 1f) * durS }
                                }
                                .pointerInput(index) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        pos = (change.position.x / size.width).coerceIn(0f, 1f) * durS
                                    }
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val frac = (pos / durS).coerceIn(0f, 1f)
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x38FFFFFF))) {
                                Box(Modifier.fillMaxWidth(frac).height(6.dp).background(accent))
                            }
                            Box(Modifier.offset(x = maxWidth * frac - 9.dp).size(18.dp).clip(CircleShape).background(Color.White))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(a.duration, color = Color(0xFFDEDDDA), fontSize = 12.sp)
                    }
                }
                AttKind.PDF -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    a.pages.ifEmpty { listOf(t("Dokument")) }.forEachIndexed { i, title ->
                        Column(Modifier.fillMaxWidth().aspectRatio(210f / 297f).clip(RoundedCornerShape(4.dp)).background(Color.White).padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(title, color = Color(0xFF241F31), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            listOf(0.96f, 0.88f, 0.92f, 0.7f, 0.94f, 0.84f, 0.6f, 0.9f).forEach { w ->
                                Box(Modifier.fillMaxWidth(w).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFDEDDDA)))
                            }
                            Spacer(Modifier.weight(1f))
                            Text("${i + 1} / ${a.pages.size.coerceAtLeast(1)}", color = Color(0xFF77767B), fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                        }
                    }
                }
                else -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)).background(Color(badgeColor(a.kind))), contentAlignment = Alignment.Center) {
                        Text(a.kind.ext, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    }
                    Text(a.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        when (a.kind) {
                            AttKind.SHEET -> t("Tablice se otvaraju u aplikaciji za tablice, npr. LibreOffice ili Google tablice.")
                            AttKind.DOC -> t("Dokumenti se otvaraju u aplikaciji za tekst, npr. LibreOffice ili Google dokumenti.")
                            else -> t("Arhivu WeMail ne raspakirava. Možeš je otvoriti u upravitelju datoteka.")
                        }, color = Color(0xFFC0BFBC), fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    PillButton(if (a.kind == AttKind.ZIP) t("Otvori u upravitelju datoteka") else t("Otvori u drugoj aplikaciji"), modifier = Modifier.fillMaxWidth()) {
                        Toast.makeText(ctx, t("Testna verzija: lažna datoteka se ne može otvoriti"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0x59000000)).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val toast = { Toast.makeText(ctx, t("Testna verzija: nema prave datoteke"), Toast.LENGTH_SHORT).show() }
            ViewerBtn(Icons.AutoMirrored.Filled.KeyboardArrowLeft, t("Prethodni prilog"), enabled = index > 0) { onIndex(index - 1) }
            ViewerBtn(Icons.Outlined.Share, t("Podijeli")) { toast() }
            Box(Modifier.size(60.dp).clip(CircleShape).background(Color.White).clickable(onClickLabel = t("Zatvori pregled"), onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, t("Zatvori pregled"), tint = Color.Black)
            }
            ViewerBtn(Icons.Outlined.Download, t("Spremi na uređaj")) { toast() }
            ViewerBtn(Icons.AutoMirrored.Filled.KeyboardArrowRight, t("Sljedeći prilog"), enabled = index < m.attachments.size - 1) { onIndex(index + 1) }
        }
    }
}

@Composable
private fun ViewerBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (enabled) Color.White else Color(0x59FFFFFF))
    }
}

/** Stanje mog maila: Šalje se… / ✓ Poslano / Nije poslano. */
@Composable
private fun SendStatus(m: Message, modifier: Modifier = Modifier) {
    val wm = LocalWm.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        when (m.status) {
            "sending" -> {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(11.dp), color = wm.accentText, strokeWidth = 1.8.dp)
                Spacer(Modifier.width(5.dp))
                Text(t("Šalje se…"), color = wm.dim, fontSize = 12.sp)
            }
            "failed" -> {
                Icon(Icons.Filled.PriorityHigh, null, tint = wm.error, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("Nije poslano · dodirni za ponovno"), color = wm.error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            else -> {
                Icon(Icons.Filled.Check, null, tint = wm.success, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("Poslano"), color = wm.success, fontSize = 12.sp)
            }
        }
    }
}


/** „Sudionici ▾”: na dodir se spusti popis svih sudionika razgovora. Dodir na osobu nudi odgovor samo njoj. */
@Composable
private fun Participants(conv: Conversation, myEmail: String?, onPerson: (com.egredzija.wemail.data.Person) -> Unit) {
    val wm = LocalWm.current
    var open by remember { mutableStateOf(false) }
    val people = remember(conv.messages) {
        val senders = conv.messages.map { it.from }
        val rcpt = conv.messages.flatMap { it.to }.map { e -> senders.find { it.email.equals(e, true) } ?: com.egredzija.wemail.data.Person("", e, 0xFF77767B) }
        (senders + rcpt).distinctBy { it.email.lowercase() }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.clip(RoundedCornerShape(16.dp)).clickable { open = !open }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Sudionici") + " · ${people.size}", color = wm.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = wm.dim, modifier = Modifier.size(20.dp))
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Column(Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(wm.card).border(1.dp, wm.border, RoundedCornerShape(14.dp)).padding(vertical = 4.dp)) {
                people.forEach { p ->
                    val me = myEmail != null && p.email.equals(myEmail, true)
                    Row(Modifier.fillMaxWidth().clickable(enabled = !me) { open = false; onPerson(p) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.name.ifBlank { p.email }, Color(p.color), 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (me) t("Ja") else p.name.ifBlank { p.email }, color = wm.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.name.isNotBlank() || me) Text(p.email, color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
