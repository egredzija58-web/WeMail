package com.egredzija.wemail.mail

import com.egredzija.wemail.i18n.t
import android.content.Context
import android.content.Intent
import android.text.Html
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import com.egredzija.wemail.data.ACCOUNT_COLORS
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.AttKind
import com.egredzija.wemail.data.Attachment
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.CustomFolder
import com.egredzija.wemail.data.Message
import com.egredzija.wemail.data.Person
import com.egredzija.wemail.data.Remote
import com.egredzija.wemail.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.Locale

class HttpError(val code: Int, msg: String) : IOException(msg)
class NeedsAuth(val email: String) : IOException(t("Google traži ponovnu prijavu za {0}", email))

/** Gmail REST API (https://gmail.googleapis.com/gmail/v1). Sve metode su blokirajuće, samo na IO niti. */
class GmailApi(private val token: String) {
    private val base = "https://gmail.googleapis.com/gmail/v1/users/me"

    private fun call(method: String, path: String, body: JSONObject? = null): String {
        val c = URL(base + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20_000; c.readTimeout = 30_000
        c.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("HTTP $code")
            throw HttpError(code, msg)
        }
        return text
    }

    fun profileEmail(): String = JSONObject(call("GET", "/profile")).getString("emailAddress")

    /** Potpis iz Gmail postavki (HTML) za adresu, ili prazno. */
    fun signature(email: String): String {
        val arr = JSONObject(call("GET", "/settings/sendAs")).optJSONArray("sendAs") ?: return ""
        val all = (0 until arr.length()).map { arr.getJSONObject(it) }
        val o = all.find { it.optString("sendAsEmail").equals(email, true) } ?: all.find { it.optBoolean("isPrimary") }
        return o?.optString("signature").orEmpty()
    }

    /** Odabrana zaglavlja jedne poruke. */
    fun headers(msgId: String, names: List<String>): Map<String, String> {
        val q = names.joinToString("&") { "metadataHeaders=" + java.net.URLEncoder.encode(it, "UTF-8") }
        val o = JSONObject(call("GET", "/messages/$msgId?format=metadata&$q"))
        val arr = o.optJSONObject("payload")?.optJSONArray("headers") ?: return emptyMap()
        return (0 until arr.length()).map { arr.getJSONObject(it) }.associate { it.optString("name").lowercase() to it.optString("value") }
    }

    /** (threadId, historyId) najnovijih razgovora s oznakom. */
    fun threads(label: String, max: Int): List<Pair<String, String>> {
        val o = JSONObject(call("GET", "/threads?labelIds=$label&maxResults=$max"))
        val arr = o.optJSONArray("threads") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it).let { t -> t.getString("id") to t.optString("historyId") } }
    }

    /** Razgovori koji odgovaraju Gmail upitu (ista sintaksa kao u Gmailu). */
    fun search(q: String, max: Int): List<String> {
        val o = JSONObject(call("GET", "/threads?maxResults=$max&q=" + java.net.URLEncoder.encode(q, "UTF-8")))
        val arr = o.optJSONArray("threads") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
    }

    fun thread(id: String): JSONObject = JSONObject(call("GET", "/threads/$id?format=full"))

    fun modify(threadId: String, add: List<String>, remove: List<String>) {
        call("POST", "/threads/$threadId/modify", JSONObject().put("addLabelIds", JSONArray(add)).put("removeLabelIds", JSONArray(remove)))
    }

    fun trash(threadId: String) { call("POST", "/threads/$threadId/trash", JSONObject()) }

    /** Nova oznaka (mapa); vraća njezin id. Ako već postoji, vrati postojeću. */
    fun createLabel(name: String): String {
        val list = JSONObject(call("GET", "/labels")).optJSONArray("labels")
        if (list != null) for (i in 0 until list.length()) list.getJSONObject(i).let { if (it.optString("name").equals(name, true)) return it.getString("id") }
        return JSONObject(call("POST", "/labels", JSONObject().put("name", name).put("labelListVisibility", "labelShow").put("messageListVisibility", "show"))).getString("id")
    }
    fun untrash(threadId: String) { call("POST", "/threads/$threadId/untrash", JSONObject()) }

    /** Šalje gotov MIME mail (do 35 MB, preko upload adrese). Vraća (id poruke, id razgovora). */
    fun send(mime: ByteArray, threadId: String?): Pair<String, String> {
        if (mime.size > 3_000_000) return upload(mime, threadId)
        val body = JSONObject().put("raw", Base64.encodeToString(mime, Base64.URL_SAFE or Base64.NO_WRAP))
        if (!threadId.isNullOrEmpty()) body.put("threadId", threadId)
        val o = JSONObject(call("POST", "/messages/send", body))
        return o.getString("id") to o.getString("threadId")
    }

    private fun upload(mime: ByteArray, threadId: String?): Pair<String, String> {
        val boundary = "wm_up_" + System.nanoTime()
        val meta = JSONObject().apply { if (!threadId.isNullOrEmpty()) put("threadId", threadId) }.toString()
        val c = URL("https://gmail.googleapis.com/upload/gmail/v1/users/me/messages/send?uploadType=multipart").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 20_000; c.readTimeout = 120_000
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        c.outputStream.use { o ->
            o.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: message/rfc822\r\n\r\n".toByteArray())
            o.write(mime); o.write("\r\n--$boundary--\r\n".toByteArray())
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) throw HttpError(code, runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("HTTP $code"))
        val o = JSONObject(text)
        return o.getString("id") to o.getString("threadId")
    }

    fun attachment(msgId: String, attId: String): ByteArray {
        val o = JSONObject(call("GET", "/messages/$msgId/attachments/$attId"))
        return Base64.decode(o.getString("data"), Base64.URL_SAFE)
    }
}

