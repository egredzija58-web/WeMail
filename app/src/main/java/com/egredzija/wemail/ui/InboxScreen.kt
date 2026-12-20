package com.egredzija.wemail.ui

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.zIndex
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LibraryAddCheck
import com.egredzija.wemail.i18n.t
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val FOLDERS: List<Triple<String, String, ImageVector>> get() = listOf(
    Triple("inbox", t("Pristigla pošta"), Icons.Outlined.Inbox),
    Triple("sent", t("Poslano"), Icons.Outlined.Send),
    Triple("outbox", t("Izlazna pošta"), Icons.Outlined.Outbox),
    Triple("archive", t("Arhiva"), Icons.Outlined.Archive),
    Triple("spam", t("Neželjena pošta"), Icons.Outlined.Report)
)

val SHADES: List<Pair<Long?, String>> get() = listOf(
    null to t("Bez sjenčanja"), 0xFFC88800 to t("Žuta"), 0xFFE95420 to t("Narančasta"), 0xFFE62D42 to t("Crvena"),
    0xFF3A944A to t("Zelena"), 0xFF2190A4 to t("Tirkizna"), 0xFF3584E4 to t("Plava"), 0xFF9141AC to t("Ljubičasta")
)

private const val PULL_GO = 40f
private const val TAB_ACTIVE_H = 42
private const val TAB_PAD_BOTTOM = 8

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InboxScreen(store: Store, sync: SyncController, push: (Screen) -> Unit) {
    val wm = LocalWm.current
    val state by store.state.collectAsState()
    val accounts = state.accounts
    val look = state.settings.list
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Kartica i otvorena mapa žive izvan ekrana, pa ostaju kad se vratiš iz razgovora.
    var tab by InboxListMemory.tab
    if (tab != null && accounts.none { it.id == tab }) tab = null
    var folder by InboxListMemory.folder
    var drawer by remember { mutableStateOf(false) }
    var searchOpen by SearchState::open
    var sortOpen by remember { mutableStateOf(false) }
    // Zelena traka napretka sinkronizacije na gornjem odjeljku.
    val syncFill = remember { androidx.compose.animation.core.Animatable(0f) }
    val syncFlash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(sync.running, sync.done.size) {
        if (sync.running) {
            val target = ((sync.done.size + 0.6f) / sync.total.coerceAtLeast(1)).coerceAtMost(0.95f)
            syncFill.animateTo(maxOf(target, syncFill.value), androidx.compose.animation.core.tween(700))
        } else if (syncFill.value > 0f) {
            syncFill.animateTo(1f, androidx.compose.animation.core.tween(250))
            repeat(2) {
                syncFlash.animateTo(1f, androidx.compose.animation.core.tween(160))
                syncFlash.animateTo(0f, androidx.compose.animation.core.tween(220))
            }
            syncFill.snapTo(0f)
        }
    }
    var menuFor by remember { mutableStateOf<String?>(null) }
    // Označavanje više mailova
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var bulkMenu by remember { mutableStateOf(false) }
    fun toggleSel(id: String) { if (id in selected) selected.remove(id) else selected.add(id) }
    fun endSelect() { selected.clear(); selecting = false; bulkMenu = false }
    // Skica se otvara izravno u pisanju.
    fun openConv(c: Conversation) {
        if (c.draft) {
            val m = c.last
            push(Screen.Compose(c.accountId, m.to.joinToString(", "), c.subject, m.body, replyConv = c.draftFor.ifEmpty { null }, draftId = c.id, html = m.html))
        } else { store.markRead(c.id); push(Screen.Thread(c.id)) }
    }
    var swipeOpen by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<Undo?>(null) }
    val accById = accounts.associateBy { it.id }

    LaunchedEffect(undo) { if (undo != null) { delay(4000); undo = null } }
    androidx.activity.compose.BackHandler(enabled = searchOpen || drawer || menuFor != null || swipeOpen != null || folder != null || selecting) {
        when {
            searchOpen -> SearchState.close()
            menuFor != null -> menuFor = null
            bulkMenu -> bulkMenu = false
            selecting -> endSelect()
            drawer -> drawer = false
            swipeOpen != null -> swipeOpen = null
            else -> folder = null
        }
    }

    // Što se prikazuje
    val inTab = state.conversations.filter { tab == null || it.accountId == tab }
    // Obavijesti i newsletteri: u glavnoj listi skupljeni u jedan red, a otvaraju se kao zasebna mapa.
    val grouping = state.settings.groupBulk
    val bulkList = if (grouping) inTab.filter { it.folder == "inbox" && com.egredzija.wemail.data.Rules.isBulk(it) } else emptyList()
    val bulkIds = bulkList.map { it.id }.toSet()
    val shown = when (val f = folder?.second) {
        "bulk" -> bulkList
        null, "inbox" -> inTab.filter { it.folder == "inbox" && (folder == null || it.accountId == folder!!.first) && (folder != null || it.id !in bulkIds || it.pinned) }
        "sent" -> inTab.filter { c -> c.messages.any { it.mine && it.status == "sent" } && (it_acc(c, folder)) }
        "outbox" -> inTab.filter { c -> c.messages.any { it.status == "failed" } && it_acc(c, folder) }
        else -> inTab.filter { it.folder == f && it_acc(it, folder) }
    }
    val pinned = shown.filter { it.pinned }
    val rest = shown.filter { !it.pinned }
    val unreadOf = { id: String? -> state.conversations.count { it.unread && it.folder == "inbox" && (id == null || it.accountId == id) } }

    // Naslov
    val tabAcc = tab?.let { accById[it] }
    var title = tabAcc?.name ?: t("Svi mailovi")
    var subtitle = if (tabAcc == null) t("{0} · {1} nepročitano", if (accounts.size == 1) t("{0} račun", accounts.size) else t("{0} računa", accounts.size), unreadOf(null))
        else t("{0} · {1} nepročitano", tabAcc.email, unreadOf(tabAcc.id))
    if (folder?.second == "bulk") { title = t("Obavijesti i newsletteri"); subtitle = t("{0} razgovora · {1} nepročitano", bulkList.size, bulkList.count { it.unread }) }
    else folder?.let { (a, f) -> if (f != "inbox") { title = t("Folder: {0}", FOLDERS.find { it.first == f }?.second ?: f.removePrefix("c:")); subtitle = accById[a]?.email ?: "" } }
    var subColor: Color? = null
    if (selecting) { title = t("Označeno: {0}", selected.size); subtitle = t("Dodirni mailove za označavanje") }

    // Povuci i drži 2 s
    var pull by remember { mutableFloatStateOf(0f) }
    var hold by remember { mutableFloatStateOf(0f) }
    val pullPx = with(density) { PULL_GO.dp.toPx() }
    val pullDp = with(density) { pull.toDp() }
    val holding = !sync.running && pullDp.value >= PULL_GO
    when {
        sync.running -> { subtitle = t("Sinkroniziram ") + (sync.scopeId?.let { accById[it]?.name } ?: t("sve račune")) + "…"; subColor = wm.accentText }
        holding -> { subtitle = t("Drži još malo za sinkronizaciju…"); subColor = wm.accentText }
        pull > 4f -> subtitle = t("Povuci niže i drži")
        sync.syncedLabel != null -> subtitle = t("{0} · sinkronizirano upravo sada", sync.syncedLabel)
    }
    LaunchedEffect(holding) {
        if (holding) {
            val t0 = System.currentTimeMillis()
            while (true) {
                val p = (System.currentTimeMillis() - t0) / 600f  // krug se puni za 0,6 s
                if (p >= 1f) { hold = 0f; sync.start(tab, SyncMode.PULL); break }
                hold = p
                delay(40)
            }
        } else hold = 0f
    }
    LaunchedEffect(sync.running) { pull = 0f } // sinkronizaciju prikazuje prozor kao u gWorku
    val conn = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull > 0f && available.y < 0f && !sync.running) {
                    val used = maxOf(available.y, -pull)
                    pull += used
                    return Offset(0f, used)
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput && !sync.running && accounts.isNotEmpty()) {
                    pull = (pull + available.y * 0.85f).coerceAtMost(pullPx * 1.8f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!sync.running) pull = 0f
                return Velocity.Zero
            }
        }
    }

    // Stanje liste živi izvan ekrana pa se pozicija čuva kad se vratiš iz maila.
    val listState = InboxListMemory.state
    var fabHidden by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) fabHidden = true else { delay(450); fabHidden = false }
    }

    Box(Modifier.fillMaxSize().background(wm.view)) {
        Column(Modifier.fillMaxSize()) {
            HeaderBar(title, subtitle, subColor,
                start = {
                    val angle by animateFloatAsState(if (sync.running && sync.mode == SyncMode.BUTTON) 360f else 0f, label = "s")
                    IconBtn(Icons.Outlined.Refresh, t("Sinkroniziraj sve račune"), modifier = Modifier.rotate(angle)) { sync.start(null, SyncMode.BUTTON) }
                    IconBtn(Icons.AutoMirrored.Outlined.Sort, t("Sortiranje")) { sortOpen = true }
                },
                end = {
                    IconBtn(Icons.Outlined.Search, t("Pretraži mailove")) { searchOpen = true }
                    // Kockica s kvačicom: označavanje više mailova; tada postaje izbornik radnji za označene.
                    if (selecting) IconBtn(Icons.Outlined.Menu, t("Radnje za označene")) { bulkMenu = true }
                    else IconBtn(Icons.Outlined.LibraryAddCheck, t("Označi više mailova")) { swipeOpen = null; selecting = true }
                }
            )

            if (accounts.isEmpty()) {
                EmptyAccounts { push(Screen.AddAccount) }
                return@Column
            }

            // Račun kojem je Google opozvao ili istekao pristup.
            accounts.filter { it.needsAuth }.forEach { a ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(mix(wm.view, wm.error, 0.16f)).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(t("{0}: Google traži ponovnu prijavu", a.name), color = wm.fg, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    ReauthButton(store, a.id, t("Prijavi se"))
                }
            }

            // Okvir liste + kartice na dnu, s obrubom u boji odabranog računa
            val tabs = listOf<Account?>(null) + accounts
            val activeIdx = tabs.indexOfFirst { it?.id == tab }.coerceAtLeast(0)
            val selColor = tabAcc?.let { wm.text(Color(it.color)) }
            val trayBg = wm.bg
            val lastIdx = tabs.size - 1
            // Više od 4 kartice: kartice fiksne širine koje se vodoravno pomiču.
            val scrollTabs = tabs.size > 4
            val tabScroll = rememberScrollState()
            val density = androidx.compose.ui.platform.LocalDensity.current
            val tabWpx = with(density) { TAB_W.dp.toPx() }; val tabGapPx = with(density) { 2.dp.toPx() }
            LaunchedEffect(activeIdx, scrollTabs) {
                if (scrollTabs) {
                    val x = (activeIdx * (tabWpx + tabGapPx)).toInt()
                    val viewW = tabScroll.viewportSize
                    if (x < tabScroll.value) tabScroll.animateScrollTo(x)
                    else if (viewW > 0 && x + tabWpx > tabScroll.value + viewW) tabScroll.animateScrollTo((x + tabWpx - viewW).toInt())
                }
            }
            val atFirstEdge = activeIdx == 0 && (!scrollTabs || tabScroll.value == 0)
            val atLastEdge = activeIdx == lastIdx && (!scrollTabs || tabScroll.value >= tabScroll.maxValue)
            Column(
                Modifier.weight(1f).fillMaxWidth().background(trayBg).drawWithContent {
                    drawContent()
                    if (selColor != null) {
                        val pad = 8.dp.toPx(); val gap = 2.dp.toPx(); val r = 14.dp.toPx(); val tr = 10.dp.toPx(); val sw = 1.5.dp.toPx()
                        val L = pad + sw / 2; val R = size.width - pad - sw / 2; val T = 6.dp.toPx() + sw / 2
                        val B = size.height - (TAB_ACTIVE_H + TAB_PAD_BOTTOM).dp.toPx()
                        val tb = B + TAB_ACTIVE_H.dp.toPx() - sw / 2
                        val n = tabs.size
                        val tw = if (scrollTabs) tabWpx else (size.width - 2 * pad - gap * (n - 1)) / n
                        val xs = pad + activeIdx * (tw + gap) - (if (scrollTabs) tabScroll.value.toFloat() else 0f)
                        val x0 = xs.coerceIn(L, R); val x1 = (xs + tw).coerceIn(L, R)
                        val first = if (scrollTabs) xs <= L + 1f else activeIdx == 0
                        val last = if (scrollTabs) xs + tw >= R - 1f else activeIdx == n - 1
                        val p = Path().apply {
                            moveTo(L, T + r); quadraticTo(L, T, L + r, T); lineTo(R - r, T); quadraticTo(R, T, R, T + r)
                            if (last) lineTo(R, tb - tr) else { lineTo(R, B - r); quadraticTo(R, B, R - r, B); lineTo(x1, B); lineTo(x1, tb - tr) }
                            quadraticTo(x1, tb, x1 - tr, tb); lineTo(x0 + tr, tb); quadraticTo(x0, tb, x0, tb - tr)
                            if (first) lineTo(L, T + r) else { lineTo(x0, B); lineTo(L + r, B); quadraticTo(L, B, L, B - r); lineTo(L, T + r) }
                            close()
                        }
                        drawPath(p, selColor, style = Stroke(width = sw, cap = StrokeCap.Round))
                    }
                }
            ) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp)) {
                    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp,
                        bottomStart = if (atFirstEdge) 0.dp else 14.dp, bottomEnd = if (atLastEdge) 0.dp else 14.dp)).background(wm.view)) {
                        // Odjeljci na vrhu liste: Inbox, Prikvačeno, Obavijesti; svaki se može sakriti (podigne se iza trake).
                        val mainView = folder == null
                        val st = state.settings
                        // Uskličnik: u sakrivenom odjeljku je od sakrivanja stiglo nešto novo.
                        fun newSince(list: List<Conversation>, at: Long) = list.any { c -> c.messages.any { !it.mine && it.time > at } }
                        val inboxRest = shown.filter { !it.pinned }
                        if (mainView) SectionBar(st.showInbox, st.showPinned, st.showBulk, pinned.isNotEmpty(), bulkList.isNotEmpty(),
                            alertInbox = !st.showInbox && newSince(inboxRest, st.inboxHiddenAt),
                            alertPinned = !st.showPinned && newSince(pinned, st.pinnedHiddenAt),
                            alertBulk = !st.showBulk && newSince(bulkList, st.bulkHiddenAt),
                            onInbox = { store.settings { it.copy(showInbox = !it.showInbox, inboxHiddenAt = System.currentTimeMillis()) } },
                            onPinned = { store.settings { it.copy(showPinned = !it.showPinned, pinnedHiddenAt = System.currentTimeMillis()) } },
                            onBulk = { store.settings { it.copy(showBulk = !it.showBulk, bulkHiddenAt = System.currentTimeMillis()) } })
                        AnimatedVisibility(!mainView || st.showPinned, enter = expandVertically(expandFrom = Alignment.Top) + slideInVertically { -it },
                            exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically { -it }) {
                        Column {
                        if (pinned.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gapDp(look.gap))) {
                                Row(Modifier.padding(start = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.PushPin, null, tint = wm.dim, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(t("Prikvačeno"), color = wm.dim, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                pinned.forEach { c ->
                                    MailRow(c, accById[c.accountId], tab == null, look, swipeOpen == c.id, selecting = selecting, selected = c.id in selected,
                                        onSwipe = { open -> swipeOpen = if (open) c.id else null },
                                        onOpen = { if (selecting) toggleSel(c.id) else if (swipeOpen != null) swipeOpen = null else openConv(c) },
                                        onLong = { if (selecting) toggleSel(c.id) else { swipeOpen = null; menuFor = c.id } },
                                        onDelete = { undo = deleteUndo(store, c.id); swipeOpen = null },
                                        onUnpin = { store.updateConv(c.id) { it.copy(pinned = false) } },
                                        onUnmute = { store.updateConv(c.id) { it.copy(muted = false) } })
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                            Divider()
                        }
                        }
                        }
                        AnimatedVisibility(folder == null && bulkList.isNotEmpty() && st.showBulk, enter = expandVertically(expandFrom = Alignment.Top) + slideInVertically { -it },
                            exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically { -it }) {
                            Column {
                                BulkGroupRow(bulkList) { folder = "" to "bulk" }
                                Divider()
                            }
                        }
                        // Donji rub vidljivog dijela liste: zaobljeni kutovi uvučenog bloka pročitanih (5 dp od ruba).
                        val listClip = remember(density) {
                            androidx.compose.foundation.shape.GenericShape { sz, _ ->
                                val r = with(density) { 12.dp.toPx() }; val ins = with(density) { 5.dp.toPx() }
                                val w = sz.width; val h = sz.height
                                moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - r); lineTo(w - ins, h - r)
                                arcTo(androidx.compose.ui.geometry.Rect(w - ins - 2 * r, h - 2 * r, w - ins, h), 0f, 90f, false)
                                lineTo(ins + r, h)
                                arcTo(androidx.compose.ui.geometry.Rect(ins, h - 2 * r, ins + 2 * r, h), 90f, 90f, false)
                                lineTo(0f, h - r); close()
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 10.dp).clip(listClip)) {
                            androidx.compose.animation.AnimatedVisibility(!mainView || st.showInbox, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().nestedScroll(conn).offset { IntOffset(0, (pull * 0.6f).roundToInt()) },
                                verticalArrangement = Arrangement.spacedBy(gapDp(look.gap))
                            ) {
                                val sorted = sortConvs(rest, state.settings.sort, accounts)
                                val newOnes = sorted.filter { it.unread }
                                val readOnes = sorted.filter { !it.unread }
                                val sections = listOf("new" to newOnes, "read" to readOnes).filter { it.second.isNotEmpty() }
                                if (rest.isEmpty()) item {
                                    Text(
                                        if (folder?.second == "outbox") t("Nema neposlanih mailova. Mail koji ne uspije otići čeka ovdje dok ga ne pošalješ ponovno.")
                                        else if (folder != null && folder?.second !in listOf("inbox", "sent")) t("Mapa je prazna. Razgovor premjestiš ovamo dugim pritiskom na njega → Premjesti u mapu.")
                                        else t("Nema mailova. Povuci listu prema dolje i drži ili dodirni sinkronizaciju gore lijevo."),
                                        color = wm.dim, fontSize = 14.sp, modifier = Modifier.padding(24.dp)
                                    )
                                }
                                val topKey = sections.firstOrNull()?.first
                                sections.forEach { (key, list) ->
                                    stickyHeader(key = "head_$key") {
                                        val isNew = key == "new"
                                        val fillTint = Color(0xFF2EC27E)
                                        val tint = if (isNew) Color(0xFF2EC27E) else Color(0xFFE95420)
                                        val segBg = mix(wm.view, tint, if (wm.dark) 0.13f else 0.09f)
                                        Box(Modifier.fillMaxWidth().background(segBg).drawWithContent {
                                            // Napredak sinkronizacije: zelena ispuna slijeva, na kraju dva bljeska.
                                            if (key == topKey && (syncFill.value > 0f || syncFlash.value > 0f)) {
                                                drawRect(fillTint.copy(alpha = (if (wm.dark) 0.30f else 0.22f) + 0.35f * syncFlash.value),
                                                    size = androidx.compose.ui.geometry.Size(size.width * syncFill.value, size.height))
                                            }
                                            drawContent()
                                            val h = 1.dp.toPx()
                                            drawRect(wm.border, topLeft = Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h))
                                        }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                            Text(if (key == "new") t("Nepročitani · {0}", list.size) else t("Pročitani · {0}", list.size),
                                                color = fit(tint, mix(segBg, tint, 0.16f), wm.fg), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(mix(segBg, tint, 0.16f)).padding(horizontal = 12.dp, vertical = 3.dp))
                                            // U mapi: strelica natrag lijevo u traci.
                                            if (folder != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(30.dp).clip(CircleShape)
                                                .background(mix(segBg, tint, 0.16f)).clickable(onClickLabel = t("Natrag")) { folder = null }, contentAlignment = Alignment.Center) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag"), tint = fit(tint, mix(segBg, tint, 0.16f), wm.fg), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    itemsIndexed(list, key = { _, it -> it.id }) { i, c ->
                                        MailRow(c, accById[c.accountId], tab == null, look, swipeOpen == c.id, faded = key == "read",
                                            roundTop = false, roundBottom = key == "read" && i == list.lastIndex,
                                            selecting = selecting, selected = c.id in selected,
                                            onSwipe = { open -> swipeOpen = if (open) c.id else null },
                                            onOpen = { if (selecting) toggleSel(c.id) else if (swipeOpen != null) swipeOpen = null else openConv(c) },
                                            onLong = { if (selecting) toggleSel(c.id) else { swipeOpen = null; menuFor = c.id } },
                                            onDelete = { undo = deleteUndo(store, c.id); swipeOpen = null },
                                            onUnpin = { store.updateConv(c.id) { it.copy(pinned = false) } },
                                            onUnmute = { store.updateConv(c.id) { it.copy(muted = false) } })
                                    }
                                }
                                item { Spacer(Modifier.height(90.dp)) }
                            }
                            }
                            PullIndicator(pull, pullPx, hold, sync.running && sync.mode == SyncMode.PULL)
                        }
                    }
                }
                // Kartice
                Row(
                    Modifier.fillMaxWidth().height((TAB_ACTIVE_H + TAB_PAD_BOTTOM).dp).padding(start = 8.dp, end = 8.dp, bottom = TAB_PAD_BOTTOM.dp)
                        .then(if (scrollTabs) Modifier.horizontalScroll(tabScroll) else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    tabs.forEachIndexed { i, acc ->
                        val on = i == activeIdx
                        val c = acc?.let { Color(it.color) } ?: wm.accent
                        val n = unreadOf(acc?.id)
                        Box(
                            (if (scrollTabs) Modifier.width(TAB_W.dp) else Modifier.weight(1f)).padding(top = if (on) 0.dp else 3.dp).height(if (on) TAB_ACTIVE_H.dp else 36.dp)
                                .clip(if (on) RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp) else RoundedCornerShape(10.dp))
                                .background(if (on) wm.view else Color.Transparent)
                                .clickable(role = Role.Tab) { tab = acc?.id; folder = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                                if (acc == null) Icon(Icons.Outlined.Inbox, null, tint = if (on) wm.text(c) else wm.dim, modifier = Modifier.size(20.dp))
                                else SolidBadge(acc.name, c, 22.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(acc?.name ?: allTabLabel(state.settings.allTabName), color = if (on) wm.text(c) else wm.dim, fontSize = 13.sp,
                                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (n > 0 && !on) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 5.dp).height(20.dp).widthIn(min = 20.dp)
                                        .clip(RoundedCornerShape(10.dp)).background(fit(c, Color.White, Color.Black)).padding(horizontal = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text("$n", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = CenteredText) }
                            }
                        }
                    }
                }
            }
        }

        if (accounts.isNotEmpty()) {
            val tabsCount = accounts.size + 1
            val activeIdx = (listOf<String?>(null) + accounts.map { it.id }).indexOf(tab).coerceAtLeast(0)
            // Skok na vrh (nepročitani) i na pročitane.
            val newCount = rest.count { it.unread }
            val readCount = rest.size - newCount
            val readIdx = if (newCount > 0) 1 + newCount else 0
            val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 } }
            val onRead by remember(readIdx) { derivedStateOf {
                val info = listState.layoutInfo
                listState.firstVisibleItemIndex >= readIdx ||
                    info.visibleItemsInfo.any { it.index == readIdx && it.offset <= (info.viewportEndOffset - info.viewportStartOffset) * 0.6f }
            } }
            Fab(hidden = fabHidden || drawer || menuFor != null, moveLeft = activeIdx >= tabsCount - 2 && tabsCount > 2,
                showTop = !atTop && rest.isNotEmpty(), showRead = readCount > 0 && !onRead,
                onTop = { scope.launch { listState.glideTo(0) } },
                onRead = { scope.launch { listState.glideTo(readIdx) } }) {
                push(Screen.Compose(tab))
            }
        }

        // Prozor sinkronizacije (tipka gore lijevo)
        if (sync.popup) SyncDialog(sync)

        // Poništi brisanje
        undo?.let { d ->
            Row(
                Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 72.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)).background(wm.toast)
                    .padding(start = 16.dp, end = 6.dp).height(48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(d.text, color = Color.White, fontSize = 14.sp,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable { d.restore(); undo = null }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(t("Poništi"), color = fit(wm.accent, wm.toast, Color.White),
                        fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        // Pretraga: mali prozor ispod gornjeg panela
        if (sortOpen) WmSheet(onDismiss = { sortOpen = false }) { close ->
            Text(t("Sortiranje"), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp))
            SORTS.forEach { (key, label, sub) ->
                ActionRow(t(label), t(sub), leading = { Radio(state.settings.sort == key) }) {
                    store.settings { it.copy(sort = key) }; close {}
                }
            }
            Text(t("Nepročitani su uvijek iznad pročitanih, a prikvačeni na vrhu."), color = wm.dim, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        }
        if (searchOpen && accounts.isNotEmpty()) {
            Box(Modifier.fillMaxSize().background(Color(0x6B000000)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { SearchState.close() })
            SearchWindow(store, state.conversations, accounts, tab,
                onOpen = { c -> store.markRead(c.id); push(Screen.Thread(c.id)) },
                onClose = { SearchState.close() },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 50.dp))
        }

        // Bočni izbornik s mapama (s desna, 70 %)
        AnimatedVisibility(drawer, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x6B000000)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { drawer = false })
        }
        // Izbornik klizi s ruba, a ručka putuje uz njegov rub. Dok je otvoren, narančasti obrub prelazi s ručke na cijeli izbornik.
        val leftSide = state.settings.drawerSide == "left"
        val prog by animateFloatAsState(if (drawer) 1f else 0f, androidx.compose.animation.core.tween(260), label = "drawer")
        if (accounts.isNotEmpty() && (!selecting || prog > 0f)) BoxWithConstraints(Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val panelW = maxWidth * 0.7f
            val panelPx = with(density) { panelW.toPx() }
            val panelX = if (leftSide) -panelPx + prog * panelPx else wPx - prog * panelPx
            if (prog > 0f) {
                val pShape = if (leftSide) RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp) else RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
                Box(Modifier.offset { IntOffset(panelX.roundToInt(), 0) }.width(panelW).fillMaxHeight().clip(pShape)
                    .border(2.dp, wm.accentFill, pShape)) {
                    FolderDrawer(store, accounts, tab, folder,
                        onPick = { a, f -> folder = if (f == "inbox" && tab != null) null else a to f; drawer = false },
                        onSettings = { drawer = false; push(Screen.Settings) },
                        onClose = { drawer = false })
                }
            }
            val hW = with(density) { 72.dp.toPx() }
            val overlap = with(density) { 2.dp.toPx() }
            // Ručka je spojena s izbornikom: prekriva njegov obrub na mjestu spoja, pa obrub ide oko oboje.
            val hX = if (leftSide) panelX + panelPx - overlap else panelX - hW + overlap
            Box(Modifier.align(Alignment.CenterStart).offset { IntOffset(hX.roundToInt(), 0) }) {
                DrawerHandle(leftSide, accounts, open = drawer, prog = prog) { drawer = !drawer }
            }
        }

        // Radnje za više označenih mailova
        if (bulkMenu) WmSheet(onDismiss = { bulkMenu = false }) { close ->
            BulkMenu(selected.toList(), store, onClearAll = { close { endSelect() } }) { undoAct ->
                close { undo = undoAct; endSelect() }
            }
        }

        // Izbornik na dugi pritisak
        val mc = menuFor?.let { id -> state.conversations.find { it.id == id } }
        if (mc != null) {
            WmSheet(onDismiss = { menuFor = null }) { close ->
                ConvMenu(mc, store,
                    onClose = { close {} },
                    onResult = { r ->
                        close {
                            undo = when (r) {
                                is MenuResult.Deleted -> deleteUndo(store, mc.id)
                                is MenuResult.Moved -> Undo(t("Premješteno: {0}", FOLDERS.find { it.first == r.folder }?.second ?: r.folder)) { store.moveConv(mc.id, r.from) }
                                is MenuResult.Blocked -> Undo(t("Blokiran: {0}", r.person.name)) { store.unblock(r.person.email) }
                                MenuResult.Unread, MenuResult.Handled -> null
                            }
                        }
                    })
            }
        }
    }
}

