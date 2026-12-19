package com.egredzija.wemail.mail

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

/**
 * Pronalazi IMAP/SMTP postavke prema adresi, redom kao Thunderbird:
 * ugrađena tablica → Mozillina baza (ISPDB) → autoconfig domene → MX zapis → pogađanje imap./smtp./mail.
 */
object AutoConfig {
    enum class Kind { OK, GMAIL, MICROSOFT, POP_ONLY, NONE }

    data class Result(
        val kind: Kind,
        val imapHost: String = "", val imapPort: Int = 993,
        val smtpHost: String = "", val smtpPort: Int = 465,
        /** true kad je korisničko ime samo dio adrese prije @. */
        val localUser: Boolean = false,
        val source: String = ""
    )

    private val GMAIL = setOf("gmail.com", "googlemail.com")
    private val MS = Regex("^(outlook|hotmail|live|msn|passport)\\.[a-z.]+$")
    private val KNOWN = mapOf(
        "icloud.com" to Result(Kind.OK, "imap.mail.me.com", 993, "smtp.mail.me.com", 587, source = "WeMail"),
        "me.com" to Result(Kind.OK, "imap.mail.me.com", 993, "smtp.mail.me.com", 587, source = "WeMail"),
        "mac.com" to Result(Kind.OK, "imap.mail.me.com", 993, "smtp.mail.me.com", 587, source = "WeMail"),
        "aol.com" to Result(Kind.OK, "imap.aol.com", 993, "smtp.aol.com", 465, source = "WeMail"),
        "gmx.net" to Result(Kind.OK, "imap.gmx.net", 993, "mail.gmx.net", 465, source = "WeMail"),
        "gmx.de" to Result(Kind.OK, "imap.gmx.net", 993, "mail.gmx.net", 465, source = "WeMail"),
        "gmx.at" to Result(Kind.OK, "imap.gmx.net", 993, "mail.gmx.net", 465, source = "WeMail"),
        "gmx.com" to Result(Kind.OK, "imap.gmx.com", 993, "mail.gmx.com", 465, source = "WeMail"),
        "web.de" to Result(Kind.OK, "imap.web.de", 993, "smtp.web.de", 587, source = "WeMail"),
        "zoho.com" to Result(Kind.OK, "imap.zoho.com", 993, "smtp.zoho.com", 465, source = "WeMail"),
        "zohomail.com" to Result(Kind.OK, "imap.zoho.com", 993, "smtp.zoho.com", 465, source = "WeMail"),
        "fastmail.com" to Result(Kind.OK, "imap.fastmail.com", 993, "smtp.fastmail.com", 465, source = "WeMail"),
        "yandex.com" to Result(Kind.OK, "imap.yandex.com", 993, "smtp.yandex.com", 465, source = "WeMail"),
        "mail.ru" to Result(Kind.OK, "imap.mail.ru", 993, "smtp.mail.ru", 465, source = "WeMail"),
    )

    /** Brza provjera bez mreže (za oznaku dok korisnik tipka). */
    fun quick(domain: String): Result? {
        val d = domain.lowercase()
        if (d in GMAIL) return Result(Kind.GMAIL, source = "WeMail")
        if (MS.matches(d)) return Result(Kind.MICROSOFT, source = "WeMail")
        if (Regex("^(yahoo\\.[a-z.]+|ymail\\.com|rocketmail\\.com)$").matches(d))
            return Result(Kind.OK, "imap.mail.yahoo.com", 993, "smtp.mail.yahoo.com", 465, source = "WeMail")
        return KNOWN[d]
    }

    suspend fun lookup(email: String): Result = withContext(Dispatchers.IO) {
        val domain = email.substringAfter("@").trim().lowercase()
        if (!domain.contains(".")) return@withContext Result(Kind.NONE)
        quick(domain)?.let { return@withContext it }
        fetchXml("https://autoconfig.thunderbird.net/v1.1/$domain", "Thunderbird ISPDB")?.let { return@withContext it }
        fetchXml("https://autoconfig.$domain/mail/config-v1.1.xml?emailaddress=$email", "autoconfig.$domain")?.let { return@withContext it }
        fetchXml("https://$domain/.well-known/autoconfig/mail/config-v1.1.xml", domain)?.let { return@withContext it }
        // MX: domena na Googleu ili Microsoftu, ili poznati pružatelj pod tuđom domenom.
        val mx = mx(domain)
        if (mx != null) {
            if (mx.endsWith("google.com") || mx.endsWith("googlemail.com")) return@withContext Result(Kind.GMAIL, source = "MX")
            if (mx.endsWith("outlook.com") || mx.endsWith("microsoft.com")) return@withContext Result(Kind.MICROSOFT, source = "MX")
            val base = mx.split('.').takeLast(2).joinToString(".")
            if (base != domain) {
                quick(base)?.takeIf { it.kind == Kind.OK }?.let { return@withContext it.copy(source = "MX") }
                fetchXml("https://autoconfig.thunderbird.net/v1.1/$base", "Thunderbird ISPDB (MX)")?.let { return@withContext it }
            }
        }
        guess(domain, mx) ?: Result(Kind.NONE)
    }