/** Pretvara Gmail razgovor (format=full) u naš model. */
object GmailParse {
    fun personOf(raw: String): Person {
        val m = Regex("""^\s*"?([^"<]*?)"?\s*<([^>]+)>\s*$""").find(raw)
        val (name, email) = if (m != null) m.groupValues[1].trim() to m.groupValues[2].trim() else "" to raw.trim()
        return Person(name.ifBlank { email.substringBefore("@") }, email, colorOf(email))
    }

    fun colorOf(email: String): Long = ACCOUNT_COLORS[(email.lowercase().hashCode() and 0x7fffffff) % ACCOUNT_COLORS.size]

    private fun headers(payload: JSONObject): Map<String, String> {
        val arr = payload.optJSONArray("headers") ?: return emptyMap()
        return (0 until arr.length()).associate { arr.getJSONObject(it).let { h -> h.getString("name").lowercase() to h.optString("value") } }
    }

    private fun decode(data: String, charset: String = "UTF-8"): String = runCatching {
        String(Base64.decode(data, Base64.URL_SAFE), Charset.forName(charset))
    }.getOrDefault("")

    private fun charsetOf(part: JSONObject): String {
        val ct = headers(part)["content-type"] ?: return "UTF-8"
        return Regex("""charset="?([^";\s]+)""", RegexOption.IGNORE_CASE).find(ct)?.groupValues?.get(1)
            ?.takeIf { runCatching { Charset.isSupported(it) }.getOrDefault(false) } ?: "UTF-8"
    }

    private fun walk(part: JSONObject, out: MutableList<JSONObject>) {
        out += part
        part.optJSONArray("parts")?.let { a -> for (i in 0 until a.length()) walk(a.getJSONObject(i), out) }
    }

    /** Izvorni HTML dio maila (do 400 KB), ili prazno. */
    fun htmlOf(payload: JSONObject): String {
        val parts = mutableListOf<JSONObject>().also { walk(payload, it) }
        val p = parts.firstOrNull { it.optString("mimeType") == "text/html" && it.optString("filename").isEmpty() && it.optJSONObject("body")?.optString("data").orEmpty().isNotEmpty() } ?: return ""
        return decode(p.getJSONObject("body").getString("data"), charsetOf(p)).take(400_000)
    }

    private fun bodyOf(payload: JSONObject): String {
        val parts = mutableListOf<JSONObject>().also { walk(payload, it) }
        fun data(p: JSONObject) = p.optJSONObject("body")?.optString("data").orEmpty()
        parts.firstOrNull { it.optString("mimeType") == "text/plain" && it.optString("filename").isEmpty() && data(it).isNotEmpty() }
            ?.let { return decode(data(it), charsetOf(it)) }
        parts.firstOrNull { it.optString("mimeType") == "text/html" && it.optString("filename").isEmpty() && data(it).isNotEmpty() }
            ?.let { return htmlToText(decode(data(it), charsetOf(it))) }
        return ""
    }