/** Ručka izbornika: narančasti rub, siva unutra, krugovi s početnim slovom i bojom računa, zupčanik postavki na dnu. */
@Composable
private fun DrawerHandle(left: Boolean, accounts: List<Account>, open: Boolean, prog: Float, onToggle: () -> Unit) {
    val wm = LocalWm.current
    val density = LocalDensity.current
    var drag by remember(open) { mutableFloatStateOf(0f) }
    val shape = if (left) RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp) else RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    // Zatvoren: povuci prema sredini; otvoren: povuci natrag prema rubu.
    val inward = if (open) -1f else 1f
    Box(Modifier.width(72.dp)
        .pointerInput(left, open) {
            detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = { drag = 0f }) { ch, amount ->
                ch.consume(); drag += (if (left) amount else -amount) * inward
                if (drag > with(density) { 24.dp.toPx() }) { drag = 0f; onToggle() }
            }
        }
        .clickable(onClickLabel = if (open) t("Zatvori") else t("Mape i računi"), role = Role.Button, onClick = onToggle)
        .semantics { contentDescription = t("Mape i računi") },
        contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd) {
        val closedBg = if (wm.dark) mix(wm.card, Color.White, 0.08f) else mix(wm.view, wm.fg, 0.12f)
        val line = wm.accentFill
        Row(Modifier.width(58.dp).clip(shape)
            // Otvorena ručka dobije boju izbornika, da izgledaju kao jedan prozor.
            .background(mix(closedBg, wm.bg, prog))
            .drawBehind {
                // Obrub samo na tri strane (gore, vanjski rub, dolje); strana uz izbornik ostaje otvorena.
                val sw = 2.dp.toPx(); val rr = 16.dp.toPx(); val h = size.height; val w = size.width; val o = sw / 2
                val path = androidx.compose.ui.graphics.Path().apply {
                    if (!left) {
                        moveTo(w, o); lineTo(rr, o); arcTo(androidx.compose.ui.geometry.Rect(o, o, 2 * rr - o, 2 * rr - o), 270f, -90f, false)
                        lineTo(o, h - rr); arcTo(androidx.compose.ui.geometry.Rect(o, h - 2 * rr + o, 2 * rr - o, h - o), 180f, -90f, false); lineTo(w, h - o)
                    } else {
                        moveTo(0f, o); lineTo(w - rr, o); arcTo(androidx.compose.ui.geometry.Rect(w - 2 * rr + o, o, w - o, 2 * rr - o), 270f, 90f, false)
                        lineTo(w - o, h - rr); arcTo(androidx.compose.ui.geometry.Rect(w - 2 * rr + o, h - 2 * rr + o, w - o, h - o), 0f, 90f, false); lineTo(0f, h - o)
                    }
                }
                drawPath(path, line, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
            }
            .padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            // Bijela strelica na vanjskoj strani: prema sredini kad je zatvoreno, natrag prema rubu kad je otvoreno.
            val arrow = @Composable {
                val pointLeft = (!left && !open) || (left && open)
                Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                    Icon(if (pointLeft) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                        tint = if (wm.dark) Color.White else wm.fg, modifier = Modifier.size(24.dp))
                }
            }
            if (!left) arrow()
            Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            accounts.take(8).forEach { a ->
                val c = fit(Color(a.color), Color.White, Color.Black)
                Box(Modifier.size(19.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                    Text(a.name.take(1).uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 10.sp)
                }
            }
            Icon(Icons.Outlined.Settings, null, tint = wm.dim, modifier = Modifier.size(18.dp))
            }
            if (left) arrow()
        }
    }
}

