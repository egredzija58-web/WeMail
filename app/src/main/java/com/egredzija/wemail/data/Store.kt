package com.egredzija.wemail.data

import android.content.Context
import com.egredzija.wemail.i18n.I18n
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

data class AppState(
    val accounts: List<Account> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    val settings: Settings = Settings()
)

/** Promjene koje treba poslati na poslužitelj (Gmail). Store ih samo javlja. */
interface Remote {
    fun read(c: Conversation, unread: Boolean)
    fun move(c: Conversation, folder: String)
    fun trash(c: Conversation)
    fun untrash(c: Conversation)
}

/**
 * Sve stanje aplikacije u jednoj JSON datoteci (lokalna kopija zadnjih mailova).
 * Promjene se odmah vide u aplikaciji, a [remote] ih šalje na poslužitelj.
 */
class Store(context: Context) {
    var remote: Remote? = null
    private val file = File(context.filesDir, "wemail.json")
    private val io = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(load().also { I18n.lang = it.settings.lang })
    val state: StateFlow<AppState> = _state.asStateFlow()
    val value: AppState get() = _state.value

    @Synchronized
    fun update(f: (AppState) -> AppState) {
        val next = f(_state.value)
        I18n.lang = next.settings.lang
        _state.value = next
        val json = encode(next).toString()
        io.execute { runCatching { file.writeText(json) } }
    }

    // ---- računi ----

    fun addAccount(name: String, email: String, provider: Provider, color: Long, setup: (Account) -> Account = { it }): Account? {
        if (value.accounts.any { it.email.equals(email.trim(), true) }) return null
        val acc = setup(Account(UUID.randomUUID().toString().take(8), name.ifBlank { provider.label }, email.trim(), provider, color))
        update { s -> s.copy(accounts = s.accounts + acc) }
        return acc
    }

    fun updateAccount(id: String, f: (Account) -> Account) =
        update { s -> s.copy(accounts = s.accounts.map { if (it.id == id) f(it) else it }) }

    fun removeAccount(id: String) =
        update { s -> s.copy(accounts = s.accounts.filter { it.id != id }, conversations = s.conversations.filter { it.accountId != id }) }