    fun htmlToText(html: String): String =
        Html.fromHtml(html.replace(Regex("(?is)<(style|script)[^>]*>.*?</\\1>"), ""), Html.FROM_HTML_MODE_COMPACT)
            .toString().replace('\uFFFC', ' ').replace(Regex("\n{3,}"), "\n\n").trim()

    private fun human(bytes: Long): String = when {
        bytes >= 1_048_576 -> String.format(Locale.ROOT, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024 -> "${bytes / 1024} KB"
        else -> "$bytes B"
    }

    private fun kindOf(name: String, mime: String): AttKind {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            ext == "png" -> AttKind.PNG
            mime.startsWith("image/") -> AttKind.IMAGE
            mime.startsWith("video/") -> AttKind.VIDEO
            ext == "pdf" || mime == "application/pdf" -> AttKind.PDF
            ext in setOf("doc", "docx", "odt", "rtf", "txt") -> AttKind.DOC
            ext in setOf("xls", "xlsx", "ods", "csv") -> AttKind.SHEET
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> AttKind.ZIP
            else -> AttKind.FILE
        }
    }

    private fun attachmentsOf(msgId: String, payload: JSONObject): List<Attachment> {
        val parts = mutableListOf<JSONObject>().also { walk(payload, it) }
        return parts.filter { p -> p.optJSONObject("body")?.has("attachmentId") == true &&
            (p.optString("filename").isNotEmpty() || headers(p).containsKey("content-id")) }.map { p ->
            val b = p.getJSONObject("body")
            val mime = p.optString("mimeType")
            val name = p.optString("filename").ifEmpty { "image." + mime.substringAfter("/", "bin") }
            val cid = headers(p)["content-id"].orEmpty().trim().removePrefix("<").removeSuffix(">")
            Attachment(name, kindOf(name, mime), human(b.optLong("size")), remoteMsg = msgId, remoteId = b.getString("attachmentId"), mime = mime, cid = cid)
        }
    }

    /** Odvaja citirani dio („Dana … je napisao:” / „On … wrote:” / retci s >) od novog teksta. */
    fun splitQuote(body: String): Triple<String, String, String> {
        val lines = body.lines()
        val idx = lines.indexOfFirst { l ->
            val t = l.trim()
            (t.endsWith("wrote:") || t.endsWith("napisao:") || t.endsWith("napisala:") || t.endsWith("napisao je:") || t.endsWith("napisala je:") ||
                t.endsWith("je napisao/la:") || t.endsWith("schrieb:")) && t.length < 200
        }.let { if (it >= 0) it else lines.indexOfFirst { it.trimStart().startsWith(">") } }
            // Gmail zna prelomiti „pon, 21. pro 2026. u 11:30 <x@y> napisao je:” u dva retka.
            .let { i -> if (i > 0 && lines[i].trimStart().startsWith("<") && Regex("""\d{1,2}:\d{2}""").containsMatchIn(lines[i - 1])) i - 1 else i }
        if (idx <= 0) return Triple(body.trim(), "", "")
        val head = lines.take(idx).joinToString("\n").trim()
        val who = (lines[idx].trim() + " " + lines.getOrElse(idx + 1) { "" }.trim()).let { Regex("""(?:,|\s)\s*([^,<]+?)\s*(?:<[^>]+>)?\s*(?:wrote|je napisao|napisao|napisala)""").find(it)?.groupValues?.get(1)?.trim() ?: "" }
        val attrEnd = lines.indexOfFirst { it.trim().let { t -> t.endsWith(":") && (t.contains("napisa") || t.contains("wrote") || t.contains("schrieb")) } }.coerceAtLeast(idx)
        val q = lines.drop(attrEnd + 1).map { it.trimStart().removePrefix(">").removePrefix(" ") }.joinToString("\n").trim()
        return Triple(head.ifEmpty { body.trim() }, q.take(400), who)
    }

