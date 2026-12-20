package com.egredzija.wemail.mail

import android.content.Context
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.AttKind
import com.egredzija.wemail.data.Attachment
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Message
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.i18n.t
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import java.io.IOException
import java.security.MessageDigest
import java.util.Date
import java.util.Properties
import javax.mail.AuthenticationFailedException
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeUtility
import javax.mail.search.MessageIDTerm

/**
 * IMAP (čitanje) i SMTP (slanje) za Yahoo, Outlook i druge poslužitelje.
 * Id poruke je "mapa#UID"; razgovori se slažu po prvom Message-ID-u iz References / In-Reply-To.
 */
object ImapMail {
    private const val SEP = '#'

    private fun proto(acc: Account) = if (acc.imapPort == 143) "imap" else "imaps"

    private fun props(acc: Account) = Properties().apply {
        put("mail.store.protocol", proto(acc))
        // Port 143: obična veza koja se odmah prebacuje na TLS (STARTTLS je obavezan).
        put("mail.imap.host", acc.imapHost); put("mail.imap.port", acc.imapPort.toString())
        put("mail.imap.starttls.enable", "true"); put("mail.imap.starttls.required", "true"); put("mail.imap.ssl.checkserveridentity", "true")
        put("mail.imap.connectiontimeout", "20000"); put("mail.imap.timeout", "30000")
        put("mail.imaps.host", acc.imapHost); put("mail.imaps.port", acc.imapPort.toString())
        put("mail.imaps.ssl.enable", "true"); put("mail.imaps.ssl.checkserveridentity", "true")
        put("mail.imaps.connectiontimeout", "20000"); put("mail.imaps.timeout", "30000")
        put("mail.smtp.host", acc.smtpHost); put("mail.smtp.port", acc.smtpPort.toString()); put("mail.smtp.auth", "true")
        put("mail.smtp.connectiontimeout", "20000"); put("mail.smtp.timeout", "30000")
        if (acc.smtpPort == 465) { put("mail.smtp.ssl.enable", "true"); put("mail.smtp.ssl.checkserveridentity", "true") }
        else { put("mail.smtp.starttls.enable", "true"); put("mail.smtp.starttls.required", "true") }
        // Microsoft račun: prijava tokenom (XOAUTH2) umjesto lozinke.
        if (acc.auth == "ms") {
            put("mail.imap.auth.mechanisms", "XOAUTH2"); put("mail.imaps.auth.mechanisms", "XOAUTH2"); put("mail.smtp.auth.mechanisms", "XOAUTH2")
            put("mail.imap.auth.login.disable", "true"); put("mail.imaps.auth.login.disable", "true"); put("mail.imap.auth.plain.disable", "true"); put("mail.imaps.auth.plain.disable", "true")
        }
    }

    /** Lozinka ili, za Microsoft račun, svjež pristupni token. */
    /** Za stalnu vezu (IDLE): korisničko ime i lozinka/token računa. */
    fun credentials(store: Store, acc: Account): Pair<String, String> = user(acc) to pass(store, acc)

    private fun pass(store: Store?, acc: Account): String {
        if (acc.auth != "ms") return Crypto.decrypt(acc.secret)
        return MsOAuth.accessToken(acc.email, Crypto.decrypt(acc.secret)) { nr ->
            store?.updateAccount(acc.id) { it.copy(secret = Crypto.encrypt(nr)) }
        } ?: run { store?.updateAccount(acc.id) { it.copy(needsAuth = true) }; throw NeedsAuth(acc.email) }
    }

    private fun session(acc: Account) = Session.getInstance(props(acc))
    private fun user(acc: Account) = acc.user.ifBlank { acc.email }