    fun moveAccount(id: String, delta: Int) = update { s ->
        val list = s.accounts.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) s else {
            val a = list.removeAt(i); list.add(j, a); s.copy(accounts = list)
        }
    }

    // ---- razgovori ----

    fun updateConv(id: String, f: (Conversation) -> Conversation) =
        update { s -> s.copy(conversations = s.conversations.map { if (it.id == id) f(it) else it }) }

    /** Makne razgovor samo s telefona (npr. skicu koja je poslana ili ponovno spremljena). */
    fun dropConv(id: String) = update { s -> s.copy(conversations = s.conversations.filter { it.id != id }) }

    /** Spremi nedovršen mail kao skicu u Arhivu (samo na telefonu). */
    fun saveDraft(accountId: String, to: String, subject: String, body: String, html: String, atts: List<Attachment>, draftFor: String?): String? {
        val acc = value.accounts.find { it.id == accountId } ?: return null
        val me = Person("Ja", acc.email, 0xFF3584E4)
        val msg = Message(UUID.randomUUID().toString(), me, true, to.split(",").map { it.trim() }.filter { it.isNotEmpty() }, System.currentTimeMillis(), body,
            status = "draft", html = html, attachments = atts)
        val conv = Conversation(UUID.randomUUID().toString(), accountId, subject.ifBlank { "(bez teme)" }, "archive", listOf(msg), unread = false,
            draft = true, draftFor = draftFor ?: "")
        update { s -> s.copy(conversations = listOf(conv) + s.conversations) }
        return conv.id
    }

    fun deleteConv(id: String): Conversation? {
        val c = value.conversations.find { it.id == id } ?: return null
        update { s -> s.copy(conversations = s.conversations.filter { it.id != id }) }
        remote?.trash(c)
        return c
    }

    /** Premjesti razgovor u drugu mapu. Izvan Pristigle pošte ne ostaje prikvačen. */
    fun moveConv(id: String, folder: String) {
        val c = value.conversations.find { it.id == id } ?: return
        updateConv(id) { it.copy(folder = folder, pinned = if (folder == "inbox") it.pinned else false) }
        remote?.move(c, folder)
    }

    /** Nepročitan ide na vrh Novih, pročitan na vrh Pročitanih. */
    fun setUnread(id: String, unread: Boolean) {
        val c = value.conversations.find { it.id == id } ?: return
        update { s -> s.copy(conversations = listOf(c.copy(unread = unread)) + s.conversations.filter { it.id != id }) }
        remote?.read(c, unread)
    }

    fun isBlocked(email: String) = value.settings.blocked.any { it.email.equals(email, true) }

    /** Blokira pošiljatelja: ide na popis u postavkama, a razgovori koje je on započeo idu u Neželjenu poštu. */
    fun block(p: Person) {
        value.conversations.filter { it.folder == "inbox" && it.starter?.email.equals(p.email, true) }.forEach { remote?.move(it, "spam") }
        update { s -> if (s.settings.blocked.any { it.email.equals(p.email, true) }) s
        else s.copy(
            settings = s.settings.copy(blocked = s.settings.blocked + Blocked(p.email, p.name, System.currentTimeMillis())),
            conversations = s.conversations.map { c ->
                if (c.folder == "inbox" && c.starter?.email.equals(p.email, true)) c.copy(folder = "spam", unread = false, pinned = false) else c
            }
        ) }
    }

    /** Odblokira pošiljatelja i vrati njegove razgovore iz Neželjene pošte u Pristiglu. */
    fun unblock(email: String) {
        value.conversations.filter { it.folder == "spam" && it.starter?.email.equals(email, true) == true }.forEach { remote?.move(it, "inbox") }
        update { s -> s.copy(
            settings = s.settings.copy(blocked = s.settings.blocked.filter { !it.email.equals(email, true) }),
            conversations = s.conversations.map { c ->
                if (c.folder == "spam" && c.starter?.email.equals(email, true) == true) c.copy(folder = "inbox") else c
            }
        ) }
    }

    /** Rezultati pretrage na poslužitelju: dodaj razgovore koji još nisu u popisu (ostaju do sljedeće sinkronizacije). */
    fun addSearchResults(list: List<Conversation>) = update { s ->
        val have = s.conversations.map { it.accountId + "|" + it.remote }.toSet()
        s.copy(conversations = s.conversations + list.filter { (it.accountId + "|" + it.remote) !in have }.distinctBy { it.accountId + "|" + it.remote })
    }

    fun restoreConv(c: Conversation) {
        update { s -> s.copy(conversations = listOf(c) + s.conversations.filter { it.id != c.id }) }
        remote?.untrash(c)
    }

    /**
     * Rezultat sinkronizacije jednog računa. Lokalne oznake (prikvačeno, utišano, sjenčanje)
     * ostaju, a moji mailovi koji se još šalju ili nisu poslani se ne gube.
     */
    fun applySync(accountId: String, fresh: List<Conversation>) = update { s ->
        val old = s.conversations.filter { it.accountId == accountId }
        val byRemote = old.filter { it.remote.isNotEmpty() }.associateBy { it.remote }
        val merged = fresh.map { f ->
            val o = byRemote[f.remote] ?: return@map f
            val ids = f.messages.map { it.id }.toSet()
            val rfcs = f.messages.map { it.rfcId }.toSet()
            // Moji mailovi koji se još šalju, nisu poslani, ili su poslani SMTP-om a poslužitelj ih još nije spremio u Poslano.
            val pending = o.messages.filter { it.mine && it.id !in ids && (it.status != "sent" || (it.rfcId.isNotEmpty() && it.rfcId !in rfcs && System.currentTimeMillis() - it.time < 2 * 86_400_000L)) }
            f.copy(id = o.id, pinned = o.pinned && f.folder == "inbox", muted = o.muted, shade = o.shade,
                messages = (f.messages + pending).sortedBy { it.time })
        }
        val freshRemotes = fresh.map { it.remote }.toSet()
        // Novi razgovori koji još nisu otišli (nemaju Gmail id) ostaju.
        val localOnly = old.filter { it.remote.isEmpty() || (it.remote !in freshRemotes && it.messages.any { m -> m.mine && m.status != "sent" }) }
        val others = s.conversations.filter { it.accountId != accountId }
        // Redoslijed: najnoviji prvi (lista se ionako dijeli na Nepročitane i Pročitane).
        val all = (merged + localOnly).sortedByDescending { it.last.time }
        s.copy(conversations = all + others)
    }

    /** Vraća id nove poruke (status „sending”). */
    fun reply(convId: String, text: String, html: String = "", atts: List<Attachment> = emptyList(), to: List<String>? = null): String? {
        val conv = value.conversations.find { it.id == convId } ?: return null
        val acc = value.accounts.find { it.id == conv.accountId } ?: return null
        val me = Person("Ja", acc.email, 0xFF3584E4)
        val others = conv.participants.filter { it.email != acc.email }.map { it.name }
        // to = izričiti primatelji (adrese) iz ekrana za pisanje; inače odgovor svima.
        val msg = Message(UUID.randomUUID().toString(), me, true, to ?: others, System.currentTimeMillis(), text, status = "sending", html = html, attachments = atts)
        update { s ->
            val updated = conv.copy(messages = conv.messages + msg, unread = false)
            s.copy(conversations = listOf(updated) + s.conversations.filter { it.id != convId })
        }
        return msg.id
    }

    /** Vraća (id razgovora, id poruke). */
    fun newConversation(accountId: String, to: String, subject: String, body: String, html: String = "", atts: List<Attachment> = emptyList()): Pair<String, String>? {
        val acc = value.accounts.find { it.id == accountId } ?: return null
        val me = Person("Ja", acc.email, 0xFF3584E4)
        val msg = Message(UUID.randomUUID().toString(), me, true, listOf(to), System.currentTimeMillis(), body, status = "sending", html = html, attachments = atts)
        val conv = Conversation(UUID.randomUUID().toString(), accountId, subject.ifBlank { "(bez teme)" }, "sent", listOf(msg), unread = false)
        update { s -> s.copy(conversations = listOf(conv) + s.conversations) }
        return conv.id to msg.id
    }

    fun setStatus(convId: String, msgId: String, status: String) =
        updateConv(convId) { c -> c.copy(messages = c.messages.map { if (it.id == msgId) it.copy(status = status) else it }) }

    /** Poništeno slanje: makni poruku; ako je bila jedina, makni cijeli razgovor. */
    fun removeMsg(convId: String, msgId: String) = update { s ->
        val c = s.conversations.find { it.id == convId } ?: return@update s
        val rest = c.messages.filter { it.id != msgId }
        s.copy(conversations = if (rest.isEmpty()) s.conversations.filter { it.id != convId } else s.conversations.map { if (it.id == convId) c.copy(messages = rest) else it })
    }

    /** Otvoreni razgovor postaje pročitan i ide na vrh pročitanih (zadnji pročitani je prvi). */
    fun markRead(id: String) {
        val c = value.conversations.find { it.id == id } ?: return
        update { s -> s.copy(conversations = listOf(c.copy(unread = false)) + s.conversations.filter { it.id != id }) }
        if (c.unread) remote?.read(c, false)
    }

    fun settings(f: (Settings) -> Settings) = update { s -> s.copy(settings = f(s.settings)) }

    fun resetSettings() = update { s ->
        s.copy(settings = Settings(blocked = s.settings.blocked, lang = s.settings.lang, onboarded = true), accounts = s.accounts.mapIndexed { i, a ->
            a.copy(notif = NotifMode.SYSTEM, color = ACCOUNT_COLORS[i % ACCOUNT_COLORS.size], pinnedFolders = setOf("inbox"))
        })
    }

    // ---- JSON ----

    private fun load(): AppState = runCatching {
        if (!file.exists()) AppState() else decode(JSONObject(file.readText()))
    }.getOrElse { AppState() }

    private fun encode(s: AppState) = JSONObject().apply {
        put("accounts", JSONArray().apply { s.accounts.forEach { put(encAcc(it)) } })
        put("conversations", JSONArray().apply { s.conversations.forEach { put(encConv(it)) } })
        put("settings", encSettings(s.settings))
    }

    private fun decode(o: JSONObject) = AppState(
        accounts = o.optJSONArray("accounts").objs().map(::decAcc),
        conversations = o.optJSONArray("conversations").objs().map(::decConv),
        settings = o.optJSONObject("settings")?.let(::decSettings) ?: Settings()
    )

    private fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
    private fun JSONArray?.strs(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

    private fun encAcc(a: Account) = JSONObject().put("id", a.id).put("name", a.name).put("email", a.email)
        .put("provider", a.provider.name).put("color", a.color).put("notif", a.notif.name)
        .put("pinned", JSONArray(a.pinnedFolders.toList())).put("fOpen", a.foldersOpen).put("reauth", a.needsAuth)
        .put("auth", a.auth).put("iHost", a.imapHost).put("iPort", a.imapPort).put("sHost", a.smtpHost).put("sPort", a.smtpPort)
        .put("user", a.user).put("secret", a.secret).put("sig", a.signature).put("sigImp", a.sigImported)
        .put("folders", JSONArray().apply { a.folders.forEach { put(JSONObject().put("n", it.name).put("r", it.rid)) } })

    private fun decAcc(o: JSONObject) = Account(
        o.getString("id"), o.getString("name"), o.getString("email"),
        runCatching { Provider.valueOf(o.getString("provider")) }.getOrDefault(Provider.IMAP),
        o.getLong("color"), runCatching { NotifMode.valueOf(o.getString("notif")) }.getOrDefault(NotifMode.SYSTEM),
        o.optJSONArray("pinned").strs().toSet(),
        o.optBoolean("fOpen", true),
        o.optBoolean("reauth"),
        o.optString("auth", "gis"), o.optString("iHost"), o.optInt("iPort", 993), o.optString("sHost"), o.optInt("sPort", 465),
        o.optString("user"), o.optString("secret"), o.optString("sig"), o.optBoolean("sigImp"),
        o.optJSONArray("folders").objs().map { CustomFolder(it.getString("n"), it.optString("r")) }
    )

    private fun encPerson(p: Person) = JSONObject().put("n", p.name).put("e", p.email).put("c", p.color)
    private fun decPerson(o: JSONObject) = Person(o.getString("n"), o.getString("e"), o.getLong("c"))

    private fun encAtt(a: Attachment) = JSONObject().put("n", a.name).put("k", a.kind.name).put("s", a.size)
        .put("c1", a.c1).put("c2", a.c2).put("p", JSONArray(a.pages)).put("d", a.duration)
        .put("rm", a.remoteMsg).put("ri", a.remoteId).put("mime", a.mime).put("cid", a.cid).put("local", a.local)

    private fun decAtt(o: JSONObject) = Attachment(o.getString("n"), runCatching { AttKind.valueOf(o.getString("k")) }.getOrDefault(AttKind.FILE), o.getString("s"),
        o.optLong("c1", 0xFF99C1F1), o.optLong("c2", 0xFF26A269), o.optJSONArray("p").strs(), o.optString("d"),
        o.optString("rm"), o.optString("ri"), o.optString("mime"), o.optString("cid"), o.optString("local"))

    private fun encMsg(m: Message) = JSONObject().put("id", m.id).put("from", encPerson(m.from)).put("mine", m.mine)
        .put("to", JSONArray(m.to)).put("t", m.time).put("b", m.body).put("sig", m.signature)
        .put("q", m.quote).put("qf", m.quoteFrom).put("att", JSONArray().apply { m.attachments.forEach { put(encAtt(it)) } }).put("st", m.status).put("rfc", m.rfcId).put("html", m.html)

    private fun decMsg(o: JSONObject) = Message(o.getString("id"), decPerson(o.getJSONObject("from")), o.optBoolean("mine"),
        o.optJSONArray("to").strs(), o.getLong("t"), o.getString("b"), o.optString("sig"), o.optString("q"), o.optString("qf"),
        o.optJSONArray("att").objs().map(::decAtt), o.optString("st", "sent").let { if (it == "sending") "failed" else it }, o.optString("rfc"), o.optString("html"))

    /**
     * Sigurnosna kopija: postavke, pravila, računi (bez lozinki i tokena), potpisi, skice
     * i oznake razgovora (prikvačeno, utišano, sjenčanje). Mailovi se ne spremaju, oni su na poslužitelju.
     */
    fun exportBackup(): String {
        val s = value
        return JSONObject().put("app", "WeMail").put("v", 1).put("time", System.currentTimeMillis())
            .put("settings", encSettings(s.settings))
            .put("accounts", JSONArray().apply { s.accounts.forEach { put(encAcc(it.copy(secret = "")).put("reauth", true)) } })
            .put("drafts", JSONArray().apply { s.conversations.filter { it.draft }.forEach { put(encConv(it)) } })
            .put("marks", JSONArray().apply {
                s.conversations.filter { it.pinned || it.muted || it.shade != null }.forEach { c ->
                    put(JSONObject().put("id", c.id).put("pinned", c.pinned).put("muted", c.muted).put("shade", c.shade ?: JSONObject.NULL))
                }
            }).toString(1)
    }

    /** Vraća broj vraćenih računa. Postojeći računi (ista adresa) zadrže svoju prijavu. */
    fun importBackup(json: String): Int {
        val o = JSONObject(json)
        require(o.optString("app") == "WeMail") { "Nije WeMail kopija" }
        val settings = decSettings(o.getJSONObject("settings"))
        val accs = o.optJSONArray("accounts").objs().map { decAcc(it) }
        val drafts = o.optJSONArray("drafts").objs().map { decConv(it) }
        val marks = o.optJSONArray("marks").objs().associateBy { it.getString("id") }
        var added = 0
        update { st ->
            val merged = st.accounts.map { a -> accs.find { it.email.equals(a.email, true) }?.let { b ->
                a.copy(name = b.name, color = b.color, notif = b.notif, pinnedFolders = b.pinnedFolders, signature = b.signature.ifBlank { a.signature })
            } ?: a } + accs.filter { b -> st.accounts.none { it.email.equals(b.email, true) } }.also { added = it.size }
            val convs = st.conversations.map { c -> marks[c.id]?.let { m ->
                c.copy(pinned = m.optBoolean("pinned"), muted = m.optBoolean("muted"), shade = if (m.isNull("shade")) null else m.getLong("shade"))
            } ?: c } + drafts.filter { d -> st.conversations.none { it.id == d.id } }
            st.copy(settings = settings, accounts = merged, conversations = convs)
        }
        return added
    }

    private fun encConv(c: Conversation) = JSONObject().put("id", c.id).put("acc", c.accountId).put("subj", c.subject)
        .put("folder", c.folder).put("unread", c.unread).put("pinned", c.pinned).put("muted", c.muted)
        .put("shade", c.shade ?: JSONObject.NULL).put("group", c.group).put("remote", c.remote).put("hist", c.hist)
        .put("draft", c.draft).put("draftFor", c.draftFor).put("bulk", c.bulk)
        .put("msgs", JSONArray().apply { c.messages.forEach { put(encMsg(it)) } })

    private fun decConv(o: JSONObject) = Conversation(o.getString("id"), o.getString("acc"), o.getString("subj"),
        o.optString("folder", "inbox"), o.getJSONArray("msgs").objs().map(::decMsg), o.optBoolean("unread"),
        o.optBoolean("pinned"), o.optBoolean("muted"), if (o.isNull("shade")) null else o.optLong("shade"), o.optBoolean("group"),
        o.optString("remote"), o.optString("hist"), o.optBoolean("draft"), o.optString("draftFor"), o.optBoolean("bulk"))

    private fun encSettings(s: Settings) = JSONObject().put("family", s.family.name).put("mode", s.mode.name).put("accent", s.accent)
        .put("lStyle", s.list.style).put("lGap", s.list.gap).put("lDiv", s.list.divider).put("lIcon", s.list.iconSize).put("lShape", s.list.iconShape).put("lText", s.list.textSize)
        .put("syncOnLaunch", s.syncOnLaunch).put("syncMinutes", s.syncMinutes)
        .put("night", s.nightEnabled).put("nightFrom", s.nightFrom).put("nightTo", s.nightTo).put("allTab", s.allTabName)
        .put("threadView", s.threadView).put("lang", s.lang).put("autoUpdate", s.autoUpdate).put("sort", s.sort).put("mailWeb", s.mailWeb).put("batteryAsked", s.batteryAsked).put("newestFirst", s.newestFirst).put("drawerSide", s.drawerSide)
        .put("instant", s.instant).put("groupBulk", s.groupBulk)
        .put("showInbox", s.showInbox).put("showPinned", s.showPinned).put("showBulk", s.showBulk)
        .put("onboarded", s.onboarded).put("layerAnim", s.layerAnim).put("layerAnimMs", s.layerAnimMs).put("inboxAt", s.inboxHiddenAt).put("pinnedAt", s.pinnedHiddenAt).put("bulkAt", s.bulkHiddenAt)
        .put("rules", JSONArray().apply { s.rules.forEach { r -> put(JSONObject().put("id", r.id).put("f", r.field).put("t", r.text).put("a", r.action).put("on", r.on).apply { r.shade?.let { put("sh", it) } }) } })
        .put("blocked", JSONArray().apply { s.blocked.forEach { put(JSONObject().put("e", it.email).put("n", it.name).put("t", it.time)) } })

    private fun decSettings(o: JSONObject) = Settings(
        runCatching { ThemeFamily.valueOf(o.getString("family")) }.getOrDefault(ThemeFamily.ORANGE_EGRO),
        runCatching { ThemeMode.valueOf(o.getString("mode")) }.getOrDefault(ThemeMode.SYSTEM),
        o.optString("accent", "ubuntu"),
        ListLook(o.optString("lStyle", "standard"), o.optString("lGap", "none"), o.optString("lDiv", "line"),
            o.optString("lIcon", "medium"), o.optString("lShape", "circle"), o.optString("lText", "medium")),
        o.optBoolean("syncOnLaunch", true), o.optInt("syncMinutes", 30),
        o.optBoolean("night"), o.optInt("nightFrom", 22 * 60), o.optInt("nightTo", 7 * 60), o.optString("allTab", "Svi"),
        threadView = o.optString("threadView", "default"),
        lang = o.optString("lang", "hr"),
        autoUpdate = o.optBoolean("autoUpdate", true),
        sort = o.optString("sort", "time"),
        mailWeb = o.optBoolean("mailWeb", true),
        batteryAsked = o.optBoolean("batteryAsked", false),
        newestFirst = o.optBoolean("newestFirst", true),
        drawerSide = o.optString("drawerSide", "right"),
        instant = o.optBoolean("instant", true),
        groupBulk = o.optBoolean("groupBulk", true),
        showInbox = o.optBoolean("showInbox", true), showPinned = o.optBoolean("showPinned", true), showBulk = o.optBoolean("showBulk", true),
        onboarded = o.optBoolean("onboarded", false),
        layerAnim = o.optBoolean("layerAnim", true),
        layerAnimMs = o.optInt("layerAnimMs", 500).coerceIn(0, 2000),
        inboxHiddenAt = o.optLong("inboxAt"), pinnedHiddenAt = o.optLong("pinnedAt"), bulkHiddenAt = o.optLong("bulkAt"),
        rules = o.optJSONArray("rules").objs().map { Rule(it.getString("id"), it.optString("f", "from"), it.optString("t"), it.optString("a", "archive"),
            if (it.has("sh")) it.getLong("sh") else null, it.optBoolean("on", true)) },
        blocked = o.optJSONArray("blocked").objs().map { Blocked(it.getString("e"), it.optString("n"), it.optLong("t")) }
    )
}