    /** null = razgovor je u Smeću ili prazan. */
    fun conversation(acc: Account, th: JSONObject): Conversation? {
        val msgs = th.optJSONArray("messages") ?: return null
        val labels = mutableSetOf<String>()
        val out = mutableListOf<Message>()
        var subject = ""
        var bulk = false
        for (i in 0 until msgs.length()) {
            val m = msgs.getJSONObject(i)
            val ml = m.optJSONArray("labelIds")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            if ("TRASH" in ml) continue
            labels += ml
            val payload = m.getJSONObject("payload")
            val h = headers(payload)
            if (subject.isEmpty()) subject = h["subject"].orEmpty()
            val from = personOf(h["from"].orEmpty())
            val mine = from.email.equals(acc.email, true) || "SENT" in ml
            val to = (h["to"].orEmpty() + "," + h["cc"].orEmpty()).split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { personOf(it).email }
            if (!mine && (h.containsKey("list-unsubscribe") || h.containsKey("list-id") || h["precedence"]?.trim()?.lowercase() in setOf("bulk", "list", "junk"))) bulk = true
            val (text, quote, qFrom) = splitQuote(bodyOf(payload))
            out += Message(
                id = m.getString("id"), from = if (mine) from.copy(name = "Ja") else from, mine = mine, to = to,
                time = m.optString("internalDate").toLongOrNull() ?: 0L, body = text.ifEmpty { m.optString("snippet") },
                quote = quote, quoteFrom = qFrom, attachments = attachmentsOf(m.getString("id"), payload),
                rfcId = h["message-id"].orEmpty(), html = htmlOf(payload)
            )
        }
        if (out.isEmpty()) return null
        val custom = acc.folders.firstOrNull { it.rid in labels }
        val folder = when {
            "SPAM" in labels -> "spam"
            "INBOX" in labels -> "inbox"
            custom != null -> custom.id
            out.all { it.mine } -> "sent"
            else -> "archive"
        }
        val tid = th.getString("id")
        val others = out.filter { !it.mine }.map { it.from.email.lowercase() }.toSet() +
            out.flatMap { it.to }.map { it.lowercase() }.filter { it != acc.email.lowercase() }
        return Conversation(
            id = "${acc.id}:$tid", accountId = acc.id, subject = subject.ifBlank { t("(bez teme)") }, folder = folder,
            messages = out.sortedBy { it.time }, unread = "UNREAD" in labels, group = others.size > 1,
            remote = tid, hist = th.optString("historyId"),
            bulk = bulk || labels.any { it in setOf("CATEGORY_PROMOTIONS", "CATEGORY_UPDATES", "CATEGORY_SOCIAL", "CATEGORY_FORUMS") }
        )
    }
}

/** Sinkronizacija i slanje za Gmail račune. */
object MailSync {
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Nova mapa na poslužitelju i u računu. */
    suspend fun createFolder(ctx: Context, store: Store, accountId: String, name: String) = withContext(Dispatchers.IO) {
        val acc = store.value.accounts.find { it.id == accountId } ?: return@withContext
        val clean = name.trim()
        require(clean.isNotEmpty())
        if (acc.folders.any { it.name.equals(clean, true) }) return@withContext
        val rid = if (acc.isImap) ImapMail.createFolder(store, acc, clean) else GmailApi(token(ctx, store, acc)).createLabel(clean)
        store.updateAccount(acc.id) { it.copy(folders = it.folders + CustomFolder(clean, rid), pinnedFolders = it.pinnedFolders + "c:$clean") }
    }

    /** Preuzmi potpis iz Gmail postavki ako račun još nema svoj potpis. */
    suspend fun importSignature(ctx: Context, store: Store, accountId: String, force: Boolean = false): String? = withContext(Dispatchers.IO) {
        val acc = store.value.accounts.find { it.id == accountId } ?: return@withContext null
        if (acc.isImap || (!force && (acc.sigImported || acc.signature.isNotBlank()))) return@withContext null
        val sig = GmailApi(token(ctx, store, acc)).signature(acc.email)
        store.updateAccount(acc.id) { it.copy(sigImported = true, signature = if (sig.isNotBlank() && (force || it.signature.isBlank())) sig else it.signature) }
        sig
    }

    /** List-Unsubscribe zaglavlja zadnjeg dolaznog maila u razgovoru (dohvaćaju se s poslužitelja). */
    suspend fun unsubscribeInfo(ctx: Context, store: Store, c: Conversation): Map<String, String> = withContext(Dispatchers.IO) {
        val acc = store.value.accounts.find { it.id == c.accountId } ?: return@withContext emptyMap()
        val m = c.messages.lastOrNull { !it.mine } ?: return@withContext emptyMap()
        val names = listOf("List-Unsubscribe", "List-Unsubscribe-Post")
        if (acc.isImap) ImapMail.headers(store, acc, m.id, names) else GmailApi(token(ctx, store, acc)).headers(m.id, names)
    }

    /** Pristupni token Gmail računa (i za IMAP IDLE preko XOAUTH2). */
    fun gmailToken(ctx: Context, store: Store, acc: Account): String = token(ctx, store, acc)