    private fun get(url: String): String? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 6000; c.instanceFollowRedirects = true
        c.setRequestProperty("Accept", "application/xml, application/json, */*")
        try { if (c.responseCode in 200..299) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() }
    }.getOrNull()

    private class Srv(val type: String) { var host = ""; var port = 0; var socket = ""; var user = "" }

    private fun fetchXml(url: String, source: String): Result? {
        val xml = get(url) ?: return null
        val servers = mutableListOf<Srv>()
        runCatching {
            val p = Xml.newPullParser(); p.setInput(xml.reader())
            var cur: Srv? = null; var tag = ""
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                when (p.eventType) {
                    XmlPullParser.START_TAG -> {
                        tag = p.name
                        if (tag == "incomingServer" || tag == "outgoingServer") cur = Srv(p.getAttributeValue(null, "type") ?: "")
                    }
                    XmlPullParser.TEXT -> cur?.let { s ->
                        val v = p.text.trim()
                        if (v.isNotEmpty()) when (tag) {
                            "hostname" -> s.host = v; "port" -> s.port = v.toIntOrNull() ?: 0
                            "socketType" -> s.socket = v; "username" -> s.user = v
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.name == "incomingServer" || p.name == "outgoingServer") { cur?.let { servers += it }; cur = null }
                        tag = ""
                    }
                }
            }
        }
        val imap = servers.filter { it.type == "imap" && it.host.isNotBlank() && it.socket != "plain" }
            .sortedBy { if (it.socket == "SSL") 0 else 1 }.firstOrNull()
        val smtp = servers.filter { it.type == "smtp" && it.host.isNotBlank() && it.socket != "plain" }
            .sortedBy { if (it.socket == "SSL") 0 else 1 }.firstOrNull()
        if (imap == null) return if (servers.any { it.type == "pop3" }) Result(Kind.POP_ONLY, source = source) else null
        if (imap.host.contains("outlook.office365.com") || imap.host.contains("outlook.com")) return Result(Kind.MICROSOFT, source = source)
        if (imap.host.contains("imap.gmail.com")) return Result(Kind.GMAIL, source = source)
        return Result(Kind.OK,
            imap.host, imap.port.takeIf { it > 0 } ?: if (imap.socket == "SSL") 993 else 143,
            smtp?.host ?: "", smtp?.port?.takeIf { it > 0 } ?: if (smtp?.socket == "SSL") 465 else 587,
            localUser = imap.user == "%EMAILLOCALPART%", source = source)
    }

    /** MX zapis preko DNS-over-HTTPS (Android nema izravan DNS upit za MX). */
    private fun mx(domain: String): String? {
        val body = get("https://dns.google/resolve?name=$domain&type=MX") ?: return null
        return runCatching {
            val arr = JSONObject(body).optJSONArray("Answer") ?: return null
            (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optInt("type") == 15 }
                .map { it.getString("data").trim().split(Regex("\\s+")) }
                .sortedBy { it.first().toIntOrNull() ?: 99 }
                .firstOrNull()?.last()?.trimEnd('.')?.lowercase()
        }.getOrNull()
    }

    private fun open(host: String, port: Int) = runCatching { Socket().use { it.connect(InetSocketAddress(host, port), 3000) }; true }.getOrDefault(false)

    private suspend fun guess(domain: String, mx: String?): Result? = coroutineScope {
        val imapCands = listOf("imap.$domain", "mail.$domain") + listOfNotNull(mx)
        val smtpCands = listOf("smtp.$domain", "mail.$domain") + listOfNotNull(mx)
        val imapOk = imapCands.map { h -> async { h.takeIf { open(it, 993) } } }.awaitAll().filterNotNull().firstOrNull()
            ?: return@coroutineScope null
        val smtp = smtpCands.flatMap { h -> listOf(465, 587).map { h to it } }
            .map { (h, p) -> async { (h to p).takeIf { open(h, p) } } }.awaitAll().filterNotNull().firstOrNull()
        Result(Kind.OK, imapOk, 993, smtp?.first ?: "smtp.$domain", smtp?.second ?: 465, source = "pogađanje")
    }

    /** Za testove: što IMAP poslužitelj nudi prije prijave (npr. AUTH=PLAIN ili samo XOAUTH2). */
    fun capabilities(host: String, port: Int): String = runCatching {
        val f = javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory
        (f.createSocket() as javax.net.ssl.SSLSocket).use { sock ->
            sock.connect(InetSocketAddress(host, port), 6000); sock.soTimeout = 8000
            val r = sock.inputStream.bufferedReader(); val w = sock.outputStream.bufferedWriter()
            r.readLine()
            w.write("a1 CAPABILITY\r\n"); w.flush()
            val out = StringBuilder()
            while (true) { val l = r.readLine() ?: break; if (l.startsWith("a1 ")) break; out.append(l) }
            w.write("a2 LOGOUT\r\n"); w.flush()
            Regex("AUTH=[A-Z0-9_-]+").findAll(out).map { it.value.removePrefix("AUTH=") }.joinToString(",").ifEmpty { if (out.contains("LOGINDISABLED")) "LOGINDISABLED" else "LOGIN" }
        }
    }.getOrElse { "greška: " + (it.message ?: it.javaClass.simpleName) }
}
