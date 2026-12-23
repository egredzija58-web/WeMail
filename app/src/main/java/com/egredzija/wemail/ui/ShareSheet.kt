package com.egredzija.wemail.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.data.AttKind
import com.egredzija.wemail.data.Attachment
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.i18n.t
import java.io.File
import java.util.Locale
import java.util.UUID

/** Datoteke podijeljene iz drugih aplikacija („Dijeli” → WeMail). */
object ShareIn {
    class Shared(val atts: List<Attachment>, val text: String, val subject: String)

    var pending by mutableStateOf<Shared?>(null)

    fun isShare(i: Intent?) = i?.action == Intent.ACTION_SEND || i?.action == Intent.ACTION_SEND_MULTIPLE

    /** Kopira podijeljene datoteke u aplikaciju (dozvola za tuđi URI vrijedi samo kratko, a slanje može kasniti). */
    fun handle(ctx: Context, i: Intent) {
        if (!isShare(i)) return
        val uris = mutableListOf<Uri>()
        @Suppress("DEPRECATION")
        if (i.action == Intent.ACTION_SEND) {
            (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM))?.let { uris += it }
        } else {
            (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM))?.let { uris += it }
        }
        if (uris.isEmpty()) i.clipData?.let { c -> for (k in 0 until c.itemCount) c.getItemAt(k).uri?.let { uris += it } }
        val text = i.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val subject = i.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val atts = uris.distinct().mapNotNull { u -> runCatching { copyIn(ctx, u) }.getOrNull() }
        if (atts.isEmpty() && text.isBlank()) return
        pending = Shared(atts, text, subject)
    }

    private fun copyIn(ctx: Context, u: Uri): Attachment {
        var name = u.lastPathSegment?.substringAfterLast('/') ?: "file"
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { name = it }
        }
        name = name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "file" }
        val dir = File(ctx.filesDir, "shared/" + UUID.randomUUID().toString()).apply { mkdirs() }
        val f = File(dir, name)
        ctx.contentResolver.openInputStream(u)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
        val mime = ctx.contentResolver.getType(u)
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"
        val size = f.length()
        val human = when { size >= 1_048_576 -> String.format(Locale.ROOT, "%.1f MB", size / 1_048_576.0); size >= 1024 -> "${size / 1024} KB"; else -> "$size B" }
        return Attachment(name, AttKind.FILE, human, mime = mime, local = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f).toString())
    }
}

/** Pita: novi mail ili odgovor u postojećem razgovoru, s podijeljenim privicima. */
@Composable
fun ShareSheet(store: Store, push: (Screen) -> Unit) {
    val sh = ShareIn.pending ?: return
    val wm = LocalWm.current
    val state by store.state.collectAsState()
    var q by remember { mutableStateOf("") }
    androidx.activity.compose.BackHandler { ShareIn.pending = null }
    if (state.accounts.isEmpty()) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            android.widget.Toast.makeText(ctx, t("Najprije dodajte račun e-pošte."), android.widget.Toast.LENGTH_LONG).show()
            ShareIn.pending = null
        }
        return
    }
    val own = state.accounts.map { it.email.lowercase() }.toSet()
    fun others(c: Conversation): List<String> =
        (c.participants.map { it.email } + c.messages.flatMap { it.to }).filter { it.isNotBlank() && it.lowercase() !in own }.distinctBy { it.lowercase() }
    val convs = remember(state.conversations, q) {
        val needle = q.trim().lowercase()
        state.conversations.asSequence()
            .filter { it.remote.isNotEmpty() && it.folder != "spam" && !it.draft }
            .filter { c -> needle.isEmpty() || c.subject.lowercase().contains(needle) || c.participants.any { p -> p.name.lowercase().contains(needle) || p.email.lowercase().contains(needle) } }
            .sortedByDescending { it.last.time }.take(60).toList()
    }
    fun open(s: Screen.Compose) { ShareIn.pending = null; push(s) }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { ShareIn.pending = null }.systemBarsPadding().padding(16.dp),
        contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(18.dp)).background(wm.card).clickable(enabled = false) {}.padding(16.dp)) {
            Text(t("Pošalji e-poštom"), color = wm.fg, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.size(8.dp))
            sh.atts.take(4).forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Icon(Icons.Outlined.AttachFile, null, tint = wm.dim, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(a.name, color = wm.fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(a.size, color = wm.dim, fontSize = 12.sp)
                }
            }
            if (sh.atts.size > 4) Text(t("i još {0}", sh.atts.size - 4), color = wm.dim, fontSize = 13.sp)
            if (sh.atts.isEmpty() && sh.text.isNotBlank()) Text(sh.text, color = wm.dim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.size(14.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ORANGE)
                .clickable { open(Screen.Compose(subject = sh.subject, body = sh.text, atts = sh.atts)) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.Edit, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Novi mail"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.size(14.dp))
            Text(t("ili odgovor u postojećem razgovoru"), color = wm.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(8.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(wm.view).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = wm.dim, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text(t("Traži razgovor ili osobu"), color = wm.dim, fontSize = 15.sp)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = wm.fg, fontSize = 15.sp), cursorBrush = SolidColor(wm.accentText), modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.size(6.dp))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(convs, key = { it.id }) { c ->
                    val acc = state.accounts.find { it.id == c.accountId }
                    val who = c.participants.firstOrNull { it.email.lowercase() !in own } ?: c.participants.first()
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                        open(Screen.Compose(c.accountId, others(c).joinToString(", "), "Re: " + c.subject.removePrefix("Re: "), sh.text, replyConv = c.id, atts = sh.atts))
                    }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(who.name.take(1).uppercase(), Color(who.color), 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.subject, color = wm.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(who.name + (acc?.let { " · " + it.name } ?: ""), color = wm.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(timeLabel(c.last.time), color = wm.dim, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
            Text(t("Odustani"), color = wm.dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(16.dp)).clickable { ShareIn.pending = null }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}
