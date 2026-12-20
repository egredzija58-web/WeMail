package com.egredzija.wemail.ui

import com.egredzija.wemail.i18n.t
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.WeMailApp
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.sync.Notifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Slanje maila preko Gmaila.
 * 5 s se može poništiti, zatim se mail šalje i završi kao Poslano ili Nije poslano (čeka u Izlaznoj pošti).
 */
object Outbox {
    enum class Phase { SENDING, SENT, FAILED }

    data class Item(
        val convId: String, val msgId: String, val accountId: String, val accountName: String,
        val to: String, val subject: String, val body: String, val newConv: Boolean,
        val phase: Phase = Phase.SENDING, val canUndo: Boolean = true
    )

    private const val UNDO_MS = 5000L
    private const val SENT_SHOWN_MS = 2000L

    /** Što traka na dnu trenutno pokazuje. */
    var current by mutableStateOf<Item?>(null)
    /** Poništen odgovor: tekst se vraća u polje za pisanje tog razgovora. */
    var restoreDraft by mutableStateOf<Pair<String, String>?>(null)
    /** Poništen novi mail: ponovno se otvara ekran Novi mail. */
    var reopen by mutableStateOf<Screen.Compose?>(null)

    private val scope = MainScope()
    private val jobs = mutableMapOf<String, Job>()

    fun send(store: Store, ctx: Context, item: Item) {
        current = item
        jobs[item.msgId] = scope.launch {
            delay(UNDO_MS)
            if (current?.msgId == item.msgId) current = current?.copy(canUndo = false)
            deliver(store, ctx.applicationContext, item)
        }
    }

    /** Zadnja greška slanja (prikaz u traci). */
    var lastError by mutableStateOf<String?>(null)

    private suspend fun deliver(store: Store, ctx: Context, item: Item) {
        val failed = try {
            com.egredzija.wemail.mail.MailSync.send(ctx, store, item.convId, item.msgId); false
        } catch (e: com.egredzija.wemail.mail.NeedsAuth) {
            lastError = t("Google traži ponovnu prijavu"); true
        } catch (e: Exception) {
            lastError = e.message ?: t("Nema veze s poslužiteljem"); true
        }
        if (failed) store.setStatus(item.convId, item.msgId, "failed")
        jobs.remove(item.msgId)
        if (current?.msgId == item.msgId || current == null && failed) current = item.copy(phase = if (failed) Phase.FAILED else Phase.SENT, canUndo = false)
        if (failed) {
            if (!WeMailApp.inForeground) Notifier.sendFailed(ctx, item)
        } else {
            delay(SENT_SHOWN_MS)
            if (current?.msgId == item.msgId) current = null
        }
    }

    fun undo(store: Store) {
        val it = current ?: return
        jobs.remove(it.msgId)?.cancel()
        store.removeMsg(it.convId, it.msgId)
        if (it.newConv) reopen = Screen.Compose(it.accountId, it.to, it.subject, it.body)
        else reopen = Screen.Compose(it.accountId, it.to, it.subject, it.body, replyConv = it.convId)
        current = null
    }

    /** Ponovni pokušaj neposlane poruke (iz trake, s poruke ili iz obavijesti). */
    fun retry(store: Store, ctx: Context, convId: String, msgId: String) {
        val s = store.value
        val c = s.conversations.find { it.id == convId } ?: return
        val m = c.messages.find { it.id == msgId } ?: return
        if (jobs.containsKey(msgId)) return
        Notifier.cancelSendFailed(ctx, msgId)
        store.setStatus(convId, msgId, "sending")
        val item = Item(convId, msgId, c.accountId, s.accounts.find { it.id == c.accountId }?.name ?: "",
            m.to.joinToString(", "), c.subject, m.body, c.messages.size == 1, Phase.SENDING, canUndo = false)
        current = item
        jobs[msgId] = scope.launch { deliver(store, ctx.applicationContext, item) }
    }

    fun dismiss() { current = null }
}

/** Gumb „Pokušaj ponovno” u obavijesti. */
class SendRetryReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val conv = intent.getStringExtra("conv") ?: return
        val msg = intent.getStringExtra("msg") ?: return
        Outbox.retry((ctx.applicationContext as WeMailApp).store, ctx, conv, msg)
    }
}

/** Traka na dnu: Šalje se… / Poslano / Nije poslano. */
@Composable
fun SendToast(store: Store, modifier: Modifier = Modifier) {
    val wm = LocalWm.current
    val ctx = LocalContext.current
    val item = Outbox.current
    AnimatedVisibility(item != null, modifier = modifier, enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        val it = item ?: return@AnimatedVisibility
        val failed = it.phase == Outbox.Phase.FAILED
        val bg = if (failed) mix(wm.toast, Color(0xFFC7162B), 0.28f) else wm.toast
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().shadow(10.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp)).background(bg).padding(start = 14.dp, end = 4.dp).height(54.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (it.phase) {
                Outbox.Phase.SENDING -> CircularProgressIndicator(Modifier.size(20.dp), color = fit(wm.accent, bg, Color.White), strokeWidth = 2.5.dp, trackColor = Color(0x33FFFFFF))
                Outbox.Phase.SENT -> Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF0E8420)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Outbox.Phase.FAILED -> Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFC7162B)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PriorityHigh, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(when (it.phase) { Outbox.Phase.SENDING -> t("Šalje se…"); Outbox.Phase.SENT -> t("Poslano"); Outbox.Phase.FAILED -> t("Nije poslano") },
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(if (failed) t("{0} · čeka u Izlaznoj pošti", Outbox.lastError ?: t("Nema veze s poslužiteljem")) else "${it.accountName} · ${it.subject}",
                    color = Color(0xFFBBBBBB), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val action: Pair<String, () -> Unit>? = when {
                it.phase == Outbox.Phase.SENDING && it.canUndo -> t("Poništi") to { Outbox.undo(store) }
                failed -> t("Ponovno") to { Outbox.retry(store, ctx, it.convId, it.msgId) }
                else -> null
            }
            if (action != null) Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = action.second).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(action.first, color = fit(wm.accent, bg, Color.White), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            if (failed) IconBtn(Icons.Filled.Close, t("Zatvori"), tint = Color(0xFFBBBBBB)) { Outbox.dismiss() }
        }
    }
}