    private fun <T> withStore(store: Store?, acc: Account, block: (IMAPStore) -> T): T {
        val s = session(acc).getStore(proto(acc)) as IMAPStore
        try {
            s.connect(acc.imapHost, acc.imapPort, user(acc), pass(store, acc))
        } catch (e: AuthenticationFailedException) {
            store?.updateAccount(acc.id) { it.copy(needsAuth = true) }
            throw NeedsAuth(acc.email)
        }
        if (acc.needsAuth) store?.updateAccount(acc.id) { it.copy(needsAuth = false) }
        try { return block(s) } finally { runCatching { s.close() } }
    }

    /** Provjera prijave pri dodavanju računa (IMAP i SMTP). Baca iznimku s porukom ako ne radi. */
    fun test(acc: Account) {
        withStore(null, acc) { it.getFolder("INBOX").exists() }
        session(acc).getTransport("smtp").use { tr -> tr.connect(acc.smtpHost, acc.smtpPort, user(acc), pass(null, acc)) }
    }

    /** Uloge mapa: inbox, sent, spam, trash, archive → stvarni nazivi na poslužitelju. */
    private fun roles(s: IMAPStore): Map<String, String> {
        val all = s.defaultFolder.list("*").filterIsInstance<IMAPFolder>()
        val out = mutableMapOf("inbox" to "INBOX")
        fun byAttr(a: String) = all.firstOrNull { f -> f.attributes.any { it.equals(a, true) } }?.fullName
        fun byName(vararg n: String) = all.firstOrNull { f -> n.any { f.name.equals(it, true) || f.fullName.equals(it, true) } }?.fullName
        (byAttr("\\Sent") ?: byName("Sent", "Sent Items", "Sent Messages", "Poslano", "Poslana pošta", "[Gmail]/Sent Mail"))?.let { out["sent"] = it }
        (byAttr("\\Junk") ?: byName("Junk", "Spam", "Bulk", "Bulk Mail", "Junk Email", "Neželjena pošta"))?.let { out["spam"] = it }
        (byAttr("\\Trash") ?: byName("Trash", "Deleted", "Deleted Items", "Deleted Messages", "Smeće", "Otpad"))?.let { out["trash"] = it }
        (byAttr("\\Archive") ?: byName("Archive", "Arhiva", "All Mail"))?.let { out["archive"] = it }
        return out
    }

    private fun normId(s: String?) = s?.trim()?.removePrefix("<")?.removeSuffix(">")?.lowercase().orEmpty()

    private fun rootOf(m: MimeMessage): String {
        val refs = m.getHeader("References", " ")?.split(Regex("\\s+"))?.filter { it.isNotBlank() }
        return normId(refs?.firstOrNull() ?: m.getHeader("In-Reply-To", null) ?: m.messageID ?: "${m.subject}|${m.sentDate}")
    }

    private fun textOf(p: Part, depth: Int = 0): Pair<String, Boolean>? {
        if (depth > 8) return null
        if (Part.ATTACHMENT.equals(p.disposition, true)) return null
        return when {
            p.isMimeType("text/plain") -> (p.content as? String ?: "") to false
            p.isMimeType("text/html") -> (p.content as? String ?: "") to true
            p.isMimeType("multipart/*") -> {
                val mp = p.content as Multipart
                val parts = (0 until mp.count).mapNotNull { textOf(mp.getBodyPart(it), depth + 1) }
                if (p.isMimeType("multipart/alternative")) parts.firstOrNull { !it.second } ?: parts.firstOrNull()
                else parts.firstOrNull { !it.second } ?: parts.firstOrNull()
            }
            else -> null
        }
    }

    private fun htmlOf(p: Part, depth: Int = 0): String {
        if (depth > 8 || Part.ATTACHMENT.equals(p.disposition, true)) return ""
        if (p.isMimeType("text/html")) return (p.content as? String ?: "").take(400_000)
        if (p.isMimeType("multipart/*")) {
            val mp = p.content as Multipart
            for (i in 0 until mp.count) htmlOf(mp.getBodyPart(i), depth + 1).let { if (it.isNotEmpty()) return it }
        }
        return ""
    }