private fun it_acc(c: Conversation, folder: Pair<String, String>?) = folder == null || folder.first.isEmpty() || c.accountId == folder.first

/** Traka s odjeljcima: dodir sakrije ili prikaže odjeljak (strelica pokazuje stanje). */
@Composable
private fun SectionBar(inbox: Boolean, pinned: Boolean, bulk: Boolean, hasPinned: Boolean, hasBulk: Boolean,
                       alertInbox: Boolean, alertPinned: Boolean, alertBulk: Boolean,
                       onInbox: () -> Unit, onPinned: () -> Unit, onBulk: () -> Unit) {
    val wm = LocalWm.current
    @Composable
    fun Seg(label: String, on: Boolean, enabled: Boolean, alert: Boolean, modifier: Modifier, onClick: () -> Unit) {
        Row(modifier.clip(RoundedCornerShape(10.dp)).background(if (on && enabled) mix(wm.view, wm.fg, 0.08f) else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Switch, onClickLabel = label, onClick = onClick).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (!enabled) wm.dim.copy(alpha = 0.5f) else if (on) wm.fg else wm.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Icon(if (on) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null,
                tint = if (!enabled) wm.dim.copy(alpha = 0.5f) else if (on) wm.accentText else wm.dim, modifier = Modifier.size(18.dp))
            if (alert) Box(Modifier.padding(start = 2.dp).size(16.dp).clip(CircleShape).background(Color(0xFFE95420)), contentAlignment = Alignment.Center) {
                Text("!", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 11.sp)
            }
        }
    }
    Row(Modifier.fillMaxWidth().zIndex(1f).background(wm.view).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Seg(t("Inbox"), inbox, true, alertInbox, Modifier.weight(1f), onInbox)
        Seg(t("Prikvačeno"), pinned, hasPinned || !pinned, alertPinned, Modifier.weight(1f), onPinned)
        Seg(t("Obavijesti"), bulk, hasBulk || !bulk, alertBulk, Modifier.weight(1f), onBulk)
    }
    Divider()
}

