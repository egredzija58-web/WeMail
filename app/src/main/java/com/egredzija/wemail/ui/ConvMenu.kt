package com.egredzija.wemail.ui

import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Unsubscribe
import androidx.compose.material.icons.outlined.Deselect
import com.egredzija.wemail.i18n.t
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Person
import com.egredzija.wemail.data.Store

/** Mape u koje se razgovor može premjestiti (Poslano, Skice i Smeće se ne nude; za Smeće je Obriši). */
private val MOVE_TARGETS = setOf("inbox", "archive", "spam")

/** Što se dogodilo, da lista može ponuditi Poništi, a mail se zatvoriti. */
sealed class MenuResult {
    data class Moved(val folder: String, val from: String) : MenuResult()
    data class Blocked(val person: Person) : MenuResult()
    data object Unread : MenuResult()
    data object Deleted : MenuResult()
    /** Odjava i pravila se otvaraju u zajedničkom prozoru (ActionUi). */
    data object Handled : MenuResult()
}

/**
 * Izbornik razgovora. Isti je na dugom pritisku u listi i na tri crte u mailu.
 * [extra] su dodatne stavke koje ima samo otvoreni mail (npr. Proslijedi).
 */
@Composable
fun ConvMenu(
    c: Conversation,
    store: Store,
    title: String = c.subject,
    onClose: () -> Unit,
    onResult: (MenuResult) -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    val wm = LocalWm.current
    var page by remember { mutableStateOf("main") }
    val acc = store.value.accounts.find { it.id == c.accountId }
    val senders = c.senders
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Visina glavne stranice; podstranice (mape, blokiranje) ostaju iste visine pa izbornik ne skače.
    var mainH by remember { mutableStateOf(0) }
    // Malo svjetlija od pozadine aplikacije da se izbornik jasno odvoji.
    val menuBg = sheetBg(wm)

    Column(
        Modifier.fillMaxWidth()
            .then(if (page != "main" && mainH > 0) Modifier.height(with(density) { mainH.toDp() }) else Modifier)
            .onSizeChanged { if (page == "main") mainH = it.height }
            .verticalScroll(rememberScrollState())
    ) {
        when (page) {
            "folders" -> {
                SubHeader(t("Premjesti u mapu"), acc?.let { "${it.name} · ${it.email}" } ?: "") { page = "main" }
                Divider()
                (FOLDERS.filter { it.first in MOVE_TARGETS } + (acc?.folders ?: emptyList()).map { Triple(it.id, it.name, Icons.Outlined.Folder) }).forEach { (id, name, icon) ->
                    val here = c.folder == id
                    MenuItem(icon, if (here) t("{0} (ovdje je sad)", name) else name, if (here) wm.dim else wm.fg, enabled = !here) {
                        val from = c.folder
                        store.moveConv(c.id, id)
                        onResult(MenuResult.Moved(id, from))
                    }
                }
            }
            "block" -> {
                SubHeader(t("Blokiraj pošiljatelja"), t("Mailovi idu u Neželjenu poštu, bez obavijesti")) { page = "main" }
                Divider()
                senders.forEach { p ->
                    val isBl = store.isBlocked(p.email)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.name, Color(p.color), 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = wm.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.email, color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(10.dp)).background(if (isBl) mix(menuBg, wm.fg, 0.1f) else wm.errorBg)
                                .clickable(role = Role.Button) {
                                    if (isBl) { store.unblock(p.email); onClose() }
                                    else { store.block(p); onResult(MenuResult.Blocked(p)) }
                                }.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(if (isBl) t("Odblokiraj") else t("Blokiraj"), color = if (isBl) wm.fg else Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
                Text(t("Odblokirati možeš u Postavke → Blokirani pošiljatelji."), color = wm.dim, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
            else -> {
                Column(Modifier.padding(12.dp)) {
                    Text(title, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((c.starter ?: c.participants.first()).name + (if (c.group) t(" · grupni razgovor") else "") +
                        (FOLDERS.find { it.first == c.folder && c.folder != "inbox" }?.let { " · ${it.second}" } ?: ""),
                        color = wm.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Divider()
                extra?.invoke()
                MenuItem(if (c.unread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                    if (c.unread) t("Označi kao pročitano") else t("Označi kao nepročitano"), wm.fg) {
                    store.setUnread(c.id, !c.unread)
                    if (c.unread) onClose() else onResult(MenuResult.Unread)
                }
                if (c.folder == "inbox") MenuItem(Icons.Outlined.PushPin, if (c.pinned) t("Otkvači s vrha") else t("Prikvači na vrh"), wm.fg) {
                    store.updateConv(c.id) { it.copy(pinned = !it.pinned) }; onClose()
                }
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WaterDrop, null, tint = wm.fg, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(t("Boja sjenčanja"), color = wm.fg, fontSize = 15.sp)
                    }
                    Spacer(Modifier.size(8.dp))
                    Row(Modifier.fillMaxWidth().padding(start = 34.dp, end = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        SHADES.forEach { (col, name) ->
                            val on = c.shade == col
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .background(col?.let { mix(menuBg, Color(it), if (wm.dark) 0.5f else 0.4f) } ?: menuBg)
                                    .border(2.dp, if (on) wm.fg else wm.border, CircleShape)
                                    .clickable(onClickLabel = name, role = Role.RadioButton) { store.updateConv(c.id) { it.copy(shade = col) } },
                                contentAlignment = Alignment.Center
                            ) { if (col == null) Icon(Icons.Outlined.Block, name, tint = wm.dim, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
                MenuItem(if (c.muted) Icons.Outlined.NotificationsNone else Icons.Outlined.NotificationsOff,
                    if (c.muted) t("Uključi obavijesti") else t("Utišaj razgovor (bez obavijesti)"), wm.fg) {
                    store.updateConv(c.id) { it.copy(muted = !it.muted) }; onClose()
                }
                if (c.folder != "archive") MenuItem(Icons.Outlined.Archive, t("Arhiviraj"), wm.fg) {
                    val from = c.folder
                    store.moveConv(c.id, "archive"); onResult(MenuResult.Moved("archive", from))
                }
                MenuItem(Icons.Outlined.DriveFileMove, t("Premjesti u mapu"), wm.fg, more = true) { page = "folders" }
                if (senders.isNotEmpty()) {
                    val one = senders.singleOrNull()
                    MenuItem(Icons.Outlined.Block,
                        when {
                            one != null && store.isBlocked(one.email) -> t("Odblokiraj: {0}", one.name)
                            one != null -> t("Blokiraj: {0}", one.name)
                            else -> t("Blokiraj pošiljatelja")
                        }, wm.fg, more = true) { page = "block" }
                }
                if (com.egredzija.wemail.data.Rules.isBulk(c))
                    MenuItem(Icons.Outlined.Unsubscribe, t("Odjavi se s newslettera"), wm.fg) { ActionUi.unsub = c; onResult(MenuResult.Handled) }
                senders.firstOrNull()?.let { p ->
                    MenuItem(Icons.Outlined.Rule, t("Pravilo za: {0}", p.name.ifBlank { p.email }), wm.fg) {
                        ActionUi.rule = com.egredzija.wemail.data.Rule(java.util.UUID.randomUUID().toString(), "from", p.email, "archive"); onResult(MenuResult.Handled)
                    }
                }
                MenuItem(Icons.Outlined.Delete, t("Obriši razgovor"), wm.error) {
                    onResult(MenuResult.Deleted)
                }
            }
        }
    }
}

/** Malo svjetlija od pozadine aplikacije da se izbornik jasno odvoji. */
fun sheetBg(wm: WmColors): Color = if (wm.dark) mix(wm.card, Color.White, 0.06f) else wm.view

/**
 * Donja ploča kao u gWorku (Material3 ModalBottomSheet): klizi odozdo, ima ručku,
 * povlačenjem prema dolje ili dodirom iznad nje se zatvara.
 * [content] dobiva close(after): ploča se animirano spusti, pa se izvrši after.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WmSheet(onDismiss: () -> Unit, content: @Composable (close: (after: () -> Unit) -> Unit) -> Unit) {
    val wm = LocalWm.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { after -> scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); after() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state,
        containerColor = sheetBg(wm), contentColor = wm.fg, scrimColor = Color(0x99000000),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(wm.dim.copy(alpha = 0.6f))) }
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) { content(close) }
    }
}

@Composable
private fun SubHeader(title: String, sub: String, onBack: () -> Unit) {
    val wm = LocalWm.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.AutoMirrored.Filled.ArrowBack, t("Natrag"), onClick = onBack)
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (sub.isNotBlank()) Text(sub, color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun MenuItem(icon: ImageVector, text: String, color: Color, enabled: Boolean = true, more: Boolean = false, onClick: () -> Unit) {
    val wm = LocalWm.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, color = color, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (more) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = wm.dim, modifier = Modifier.size(20.dp))
    }
}

/**
 * Izbornik za više označenih mailova (iste radnje kao na dugi pritisak), s prvom stavkom „Odznači sve”.
 * [onDone] dobije Undo (ili null) kad je radnja gotova.
 */
@Composable
fun BulkMenu(ids: List<String>, store: Store, onClearAll: () -> Unit, onDone: (Undo?) -> Unit) {
    val wm = LocalWm.current
    var page by remember { mutableStateOf("main") }
    val convs = store.value.conversations.filter { it.id in ids }
    val menuBg = sheetBg(wm)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (page == "folders") {
            SubHeader(t("Premjesti u mapu"), t("Označeno: {0}", convs.size)) { page = "main" }
            Divider()
            // Vlastite mape samo kad su svi označeni s istog računa.
            val oneAcc = convs.map { it.accountId }.distinct().singleOrNull()?.let { id -> store.value.accounts.find { it.id == id } }
            (FOLDERS.filter { it.first in MOVE_TARGETS } + (oneAcc?.folders ?: emptyList()).map { Triple(it.id, it.name, Icons.Outlined.Folder) }).forEach { (id, name, icon) ->
                MenuItem(icon, name, wm.fg) {
                    val from = convs.associate { it.id to it.folder }
                    convs.forEach { store.moveConv(it.id, id) }
                    onDone(Undo(t("Premješteno: {0}", name)) { from.forEach { (cid, f) -> store.moveConv(cid, f) } })
                }
            }
            return@Column
        }
        Column(Modifier.padding(12.dp)) {
            Text(t("Označeno: {0}", convs.size), color = wm.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Divider()
        MenuItem(Icons.Outlined.Deselect, t("Odznači sve"), wm.fg, onClick = onClearAll)
        if (convs.isEmpty()) return@Column
        MenuItem(Icons.Outlined.MarkEmailRead, t("Označi kao pročitano"), wm.fg) { convs.forEach { store.setUnread(it.id, false) }; onDone(null) }
        MenuItem(Icons.Outlined.MarkEmailUnread, t("Označi kao nepročitano"), wm.fg) { convs.forEach { store.setUnread(it.id, true) }; onDone(null) }
        if (convs.all { it.folder == "inbox" }) {
            val allPinned = convs.all { it.pinned }
            MenuItem(Icons.Outlined.PushPin, if (allPinned) t("Otkvači s vrha") else t("Prikvači na vrh"), wm.fg) {
                convs.forEach { c -> store.updateConv(c.id) { it.copy(pinned = !allPinned) } }; onDone(null)
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WaterDrop, null, tint = wm.fg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(14.dp))
                Text(t("Boja sjenčanja"), color = wm.fg, fontSize = 15.sp)
            }
            Spacer(Modifier.size(8.dp))
            Row(Modifier.fillMaxWidth().padding(start = 34.dp, end = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                SHADES.forEach { (col, name) ->
                    Box(
                        Modifier.size(30.dp).clip(CircleShape)
                            .background(col?.let { mix(menuBg, Color(it), if (wm.dark) 0.5f else 0.4f) } ?: menuBg)
                            .border(2.dp, wm.border, CircleShape)
                            .clickable(onClickLabel = name, role = Role.RadioButton) { convs.forEach { c -> store.updateConv(c.id) { it.copy(shade = col) } }; onDone(null) },
                        contentAlignment = Alignment.Center
                    ) { if (col == null) Icon(Icons.Outlined.Block, name, tint = wm.dim, modifier = Modifier.size(16.dp)) }
                }
            }
        }
        val allMuted = convs.all { it.muted }
        MenuItem(if (allMuted) Icons.Outlined.NotificationsNone else Icons.Outlined.NotificationsOff,
            if (allMuted) t("Uključi obavijesti") else t("Utišaj razgovor (bez obavijesti)"), wm.fg) {
            convs.forEach { c -> store.updateConv(c.id) { it.copy(muted = !allMuted) } }; onDone(null)
        }
        MenuItem(Icons.Outlined.Archive, t("Arhiviraj"), wm.fg) {
            val from = convs.associate { it.id to it.folder }
            convs.forEach { store.moveConv(it.id, "archive") }
            onDone(Undo(t("Arhivirano: {0}", convs.size)) { from.forEach { (cid, f) -> store.moveConv(cid, f) } })
        }
        MenuItem(Icons.Outlined.DriveFileMove, t("Premjesti u mapu"), wm.fg, more = true) { page = "folders" }
        MenuItem(Icons.Outlined.Delete, t("Obriši označene ({0})", convs.size), wm.error) {
            val gone = convs.mapNotNull { store.deleteConv(it.id) }
            onDone(Undo(t("Obrisano: {0}", gone.size)) { gone.forEach { store.restoreConv(it) } })
        }
    }
}