    private fun attachmentsOf(id: String, p: Part, path: String, out: MutableList<Attachment>) {
        if (p.isMimeType("multipart/*")) {
            val mp = p.content as Multipart
            for (i in 0 until mp.count) attachmentsOf(id, mp.getBodyPart(i), if (path.isEmpty()) "$i" else "$path.$i", out)
            return
        }
        val cid = p.getHeader("Content-ID")?.firstOrNull()?.trim()?.removePrefix("<")?.removeSuffix(">").orEmpty()
        val mime = p.contentType.substringBefore(";").trim().lowercase()
        val name = p.fileName?.let { runCatching { MimeUtility.decodeText(it) }.getOrDefault(it) }
            ?: if (cid.isNotEmpty() && mime.startsWith("image/")) "image." + mime.substringAfter("/") else return
        if (p.isMimeType("text/plain") && !Part.ATTACHMENT.equals(p.disposition, true)) return
        val size = p.size.toLong().coerceAtLeast(0) * 3 / 4
        out += Attachment(name, kindOf(name, mime), human(size), remoteMsg = id, remoteId = path, mime = mime, cid = cid)
    }

    private fun kindOf(name: String, mime: String): AttKind {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            ext == "png" -> AttKind.PNG; mime.startsWith("image/") -> AttKind.IMAGE; mime.startsWith("video/") -> AttKind.VIDEO
            ext == "pdf" -> AttKind.PDF; ext in setOf("doc", "docx", "odt", "rtf", "txt") -> AttKind.DOC
            ext in setOf("xls", "xlsx", "ods", "csv") -> AttKind.SHEET; ext in setOf("zip", "rar", "7z", "gz") -> AttKind.ZIP
            else -> AttKind.FILE
        }
    }

    private fun human(b: Long) = when { b >= 1_048_576 -> String.format(java.util.Locale.ROOT, "%.1f MB", b / 1_048_576.0); b >= 1024 -> "${b / 1024} KB"; else -> "$b B" }

    private class Raw(val msg: Message, val root: String, val role: String, val seen: Boolean, val subject: String, val bulk: Boolean = false)

    /** Obavijest ili newsletter prema zaglavljima. */
    fun isBulkHeaders(m: javax.mail.Message): Boolean = runCatching {
        m.getHeader("List-Unsubscribe") != null || m.getHeader("List-Id") != null ||
            m.getHeader("Precedence")?.any { it.trim().lowercase() in setOf("bulk", "list", "junk") } == true
    }.getOrDefault(false)

    /** Sinkronizacija: zadnjih 40 iz Pristigle, 15 iz Poslanog, 10 iz Neželjene pošte. Vraća nove dolazne mailove. */
    fun sync(store: Store, accountId: String): List<Pair<Conversation, Message>> {
        val acc = store.value.accounts.find { it.id == accountId } ?: return emptyList()
        val old = store.value.conversations.filter { it.accountId == acc.id }
        val oldMsgs = old.flatMap { it.messages }.associateBy { it.id }
        val firstSync = old.none { it.remote.isNotEmpty() }
        val me = acc.email.lowercase()
        val raws = withStore(store, acc) { s ->
            val r = roles(s)
            (listOf("inbox" to 40, "sent" to 15, "spam" to 10) + acc.folders.map { it.id to 20 }).flatMap { (role, max) ->
                val name = (if (role.startsWith("c:")) acc.folders.find { it.id == role }?.rid else r[role]) ?: return@flatMap emptyList()
                val f = s.getFolder(name) as IMAPFolder
                if (!f.exists()) return@flatMap emptyList()
                f.open(Folder.READ_ONLY)
                try {
                    val n = f.messageCount
                    if (n == 0) return@flatMap emptyList()
                    val msgs = f.getMessages(maxOf(1, n - max + 1), n)
                    f.fetch(msgs, FetchProfile().apply { add(FetchProfile.Item.ENVELOPE); add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID); add("References"); add("In-Reply-To"); add("List-Unsubscribe"); add("List-Id"); add("Precedence") })
                    msgs.map { it as MimeMessage }.mapNotNull { m -> toRaw(f, name, m, role, acc, oldMsgs) }
                } finally { runCatching { f.close(false) } }
            }
        }
        val convs = group(acc, raws)
        val blocked = store.value.settings.blocked.map { it.email.lowercase() }.toSet()
        val cleaned = convs.map { c ->
            if (c.folder == "inbox" && (c.starter?.email?.lowercase() ?: "") in blocked) {
                runCatching { move(store, c, "spam") }; c.copy(folder = "spam", unread = false)
            } else c
        }
        val known = oldMsgs.keys
        store.applySync(acc.id, cleaned)
        val incoming = cleaned.filter { c -> c.messages.any { !it.mine && it.id !in known } }
        val silent = com.egredzija.wemail.data.Rules.apply(store, incoming.map { it.id })
        return if (firstSync) emptyList()
        else incoming.filter { it.folder == "inbox" && it.unread && it.id !in silent }.flatMap { c -> c.messages.filter { !it.mine && it.id !in known }.map { c to it } }
    }

    private fun toRaw(f: IMAPFolder, name: String, m: MimeMessage, role: String, acc: Account, oldMsgs: Map<String, Message>): Raw? = runCatching {
                            val id = "$name$SEP${f.getUID(m)}"
                            val from = (m.from?.firstOrNull() as? InternetAddress)
                            val fromEmail = from?.address.orEmpty()
                            val mine = fromEmail.equals(acc.email, true) || role == "sent"
                            val known = oldMsgs[id]
                            val msg = if (known != null) known else {
                                val (text, html) = textOf(m) ?: ("" to false)
                                val body = if (html) GmailParse.htmlToText(text) else text
                                val (head, quote, qFrom) = GmailParse.splitQuote(body)
                                val atts = mutableListOf<Attachment>().also { attachmentsOf(id, m, "", it) }
                                val rcpt: List<javax.mail.Address> = (m.getRecipients(javax.mail.Message.RecipientType.TO)?.toList() ?: emptyList()) +
                                    (m.getRecipients(javax.mail.Message.RecipientType.CC)?.toList() ?: emptyList())
                                val to = rcpt.mapNotNull { a -> (a as? InternetAddress)?.address }
                                Message(id, GmailParse.personOf(from?.toUnicodeString() ?: fromEmail).let { if (mine) it.copy(name = "Ja") else it }, mine, to,
                                    (m.sentDate ?: m.receivedDate ?: Date()).time, head.ifBlank { body.take(2000) },
                                    quote = quote, quoteFrom = qFrom, attachments = atts, rfcId = m.messageID.orEmpty(), html = htmlOf(m))
                            }
                            Raw(msg, rootOf(m), role, m.isSet(Flags.Flag.SEEN), m.subject.orEmpty(), !mine && isBulkHeaders(m))
                        }.getOrNull()

    private fun group(acc: Account, raws: List<Raw>): List<Conversation> {
        val me = acc.email.lowercase()
        return raws.groupBy { it.root }.map { (root, list) ->
            val msgs = list.map { it.msg }.distinctBy { it.rfcId.ifEmpty { it.id } }.sortedBy { it.time }
            val roles = list.map { it.role }.toSet()
            val folder = when { "inbox" in roles -> "inbox"; "spam" in roles -> "spam"; roles.any { it.startsWith("c:") } -> roles.first { it.startsWith("c:") }
                msgs.all { it.mine } -> "sent"; else -> "archive" }
            val others = msgs.filter { !it.mine }.map { it.from.email.lowercase() }.toSet() + msgs.flatMap { it.to }.map { it.lowercase() }.filter { it != me }
            val subject = list.minByOrNull { it.msg.time }?.subject?.ifBlank { null } ?: t("(bez teme)")
            Conversation(
                id = "${acc.id}:" + MessageDigest.getInstance("MD5").digest(root.toByteArray()).joinToString("") { "%02x".format(it) }.take(16),
                accountId = acc.id, subject = subject, folder = folder, messages = msgs,
                unread = list.any { it.role != "sent" && !it.seen }, group = others.size > 1, remote = root, bulk = list.any { it.bulk },
                hist = list.joinToString(",") { it.msg.id + (if (it.seen) "s" else "u") }.hashCode().toString()
            )
        }.sortedByDescending { it.last.time }
    }

    /** Pretraga na poslužitelju (Pristigla, Poslano, Arhiva): do 30 pogodaka po mapi. */
    fun search(store: Store, acc: Account, query: String, field: String, unread: Boolean, days: Int, addrOnly: Boolean = false): List<Conversation> {
        val oldMsgs = store.value.conversations.filter { it.accountId == acc.id }.flatMap { it.messages }.associateBy { it.id }
        val raws = withStore(store, acc) { s ->
            val r = roles(s)
            val terms = mutableListOf<javax.mail.search.SearchTerm>()
            if (query.isNotBlank()) {
                val addr = arrayOf<javax.mail.search.SearchTerm>(javax.mail.search.FromStringTerm(query),
                    javax.mail.search.RecipientStringTerm(javax.mail.Message.RecipientType.TO, query),
                    javax.mail.search.RecipientStringTerm(javax.mail.Message.RecipientType.CC, query))
                terms += if (addrOnly) javax.mail.search.OrTerm(addr)
                    else javax.mail.search.OrTerm(addr + arrayOf(javax.mail.search.SubjectTerm(query), javax.mail.search.BodyTerm(query)))
            }
            if (unread) terms += javax.mail.search.FlagTerm(Flags(Flags.Flag.SEEN), false)
            if (days > 0) terms += javax.mail.search.ReceivedDateTerm(javax.mail.search.ComparisonTerm.GE, Date(System.currentTimeMillis() - days * 86_400_000L))
            if (terms.isEmpty()) {
                if (field == "all") return@withStore emptyList<Raw>()
                terms += javax.mail.search.ReceivedDateTerm(javax.mail.search.ComparisonTerm.GE, Date(0))
            }
            val term = if (terms.size == 1) terms[0] else javax.mail.search.AndTerm(terms.toTypedArray())
            // Gdje tražiti: sve, primljeni, poslani ili spam.
            val folders = listOfNotNull("inbox" to "INBOX", r["sent"]?.let { "sent" to it }, r["archive"]?.let { "archive" to it }, r["spam"]?.let { "spam" to it })
            folders.filter { (role, _) -> when (field) { "inbox" -> role == "inbox"; "sent" -> role == "sent"; "spam" -> role == "spam"; else -> true } }.flatMap { (role, name) ->
                val f = s.getFolder(name) as IMAPFolder
                if (!f.exists()) return@flatMap emptyList()
                f.open(Folder.READ_ONLY)
                try {
                    val found = f.search(term).takeLast(30).toTypedArray()
                    f.fetch(found, FetchProfile().apply { add(FetchProfile.Item.ENVELOPE); add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID) })
                    found.map { it as MimeMessage }.mapNotNull { m -> toRaw(f, name, m, role, acc, oldMsgs) }
                } finally { runCatching { f.close(false) } }
            }
        }
        return group(acc, raws)
    }

    private fun splitId(id: String) = id.substringBeforeLast(SEP) to id.substringAfterLast(SEP).toLongOrNull()

    /** Za svaku mapu: otvori je i obradi poruke razgovora koje su u njoj. */
    private fun perFolder(store: Store, c: Conversation, filter: (String) -> Boolean, block: (IMAPStore, IMAPFolder, Array<javax.mail.Message>) -> Unit) {
        val acc = store.value.accounts.find { it.id == c.accountId } ?: return
        withStore(store, acc) { s ->
            c.messages.mapNotNull { m -> splitId(m.id).let { (f, uid) -> if (uid == null) null else f to uid } }
                .filter { filter(it.first) }.groupBy({ it.first }, { it.second }).forEach { (name, uids) ->
                    val f = s.getFolder(name) as IMAPFolder
                    f.open(Folder.READ_WRITE)
                    try {
                        val msgs = f.getMessagesByUID(uids.toLongArray()).filterNotNull().toTypedArray()
                        if (msgs.isNotEmpty()) block(s, f, msgs)
                    } finally { runCatching { f.close(true) } }
                }
        }
    }

    fun setSeen(store: Store, c: Conversation, seen: Boolean) =
        perFolder(store, c, { true }) { _, _, msgs -> msgs.forEach { it.setFlag(Flags.Flag.SEEN, seen) } }

    private fun moveTo(s: IMAPStore, f: IMAPFolder, msgs: Array<javax.mail.Message>, target: String) {
        val dest = s.getFolder(target)
        if (!dest.exists()) dest.create(Folder.HOLDS_MESSAGES)
        if (s.hasCapability("MOVE")) f.moveMessages(msgs, dest)
        else { f.copyMessages(msgs, dest); msgs.forEach { it.setFlag(Flags.Flag.DELETED, true) } }
    }

    fun move(store: Store, c: Conversation, folder: String) {
        perFolder(store, c, { true }) { s, f, msgs ->
            val r = roles(s)
            val target = when {
                folder == "inbox" -> "INBOX"; folder == "spam" -> r["spam"] ?: "Junk"
                folder.startsWith("c:") -> store.value.accounts.find { it.id == c.accountId }?.folders?.find { it.id == folder }?.rid ?: folder.removePrefix("c:")
                else -> r["archive"] ?: "Archive"
            }
            if (f.fullName == r["sent"] || f.fullName.equals(target, true)) return@perFolder
            moveTo(s, f, msgs, target)
        }
    }

    fun trash(store: Store, c: Conversation) {
        perFolder(store, c, { true }) { s, f, msgs ->
            val trash = roles(s)["trash"] ?: "Trash"
            if (f.fullName.equals(trash, true)) return@perFolder
            moveTo(s, f, msgs, trash)
        }
    }

    /** Poništeno brisanje: nađi poruke u Smeću po Message-ID-u i vrati ih u Pristiglu poštu. */
    fun untrash(store: Store, c: Conversation) {
        val acc = store.value.accounts.find { it.id == c.accountId } ?: return
        withStore(store, acc) { s ->
            val f = s.getFolder(roles(s)["trash"] ?: return@withStore) as IMAPFolder
            f.open(Folder.READ_WRITE)
            try {
                val found = c.messages.filter { !it.mine && it.rfcId.isNotEmpty() }.flatMap { m -> f.search(MessageIDTerm(m.rfcId)).toList() }.toTypedArray()
                if (found.isNotEmpty()) moveTo(s, f, found, "INBOX")
            } finally { runCatching { f.close(true) } }
        }
    }

    /** Šalje SMTP-om; kod vlastitog poslužitelja sprema kopiju u Poslano (Yahoo i Outlook to rade sami). */
    fun send(store: Store, acc: Account, to: List<String>, cc: List<String>, subject: String, body: String, replyTo: String?,
             html: String = "", files: List<MailSync.OutFile> = emptyList()): String {
        val sess = session(acc)
        val m = MimeMessage(sess)
        m.setFrom(InternetAddress(acc.email))
        m.setRecipients(javax.mail.Message.RecipientType.TO, to.joinToString(","))
        if (cc.isNotEmpty()) m.setRecipients(javax.mail.Message.RecipientType.CC, cc.joinToString(","))
        m.setSubject(subject, "UTF-8")
        if (!replyTo.isNullOrEmpty()) { m.setHeader("In-Reply-To", replyTo); m.setHeader("References", replyTo) }
        if (html.isBlank() && files.isEmpty()) m.setText(body, "UTF-8")
        else {
            val (cleanHtml, inlines) = MailSync.extractInline(html)
            val alt = javax.mail.internet.MimeMultipart("alternative").apply {
                addBodyPart(javax.mail.internet.MimeBodyPart().apply { setText(body, "UTF-8") })
                val htmlPart = javax.mail.internet.MimeBodyPart().apply { setContent("<html><body>$cleanHtml</body></html>", "text/html; charset=UTF-8") }
                if (cleanHtml.isNotBlank() && inlines.isEmpty()) addBodyPart(htmlPart)
                if (cleanHtml.isNotBlank() && inlines.isNotEmpty()) addBodyPart(javax.mail.internet.MimeBodyPart().apply {
                    setContent(javax.mail.internet.MimeMultipart("related").apply {
                        addBodyPart(htmlPart)
                        inlines.forEach { i -> addBodyPart(javax.mail.internet.MimeBodyPart().apply {
                            dataHandler = javax.activation.DataHandler(javax.mail.util.ByteArrayDataSource(i.bytes, i.mime))
                            setHeader("Content-ID", "<${i.cid}>"); disposition = Part.INLINE
                        }) }
                    })
                })
            }
            val mixed = javax.mail.internet.MimeMultipart("mixed")
            mixed.addBodyPart(javax.mail.internet.MimeBodyPart().apply { setContent(alt) })
            files.forEach { f ->
                mixed.addBodyPart(javax.mail.internet.MimeBodyPart().apply {
                    dataHandler = javax.activation.DataHandler(javax.mail.util.ByteArrayDataSource(f.bytes, f.mime))
                    fileName = MimeUtility.encodeText(f.name, "UTF-8", null)
                    disposition = Part.ATTACHMENT
                })
            }
            m.setContent(mixed)
        }
        m.sentDate = Date()
        m.saveChanges()
        try {
            sess.getTransport("smtp").use { tr ->
                tr.connect(acc.smtpHost, acc.smtpPort, user(acc), pass(store, acc))
                tr.sendMessage(m, m.allRecipients)
            }
        } catch (e: AuthenticationFailedException) {
            store.updateAccount(acc.id) { it.copy(needsAuth = true) }; throw NeedsAuth(acc.email)
        }
        if (acc.provider == Provider.IMAP) runCatching {
            withStore(store, acc) { s -> roles(s)["sent"]?.let { name -> s.getFolder(name).appendMessages(arrayOf(m.also { it.setFlag(Flags.Flag.SEEN, true) })) } }
        }
        return m.messageID.orEmpty()
    }

    fun attachment(store: Store, acc: Account, a: Attachment): ByteArray = withStore(store, acc) { s ->
        val (name, uid) = splitId(a.remoteMsg)
        val f = s.getFolder(name) as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            var p: Part = f.getMessageByUID(uid ?: throw IOException(t("Poruka ne postoji"))) ?: throw IOException(t("Poruka ne postoji"))
            for (i in a.remoteId.split('.').filter { it.isNotEmpty() }) p = (p.content as Multipart).getBodyPart(i.toInt())
            p.inputStream.use { it.readBytes() }
        } finally { runCatching { f.close(false) } }
    }

    /** Zaglavlja jedne poruke (npr. List-Unsubscribe) po njezinom id-u. */
    fun headers(store: Store, acc: Account, msgId: String, names: List<String>): Map<String, String> = withStore(store, acc) { s ->
        val (name, uid) = splitId(msgId)
        val f = s.getFolder(name) as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            val m = f.getMessageByUID(uid ?: return@withStore emptyMap()) ?: return@withStore emptyMap()
            names.mapNotNull { n -> m.getHeader(n)?.firstOrNull()?.let { n.lowercase() to MimeUtility.unfold(it) } }.toMap()
        } finally { runCatching { f.close(false) } }
    }

    /** Nova IMAP mapa; vraća puni naziv. */
    fun createFolder(store: Store, acc: Account, name: String): String = withStore(store, acc) { s ->
        val sep = runCatching { s.defaultFolder.separator }.getOrDefault('/')
        val f = s.getFolder(name.replace('/', sep))
        if (!f.exists()) f.create(Folder.HOLDS_MESSAGES)
        f.fullName
    }
}