    private fun token(ctx: Context, store: Store, acc: Account): String {
        val tok = runCatching {
            if (acc.auth == "browser") OAuthBrowser.accessToken(acc.email, Crypto.decrypt(acc.secret))
            else GoogleAuth.tokenBlocking(ctx, acc.email)
        }.getOrElse { throw IOException(t("Nema veze s Googleom"), it) }
        if (tok == null) {
            store.updateAccount(acc.id) { it.copy(needsAuth = true) }
            throw NeedsAuth(acc.email)
        }
        if (acc.needsAuth) store.updateAccount(acc.id) { it.copy(needsAuth = false) }
        return tok
    }

    /**
     * Preuzme zadnje razgovore iz Pristigle pošte, Poslanog i Neželjene pošte.
     * Vraća nove dolazne mailove (za obavijesti). Kod prve sinkronizacije računa ne vraća ništa.
     */
    suspend fun syncAccount(ctx: Context, store: Store, accountId: String): List<Pair<Conversation, Message>> = withContext(Dispatchers.IO) {
        val acc = store.value.accounts.find { it.id == accountId } ?: return@withContext emptyList()
        if (acc.isImap) return@withContext ImapMail.sync(store, acc.id)
        val api = GmailApi(token(ctx, store, acc))
        val ids = (api.threads("INBOX", 40) + api.threads("SENT", 15) + api.threads("SPAM", 10) +
            acc.folders.flatMap { f -> runCatching { api.threads(f.rid, 20) }.getOrDefault(emptyList()) }).distinctBy { it.first }
        val old = store.value.conversations.filter { it.accountId == acc.id }
        val oldByRemote = old.filter { it.remote.isNotEmpty() }.associateBy { it.remote }
        val known = old.flatMap { c -> c.messages.map { it.id } }.toSet()
        val firstSync = old.none { it.remote.isNotEmpty() }
        // Jednom nakon nadogradnje: ponovno pročitaj sve razgovore (oznaka obavijesti/newslettera).
        val prefs = ctx.getSharedPreferences("wemail_sync", Context.MODE_PRIVATE)
        val rescan = !prefs.getBoolean("bulk1_" + acc.id, false)
        // Do 8 razgovora istovremeno; nepromijenjeni (isti historyId) se ne preuzimaju ponovno.
        val gate = kotlinx.coroutines.sync.Semaphore(8)
        val fresh = kotlinx.coroutines.coroutineScope {
            ids.map { (id, hist) ->
                async {
                    val o = oldByRemote[id]
                    if (o != null && o.hist == hist && hist.isNotEmpty() && !rescan) o
                    else gate.withPermit { runCatching { GmailParse.conversation(acc, api.thread(id)) }.getOrNull() }
                }
            }.awaitAll().filterNotNull()
        }
        // Blokirani pošiljatelji: razgovor ide u Neželjenu poštu i na Gmailu.
        val blocked = store.value.settings.blocked.map { it.email.lowercase() }.toSet()
        val cleaned = fresh.map { c ->
            if (c.folder == "inbox" && (c.starter?.email?.lowercase() ?: "") in blocked) {
                runCatching { api.modify(c.remote, listOf("SPAM"), listOf("INBOX")) }
                c.copy(folder = "spam", unread = false)
            } else c
        }
        store.applySync(acc.id, cleaned)
        if (rescan) prefs.edit().putBoolean("bulk1_" + acc.id, true).apply()
        // Pravila samo za razgovore s novim dolaznim mailovima.
        val incoming = cleaned.filter { c -> c.messages.any { !it.mine && it.id !in known } }
        val silent = com.egredzija.wemail.data.Rules.apply(store, incoming.map { it.id })
        if (firstSync) emptyList()
        else incoming.filter { it.folder == "inbox" && it.unread && it.id !in silent }.flatMap { c -> c.messages.filter { !it.mine && it.id !in known }.map { c to it } }
    }

    /** Privitak za slanje: naziv, MIME vrsta i sadržaj. */
    class OutFile(val name: String, val mime: String, val bytes: ByteArray)

    /** Pročitaj privitke s telefona (content://). */
    fun readLocal(ctx: Context, atts: List<Attachment>): List<OutFile> = atts.filter { it.local.isNotEmpty() }.map { a ->
        val bytes = ctx.contentResolver.openInputStream(android.net.Uri.parse(a.local))?.use { it.readBytes() }
            ?: throw IOException(t("Privitak se ne može pročitati: {0}", a.name))
        OutFile(a.name, a.mime.ifEmpty { "application/octet-stream" }, bytes)
    }