/** Jedan red za sve obavijesti i newslettere: tko šalje i koliko ih je nepročitano. */
@Composable
private fun BulkGroupRow(list: List<Conversation>, onOpen: () -> Unit) {
    val wm = LocalWm.current
    val unread = list.count { it.unread }
    val names = list.sortedByDescending { it.last.time }.mapNotNull { c -> c.messages.lastOrNull { !it.mine }?.from?.name }.distinct().take(4)
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = t("Otvori obavijesti"), onClick = onOpen).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(mix(wm.view, wm.accentFill, 0.25f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Campaign, null, tint = wm.accentText, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Obavijesti i newsletteri") + " (${list.size})", color = wm.fg, fontSize = 15.sp, fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.SemiBold)
            Text(names.joinToString(", "), color = wm.dim, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (unread > 0) Box(Modifier.clip(RoundedCornerShape(10.dp)).background(wm.accentFill).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text("$unread", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim)
    }
}

fun gapDp(g: String) = when (g) { "small" -> 4.dp; "medium" -> 8.dp; "large" -> 14.dp; else -> 0.dp }

@Composable
private fun EmptyAccounts(onAdd: () -> Unit) {
    val wm = LocalWm.current
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(96.dp)
        Spacer(Modifier.height(20.dp))
        Text(t("Dobro došao u WeMail"), color = wm.fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(t("Dodaj svoj račun: Gmail, Outlook, Yahoo ili bilo koji IMAP."),
            color = wm.dim, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        PillButton(t("Dodaj račun"), modifier = Modifier.fillMaxWidth(), onClick = onAdd)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MailRow(
    c: Conversation, acc: Account?, showAcct: Boolean, look: com.egredzija.wemail.data.ListLook, swiped: Boolean, faded: Boolean = false, roundTop: Boolean = false, roundBottom: Boolean = false,
    selecting: Boolean = false, selected: Boolean = false,
    onSwipe: (Boolean) -> Unit, onOpen: () -> Unit, onLong: () -> Unit, onDelete: () -> Unit, onUnpin: () -> Unit, onUnmute: () -> Unit
) {
    val wm = LocalWm.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val trashPx = with(density) { 88.dp.toPx() }
    val offset = remember(c.id) { Animatable(0f) }
    LaunchedEffect(swiped) { offset.animateTo(if (swiped) -trashPx else 0f) }

    val rounded = look.style == "rounded"
    val accColor = acc?.let { Color(it.color) } ?: wm.accent
    val base = if (rounded) (if (wm.dark) mix(wm.view, Color.White, 0.06f) else mix(wm.view, wm.fg, 0.035f)) else wm.view
    val readBase = if (faded) (if (wm.dark) mix(base, Color.White, 0.05f) else mix(base, wm.fg, 0.06f)) else base
    val bg = c.shade?.let { mix(readBase, Color(it), if (wm.dark) 0.22f else 0.16f) } ?: readBase
    val inner = 10.dp
    val shape = if (rounded) RoundedCornerShape(14.dp)
        else if (faded) RoundedCornerShape(
            topStart = if (roundTop) inner else 0.dp, topEnd = if (roundTop) inner else 0.dp,
            bottomStart = if (roundBottom) inner else 0.dp, bottomEnd = if (roundBottom) inner else 0.dp
        ) else RectangleShape
    val lineColor = if (look.divider == "color") wm.text(accColor) else wm.border
    val iconSize = when (look.iconSize) { "small" -> 32.dp; "large" -> 48.dp; else -> 40.dp }
    val last = c.last
    val sender = c.messages.lastOrNull { !it.mine }?.from ?: last.from
    val weight = if (c.unread) FontWeight.Bold else FontWeight.Normal
    // Razgovor samo od mene: „Ja → adresa primatelja”.
    val sentTo = if (c.messages.none { !it.mine }) c.messages.flatMap { it.to }.distinctBy { it.lowercase() } else emptyList()
    val senderLabel = if (sentTo.isNotEmpty()) t("Ja") + " → " + sentTo.first() + (if (sentTo.size > 1) " +${sentTo.size - 1}" else "") else sender.name

    // Pročitani su malo uvučeni, da tamni rub liste ide neprekinuto od vrha do dna.
    val sideInset = if (rounded) 8.dp else if (faded) 5.dp else 0.dp
    Box(Modifier.fillMaxWidth().padding(horizontal = sideInset).clip(shape).background(wm.errorBg)) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier.align(Alignment.CenterEnd).width(88.dp).fillMaxHeight().clickable(onClickLabel = t("Obriši"), role = Role.Button, onClick = onDelete),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.Delete, t("Obriši razgovor {0}", c.subject), tint = Color.White, modifier = Modifier.size(24.dp)) }
        }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.fillMaxWidth().clip(shape).background(bg)
                .then(
                    if (look.divider == "none") Modifier
                    else if (rounded) Modifier.border(if (look.divider == "color") 1.5.dp else 1.dp, lineColor, shape)
                    else Modifier.drawWithContent {
                        drawContent()
                        val h = (if (look.divider == "color") 2.dp else 1.dp).toPx()
                        drawRect(lineColor, topLeft = Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h))
                    }
                )
                .then(if (selected) Modifier.border(2.dp, wm.accentFill, shape) else Modifier)
                .pointerInput(c.id, selecting) {
                    if (selecting) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = { scope.launch { val open = offset.value < -trashPx / 2; onSwipe(open); offset.animateTo(if (open) -trashPx else 0f) } },
                        onDragCancel = { scope.launch { offset.animateTo(if (swiped) -trashPx else 0f) } }
                    ) { change, amount ->
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + amount).coerceIn(-trashPx, 0f)) }
                    }
                }
                .combinedClickable(onClick = onOpen, onLongClick = onLong, onLongClickLabel = t("Opcije"))
        ) {
            val ts = when (look.textSize) { "small" -> 0.9f; "large" -> 1.15f; "xlarge" -> 1.3f; else -> 1f }
            Row(Modifier.fillMaxWidth().alpha(if (faded) 0.72f else 1f).padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                    // Kvadratić za označavanje umjesto kruga s inicijalom.
                    Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(if (selected) wm.accentFill else Color.Transparent)
                        .border(2.dp, if (selected) wm.accentFill else wm.dim, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        if (selected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                } else when (look.iconShape) {
                    "none" -> Text(sender.name.take(1), color = wm.text(Color(sender.color)), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                        modifier = Modifier.width(22.dp))
                    "square" -> Avatar(sender.name, Color(sender.color), iconSize, RoundedCornerShape(iconSize * 0.22f))
                    else -> Avatar(sender.name, Color(sender.color), iconSize)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(senderLabel + if (c.messages.size > 1) " (${c.messages.size})" else "", color = wm.fg, fontWeight = weight, fontSize = (15 * ts).sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(timeLabel(last.time), color = if (c.unread) wm.accentText else wm.dim, fontWeight = weight, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.subject, color = wm.fg, fontWeight = weight, fontSize = (14 * ts).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text((if (last.mine) t("Ja: ") else "") + cleanPreview(last.body), color = wm.dim, fontSize = (13 * ts).sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (c.group) { Spacer(Modifier.width(6.dp)); Tag(t("Grupa"), mix(wm.view, wm.fg, 0.1f), wm.fg) }
                                if (c.draft) { Spacer(Modifier.width(6.dp)); Tag(t("Skica"), wm.accentFill, Color.White) }
                                if (showAcct && acc != null) {
                                    Spacer(Modifier.width(6.dp))
                                    val soft = wm.soft(accColor)
                                    Tag(acc.name, soft, wm.text(accColor, soft))
                                }
                            }
                        }
                        if (c.muted) IconSmall(Icons.Outlined.NotificationsOff, t("Uključi obavijesti za {0}", c.subject), wm.dim, onUnmute)
                        if (c.pinned) IconSmall(Icons.Filled.PushPin, t("Otkvači {0}", c.subject), wm.accentText, onUnpin)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, bg: Color, fg: Color) {
    Box(Modifier.height(18.dp).clip(RoundedCornerShape(9.dp)).background(bg).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun IconSmall(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClickLabel = label, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun PullIndicator(pull: Float, goPx: Float, hold: Float, spinning: Boolean) {
    val wm = LocalWm.current
    if (pull <= 4f && !spinning) return
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.offset { IntOffset(0, (pull - with(density) { 44.dp.toPx() }).roundToInt()) }.size(40.dp).clip(CircleShape)
                .background(wm.card).border(1.dp, wm.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (spinning) CircularProgressIndicator(Modifier.size(22.dp), color = wm.accentText, strokeWidth = 2.5.dp)
            else {
                CircularProgressIndicator(progress = { hold }, modifier = Modifier.size(28.dp), color = wm.accentText, trackColor = wm.border, strokeWidth = 2.5.dp)
                Icon(Icons.Outlined.Refresh, t("Povuci i drži za sinkronizaciju"), tint = wm.accentText,
                    modifier = Modifier.size(16.dp).rotate((minOf(pull, goPx) / goPx) * 270f))
            }
        }
    }
}

@Composable
private fun Fab(hidden: Boolean, moveLeft: Boolean, showTop: Boolean = false, showRead: Boolean = false,
                onTop: () -> Unit = {}, onRead: () -> Unit = {}, onClick: () -> Unit) {
    val wm = LocalWm.current
    val density = LocalDensity.current
    var moved by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }; val hPx = with(density) { maxHeight.toPx() }
        val fw = with(density) { 120.dp.toPx() }; val fh = with(density) { 44.dp.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val defY = hPx - with(density) { (TAB_ACTIVE_H + TAB_PAD_BOTTOM + 14).dp.toPx() } - fh
        val defX = if (moveLeft) margin else wPx - margin - fw
        val pos = moved ?: Offset(defX, defY)
        // Male tipke iznad „Novi mail” (pola širine), idu zajedno s njom.
        val sw = with(density) { 60.dp.toPx() }; val sh = with(density) { 40.dp.toPx() }; val gap = with(density) { 8.dp.toPx() }
        val sx = if (pos.x + fw / 2 < wPx / 2) pos.x else pos.x + fw - sw
        val readY = pos.y - gap - sh
        val topY = if (showRead) readY - gap - sh else readY
        SmallJump(!hidden && showRead, Offset(sx, readY), Color(0xFFE95420), Icons.Filled.ArrowDownward, Icons.Outlined.Drafts, t("Na pročitane"), onRead)
        SmallJump(!hidden && showTop, Offset(sx, topY), Color(0xFF26A269), Icons.Filled.ArrowUpward, Icons.Outlined.Email, t("Na vrh"), onTop)
        AnimatedVisibility(!hidden, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier.offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }) {
            Row(
                Modifier.size(120.dp, 44.dp).clip(RoundedCornerShape(14.dp)).background(wm.accentFill)
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val cur = moved ?: Offset(defX, defY)
                            moved = Offset(
                                (cur.x + drag.x).coerceIn(8f, wPx - fw - 8f),
                                (cur.y + drag.y).coerceIn(with(density) { 64.dp.toPx() }, defY)
                            )
                        }
                    }
                    .clickable(onClickLabel = t("Novi mail"), role = Role.Button, onClick = onClick),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Outlined.Edit, null, tint = Color.White, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Novi mail"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun SmallJump(visible: Boolean, pos: Offset, color: Color, arrow: androidx.compose.ui.graphics.vector.ImageVector,
                      mail: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val y by androidx.compose.animation.core.animateFloatAsState(pos.y, label = "jy")
    AnimatedVisibility(visible, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f),
        modifier = Modifier.offset { IntOffset(pos.x.roundToInt(), y.roundToInt()) }) {
        Row(Modifier.size(60.dp, 40.dp).clip(RoundedCornerShape(12.dp)).background(color)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(arrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Icon(mail, label, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

/** Prozor sinkronizacije kao u gWorku: vrteći krug s nazivom računa, zatim zelena kvačica koja sama nestane. */
@Composable
private fun SyncDialog(sync: SyncController) {
    val wm = LocalWm.current
    val err = sync.error
    androidx.compose.ui.window.Dialog(onDismissRequest = { if (!sync.running) sync.closePopup() }) {
        Column(
            Modifier.width(230.dp).clip(RoundedCornerShape(20.dp)).background(wm.header).padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when {
                err != null -> {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(wm.errorBg), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Text(t("Sinkronizacija nije uspjela"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = wm.fg, textAlign = TextAlign.Center)
                    Text(err, fontSize = 13.sp, color = wm.dim, textAlign = TextAlign.Center, maxLines = 5)
                    PillButton(t("Zatvori"), primary = false, modifier = Modifier.fillMaxWidth()) { sync.closePopup() }
                }
                sync.popupDone -> {
                    var shown by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { shown = true }
                    val sc by animateFloatAsState(if (shown) 1f else 0.5f, label = "pop")
                    Box(Modifier.size(56.dp).scale(sc).clip(CircleShape).background(wm.successBg), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Text(t("Sinkronizirano"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = wm.fg)
                }
                else -> {
                    CircularProgressIndicator(Modifier.size(56.dp), color = wm.accentText, strokeWidth = 5.dp, trackColor = mix(wm.header, wm.fg, 0.1f))
                    Text(t("Sinkronizacija…"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = wm.fg)
                    // Naziv računa koji se upravo sinkronizira, izmjenjuje se kako ide.
                    androidx.compose.animation.AnimatedContent(sync.current ?: "", label = "acc",
                        transitionSpec = { (fadeIn() + androidx.compose.animation.slideInVertically { it / 2 }) togetherWith (fadeOut() + androidx.compose.animation.slideOutVertically { -it / 2 }) }) { name ->
                        Text(name, fontSize = 13.sp, color = wm.dim, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderDrawer(
    store: Store, accounts: List<Account>, tab: String?, folder: Pair<String, String>?,
    onPick: (String, String) -> Unit, onSettings: () -> Unit, onClose: () -> Unit
) {
    val wm = LocalWm.current
    val single = tab != null
    val list = accounts.filter { !single || it.id == tab }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var newFor by remember { mutableStateOf<Account?>(null) }
    var newName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    newFor?.let { a ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!creating) newFor = null }) {
            Column(Modifier.width(290.dp).clip(RoundedCornerShape(20.dp)).background(wm.card).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Nova mapa"), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(a.name + " · " + a.email, color = wm.dim, fontSize = 12.sp)
                androidx.compose.foundation.text.BasicTextField(newName, { newName = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = wm.fg, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(wm.accentText),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(mix(wm.card, wm.fg, 0.08f)).padding(12.dp))
                PillButton(if (creating) t("Stvaram…") else t("Stvori mapu"), enabled = newName.isNotBlank() && !creating, modifier = Modifier.fillMaxWidth()) {
                    creating = true
                    scope.launch {
                        runCatching { com.egredzija.wemail.mail.MailSync.createFolder(ctx.applicationContext, store, a.id, newName) }
                            .onSuccess { android.widget.Toast.makeText(ctx, t("Mapa {0} je stvorena", newName.trim()), android.widget.Toast.LENGTH_SHORT).show(); newFor = null }
                            .onFailure { android.widget.Toast.makeText(ctx, t("Mapa se ne može stvoriti: {0}", it.message), android.widget.Toast.LENGTH_LONG).show() }
                        creating = false
                    }
                }
                PillButton(t("Odustani"), primary = false, enabled = !creating, modifier = Modifier.fillMaxWidth()) { newFor = null }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().background(wm.bg)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (single) t("Mape · {0}", list.firstOrNull()?.name ?: "") else t("Računi i mape"), color = wm.fg, fontWeight = FontWeight.Bold,
                    fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconBtn(Icons.Filled.Close, t("Zatvori"), onClick = onClose)
            }
            Divider()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(6.dp)) {
                list.forEach { a ->
                    val isOpen = single || a.foldersOpen
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .then(if (single) Modifier else Modifier.clickable { store.updateAccount(a.id) { it.copy(foldersOpen = !it.foldersOpen) } }).padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SolidBadge(a.name, Color(a.color), 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(a.email, color = wm.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        // Nova mapa za ovaj račun.
                        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = t("Nova mapa")) { newName = ""; newFor = a }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.CreateNewFolder, t("Nova mapa"), tint = wm.accentText, modifier = Modifier.size(22.dp))
                        }
                        if (!single) Icon(Icons.Filled.KeyboardArrowDown, null, tint = wm.dim, modifier = Modifier.rotate(if (isOpen) 180f else 0f))
                    }
                    val all = FOLDERS + a.folders.map { Triple(it.id, it.name, Icons.Outlined.Folder) }
                    val shown = if (isOpen) all else all.filter { it.first in a.pinnedFolders }
                    shown.forEach { (id, name, icon) ->
                        val on = folder?.first == a.id && folder?.second == id
                        val pinnedF = id in a.pinnedFolders
                        val selBg = wm.soft(wm.accent, wm.bg)
                        val count = when (id) {
                            "inbox" -> store.value.conversations.count { it.accountId == a.id && it.unread && it.folder == "inbox" }
                            "outbox" -> store.value.conversations.count { it.accountId == a.id && it.messages.any { m -> m.status == "failed" } }
                            else -> 0
                        }
                        Row(
                            Modifier.padding(start = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (on) selBg else Color.Transparent),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(Modifier.weight(1f).clickable { onPick(a.id, id) }.padding(start = 10.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = if (on) wm.text(wm.accent, selBg) else wm.fg, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(name, color = if (on) wm.text(wm.accent, selBg) else wm.fg, fontSize = 14.sp,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (count > 0) Text("$count", color = wm.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.size(40.dp).clickable(onClickLabel = if (pinnedF) t("Otkvači mapu {0}", name) else t("Prikvači mapu {0}", name)) {
                                store.updateAccount(a.id) { it.copy(pinnedFolders = if (pinnedF) it.pinnedFolders - id else it.pinnedFolders + id) }
                            }, contentAlignment = Alignment.Center) {
                                Icon(if (pinnedF) Icons.Filled.PushPin else Icons.Outlined.PushPin, null,
                                    tint = if (pinnedF) wm.accentText else wm.dim, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp)); Divider(); Spacer(Modifier.height(4.dp))
                }
            }
            Divider()
            Row(Modifier.fillMaxWidth().clickable(onClick = onSettings).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Settings, null, tint = wm.fg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(t("Postavke"), color = wm.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Poruka na dnu s Poništi (brisanje, premještanje, blokiranje). */
class Undo(val text: String, val restore: () -> Unit)

private fun deleteUndo(store: Store, id: String): Undo? =
    store.deleteConv(id)?.let { d -> Undo(t("Obrisano: {0}", d.subject)) { store.restoreConv(d) } }

private const val TAB_W = 112

/** Zadani naziv prve kartice („Svi”) prati jezik; vlastiti naziv ostaje kako je upisan. */
fun allTabLabel(name: String) = if (name == "Svi") t("Svi") else name

/** Načini sortiranja liste (ključ, naziv, opis). */
private val SORTS = listOf(
    Triple("time", t("Najnovije prvo"), t("Po vremenu dolaska (zadano)")),
    Triple("oldest", t("Najstarije prvo"), t("Po vremenu dolaska, obrnuto")),
    Triple("account", t("Po računu"), t("Svaki račun zasebno, jedan ispod drugog")),
    Triple("sender", t("Po pošiljatelju"), t("Abecedno po imenu (A–Ž)")),
    Triple("attachments", t("S privicima prvo"), t("Mailovi s privicima na vrhu, zatim po vremenu"))
)

fun sortConvs(list: List<Conversation>, mode: String, accounts: List<Account>): List<Conversation> {
    val byTime = compareByDescending<Conversation> { it.last.time }
    return when (mode) {
        "oldest" -> list.sortedBy { it.last.time }
        "account" -> { val idx = accounts.mapIndexed { i, a -> a.id to i }.toMap(); list.sortedWith(compareBy<Conversation> { idx[it.accountId] ?: 99 }.then(byTime)) }
        "sender" -> list.sortedWith(compareBy<Conversation> { (it.starter ?: it.participants.first()).name.lowercase() }.then(byTime))
        "attachments" -> list.sortedWith(compareBy<Conversation> { c -> if (c.messages.any { m -> m.attachments.any { it.cid.isEmpty() } }) 0 else 1 }.then(byTime))
        else -> list.sortedWith(byTime)
    }
}

/** Pozicija liste mailova preživi otvaranje razgovora, pretrage i postavki. */
object InboxListMemory {
    val state = androidx.compose.foundation.lazy.LazyListState()
    val tab = mutableStateOf<String?>(null)
    val folder = mutableStateOf<Pair<String, String>?>(null)
}

/**
 * Skok na stavku: lista ide brzo, a pred samim ciljem uspori (svaki kadar prijeđe dio preostalog puta).
 * Cilj staje točno na vrh (zelena traka Nepročitani ili narančasta Pročitani).
 */
suspend fun androidx.compose.foundation.lazy.LazyListState.glideTo(index: Int) {
    scroll {
        var guard = 0
        while (guard++ < 600) {
            val info = layoutInfo
            val vis = info.visibleItemsInfo
            if (vis.isEmpty()) break
            val avg = vis.sumOf { it.size }.toFloat() / vis.size + info.mainAxisItemSpacing
            val first = firstVisibleItemIndex
            // Pozitivno = sadržaj ide gore (lista prema dolje).
            val rem = when {
                first == index -> -firstVisibleItemScrollOffset.toFloat()
                index < first -> -((first - index) * avg + firstVisibleItemScrollOffset)
                else -> vis.firstOrNull { it.index == index }?.offset?.toFloat() ?: ((index - first) * avg - firstVisibleItemScrollOffset)
            }
            if (kotlin.math.abs(rem) < 1f) break
            val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
            val mag = (kotlin.math.abs(rem) * 0.2f).coerceIn(minOf(kotlin.math.abs(rem), 3f), viewport * 0.8f)
            androidx.compose.runtime.withFrameNanos { }
            val used = scrollBy(if (rem > 0) mag else -mag)
            if (used == 0f) break // rub liste
        }
    }
}