    class Inline(val cid: String, val mime: String, val bytes: ByteArray)

    /** Slike ugrađene kao data: (npr. u potpisu) → ugrađeni dijelovi maila s cid: poveznicom (inače ih mnogi programi ne prikažu). */
    fun extractInline(html: String): Pair<String, List<Inline>> {
        val out = mutableListOf<Inline>()
        val re = Regex("src=([\"'])data:(image/[a-zA-Z0-9.+-]+);base64,([A-Za-z0-9+/=\\s]+)\\1")
        val res = re.replace(html) { m ->
            val cid = "wmimg${out.size}.${System.nanoTime()}@wemail"
            runCatching { out += Inline(cid, m.groupValues[2], Base64.decode(m.groupValues[3].replace(Regex("\\s"), ""), Base64.DEFAULT)) }
                .map { "src=\"cid:$cid\"" }.getOrDefault(m.value)
        }
        return res to out
    }

    private fun mime(from: String, to: List<String>, cc: List<String>, subject: String, body: String, replyTo: String?,
                     html0: String = "", files: List<OutFile> = emptyList()): ByteArray {
        val (html, inlines) = extractInline(html0)
        fun enc(s: String) = "=?UTF-8?B?" + Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP) + "?="
        fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.DEFAULT).replace("\n", "\r\n")
        if (html.isNotBlank() || files.isNotEmpty()) {
            val mixed = "wm_mix_" + System.nanoTime(); val alt = "wm_alt_" + System.nanoTime()
            val sb = StringBuilder()
            sb.append("From: ").append(from).append("\r\n")
            sb.append("To: ").append(to.joinToString(", ")).append("\r\n")
            if (cc.isNotEmpty()) sb.append("Cc: ").append(cc.joinToString(", ")).append("\r\n")
            sb.append("Subject: ").append(enc(subject)).append("\r\n")
            if (!replyTo.isNullOrEmpty()) sb.append("In-Reply-To: ").append(replyTo).append("\r\nReferences: ").append(replyTo).append("\r\n")
            sb.append("MIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=\"$mixed\"\r\n\r\n")
            sb.append("--$mixed\r\nContent-Type: multipart/alternative; boundary=\"$alt\"\r\n\r\n")
            sb.append("--$alt\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n").append(b64(body.toByteArray())).append("\r\n")
            if (html.isNotBlank() && inlines.isEmpty()) sb.append("--$alt\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n")
                .append(b64("<html><body>$html</body></html>".toByteArray())).append("\r\n")
            if (html.isNotBlank() && inlines.isNotEmpty()) {
                val rel = "wm_rel_" + System.nanoTime()
                sb.append("--$alt\r\nContent-Type: multipart/related; boundary=\"$rel\"\r\n\r\n")
                sb.append("--$rel\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n").append(b64("<html><body>$html</body></html>".toByteArray())).append("\r\n")
                inlines.forEach { i ->
                    sb.append("--$rel\r\nContent-Type: ${i.mime}\r\nContent-ID: <${i.cid}>\r\nContent-Disposition: inline\r\nContent-Transfer-Encoding: base64\r\n\r\n").append(b64(i.bytes)).append("\r\n")
                }
                sb.append("--$rel--\r\n")
            }
            sb.append("--$alt--\r\n")
            files.forEach { f ->
                sb.append("--$mixed\r\nContent-Type: ${f.mime}; name=\"${enc(f.name)}\"\r\nContent-Disposition: attachment; filename=\"${enc(f.name)}\"\r\n")
                sb.append("Content-Transfer-Encoding: base64\r\n\r\n").append(b64(f.bytes)).append("\r\n")
            }
            sb.append("--$mixed--\r\n")
            return sb.toString().toByteArray()
        }
        val sb = StringBuilder()
        sb.append("From: ").append(from).append("\r\n")
        sb.append("To: ").append(to.joinToString(", ")).append("\r\n")
        if (cc.isNotEmpty()) sb.append("Cc: ").append(cc.joinToString(", ")).append("\r\n")
        sb.append("Subject: ").append(enc(subject)).append("\r\n")
        if (!replyTo.isNullOrEmpty()) sb.append("In-Reply-To: ").append(replyTo).append("\r\nReferences: ").append(replyTo).append("\r\n")
        sb.append("MIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n")
        sb.append(Base64.encodeToString(body.toByteArray(), Base64.DEFAULT).replace("\n", "\r\n"))
        return sb.toString().toByteArray()
    }

    /** Šalje moju poruku [msgId] iz razgovora [convId]. Baca iznimku ako ne uspije. */
    suspend fun send(ctx: Context, store: Store, convId: String, msgId: String) = withContext(Dispatchers.IO) {
        val c = store.value.conversations.find { it.id == convId } ?: throw IOException(t("Razgovor ne postoji"))
        val m = c.messages.find { it.id == msgId } ?: throw IOException(t("Poruka ne postoji"))
        val acc = store.value.accounts.find { it.id == c.accountId } ?: throw IOException(t("Račun ne postoji"))
        val me = acc.email.lowercase()
        val earlier = c.messages.filter { it.id != msgId && it.status == "sent" }
        val explicit = m.to.flatMap { it.split(",", ";") }.map { it.trim() }.filter { it.contains("@") }
        val (to, cc, subject) = if (earlier.isEmpty()) {
            Triple(explicit, emptyList<String>(), c.subject)
        } else if (explicit.isNotEmpty() && explicit.size == m.to.size) {
            // Odgovor s ekrana za pisanje: primatelji kako su upisani (prvi u Za, ostali u Kopiju).
            Triple(explicit.take(1), explicit.drop(1), if (c.subject.startsWith("Re:", true)) c.subject else "Re: " + c.subject)
        } else {
            val lastIn = earlier.lastOrNull { !it.mine }
            val main = listOfNotNull(lastIn?.from?.email).ifEmpty { earlier.last().to.take(1) }
            val rest = (earlier.flatMap { it.to } + earlier.filter { !it.mine }.map { it.from.email })
                .filter { it.lowercase() != me && it.lowercase() !in main.map { x -> x.lowercase() } }.distinctBy { it.lowercase() }
            Triple(main, rest, if (c.subject.startsWith("Re:", true)) c.subject else "Re: " + c.subject)
        }
        if (to.isEmpty()) throw IOException(t("Nema primatelja"))
        val replyTo = earlier.lastOrNull { it.rfcId.isNotEmpty() }?.rfcId
        if (acc.isImap) {
            val rfc = ImapMail.send(store, acc, to, cc, subject, m.body, replyTo, m.html, readLocal(ctx, m.attachments))
            val root = c.remote.ifEmpty { rfc.trim().removePrefix("<").removeSuffix(">").lowercase() }
            store.updateConv(convId) { cv -> cv.copy(remote = root, messages = cv.messages.map { if (it.id == msgId) it.copy(status = "sent", to = to + cc, rfcId = rfc) else it }) }
            return@withContext msgId
        }
        val api = GmailApi(token(ctx, store, acc))
        val (newId, threadId) = api.send(mime(acc.email, to, cc, subject, m.body, replyTo, m.html, readLocal(ctx, m.attachments)), c.remote.ifEmpty { null })
        store.updateConv(convId) { cv ->
            cv.copy(remote = threadId, messages = cv.messages.map { if (it.id == msgId) it.copy(id = newId, status = "sent", to = to + cc) else it })
        }
        newId
    }

    /**
     * Pretraga na poslužitelju za odabrane račune. Pronađeni razgovori se dodaju u lokalni popis
     * (do sljedeće sinkronizacije) i vraćaju se njihovi id-jevi.
     */
    suspend fun searchServer(ctx: Context, store: Store, accountIds: List<String>, query: String, field: String,
                             unread: Boolean, withAtt: Boolean, days: Int, addrOnly: Boolean = false): List<String> = withContext(Dispatchers.IO) {
        val found = kotlinx.coroutines.coroutineScope {
            accountIds.map { id ->
                async {
                    val acc = store.value.accounts.find { it.id == id } ?: return@async emptyList()
                    runCatching {
                        if (acc.isImap) ImapMail.search(store, acc, query, field, unread, days, addrOnly)
                        else {
                            val api = GmailApi(token(ctx, store, acc))
                            val q = buildString {
                                val v = query.trim().replace("\"", "")
                                if (v.isNotEmpty()) append(if (addrOnly) "{from:($v) to:($v) cc:($v) bcc:($v)}" else v)
                                append(when (field) { "inbox" -> " in:inbox"; "sent" -> " in:sent"; "spam" -> " in:spam"; else -> " -in:trash in:anywhere" })
                                if (unread) append(" is:unread"); if (withAtt) append(" has:attachment"); if (days > 0) append(" newer_than:${days}d")
                            }.trim()
                            if (query.isBlank() && !unread && !withAtt && days <= 0 && field == "all") emptyList()
                            else api.search(q, 25).mapNotNull { tid -> runCatching { GmailParse.conversation(acc, api.thread(tid)) }.getOrNull() }
                        }
                    }.getOrElse { emptyList() }
                }
            }.awaitAll().flatten()
        }
        store.addSearchResults(found)
        val byRemote = store.value.conversations.associateBy { it.accountId + "|" + it.remote }
        found.mapNotNull { byRemote[it.accountId + "|" + it.remote]?.id }
    }

    /** Preuzme privitak u predmemoriju (jednom) i vrati datoteku. Blokirajuće, ne na glavnoj niti. */
    fun attachmentFile(ctx: Context, store: Store, accountId: String, a: Attachment): File {
        val acc = store.value.accounts.find { it.id == accountId } ?: throw IOException(t("Račun ne postoji"))
        val dir = File(ctx.cacheDir, "att/${a.remoteMsg.replace(Regex("[^A-Za-z0-9._-]"), "_")}").apply { mkdirs() }
        val f = File(dir, (a.cid.ifEmpty { "" } + a.name).replace(Regex("""[\\/:*?"<>|]"""), "_"))
        if (!f.exists() || f.length() == 0L) f.writeBytes(
            if (acc.isImap) ImapMail.attachment(store, acc, a) else GmailApi(token(ctx, store, acc)).attachment(a.remoteMsg, a.remoteId))
        return f
    }

    /** Preuzme privitak i otvori ga u vanjskoj aplikaciji. */
    fun openAttachment(ctx: Context, store: Store, accountId: String, a: Attachment) {
        Toast.makeText(ctx, t("Preuzimanje: {0}", a.name), Toast.LENGTH_SHORT).show()
        io.launch {
            val res = runCatching { attachmentFile(ctx, store, accountId, a) }
            withContext(Dispatchers.Main) {
                res.onSuccess { f ->
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mime.ifEmpty { "application/octet-stream" })
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { ctx.startActivity(Intent.createChooser(i, a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { Toast.makeText(ctx, t("Nema aplikacije za ovu datoteku"), Toast.LENGTH_SHORT).show() }
                }.onFailure { Toast.makeText(ctx, t("Preuzimanje nije uspjelo: {0}", it.message), Toast.LENGTH_LONG).show() }
            }
        }
    }

    /** Promjene iz aplikacije (pročitano, mape, brisanje) šalju se na Gmail u pozadini. */
    fun remote(ctx: Context, store: Store) = object : Remote {
        private fun acc(c: Conversation) = store.value.accounts.find { it.id == c.accountId }
        private fun run(c: Conversation, imap: (() -> Unit)? = null, f: (GmailApi) -> Unit) {
            if (c.remote.isEmpty()) return
            val acc = store.value.accounts.find { it.id == c.accountId } ?: return
            io.launch {
                runCatching { if (acc.isImap) imap?.invoke() else f(GmailApi(token(ctx, store, acc))) }.onFailure { e ->
                    withContext(Dispatchers.Main) { Toast.makeText(ctx, t("Gmail: {0}", e.message), Toast.LENGTH_SHORT).show() }
                }
            }
        }
        override fun read(c: Conversation, unread: Boolean) = run(c, { ImapMail.setSeen(store, c, !unread) }) { if (unread) it.modify(c.remote, listOf("UNREAD"), emptyList()) else it.modify(c.remote, emptyList(), listOf("UNREAD")) }
        override fun move(c: Conversation, folder: String) = run(c, { ImapMail.move(store, c, folder) }) {
            when (folder) {
                "inbox" -> it.modify(c.remote, listOf("INBOX"), listOf("SPAM"))
                "archive" -> it.modify(c.remote, emptyList(), listOf("INBOX", "SPAM"))
                "spam" -> it.modify(c.remote, listOf("SPAM"), listOf("INBOX"))
                else -> acc(c)?.folders?.find { f -> f.id == folder }?.let { f -> it.modify(c.remote, listOf(f.rid), listOf("INBOX", "SPAM")) }
            }
        }
        override fun trash(c: Conversation) = run(c, { ImapMail.trash(store, c) }) { it.trash(c.remote) }
        override fun untrash(c: Conversation) = run(c, { ImapMail.untrash(store, c) }) { it.untrash(c.remote) }
    }
}
