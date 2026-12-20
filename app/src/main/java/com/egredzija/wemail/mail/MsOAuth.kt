package com.egredzija.wemail.mail

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.egredzija.wemail.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * Microsoft prijava (Outlook.com, Hotmail, Live, Microsoft 365) za IMAP i SMTP preko XOAUTH2.
 * Javni klijent (bez tajne) registriran u Microsoft Entra; PKCE i povratak na http://localhost.
 * Refresh token se sprema šifrirano u Account.secret; Microsoft ga pri obnovi mijenja, pa se novi sprema.
 */
object MsOAuth {
    /** ID aplikacije „WeMail” iz Microsoft Entra (javan podatak, nije tajna). */
    const val CLIENT_ID = "fcf5c849-f45a-49d7-96dd-a657e24fbf5a"
    val configured: Boolean get() = CLIENT_ID.isNotEmpty()

    private const val AUTHORITY = "https://login.microsoftonline.com/common/oauth2/v2.0"
    const val SCOPE = "offline_access openid email profile https://outlook.office.com/IMAP.AccessAsUser.All https://outlook.office.com/SMTP.Send"
    const val IMAP_HOST = "outlook.office365.com"
    const val SMTP_HOST = "smtp.office365.com"

    private class Cached(val token: String, val until: Long)
    private val cache = ConcurrentHashMap<String, Cached>()

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun post(params: Map<String, String>): JSONObject {
        val c = URL("$AUTHORITY/token").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 20_000; c.readTimeout = 20_000
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(params.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }.toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        if (code !in 200..299) throw HttpError(code, o.optString("error_description", o.optString("error", "HTTP $code")).lineSequence().first())
        return o
    }

    /** Adresa iz id_tokena (bez provjere potpisa: token je upravo stigao izravno od Microsofta preko HTTPS-a). */
    private fun emailFrom(idToken: String): String {
        val part = idToken.split('.').getOrNull(1) ?: return ""
        val json = JSONObject(String(Base64.decode(part, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
        return json.optString("email").ifBlank { json.optString("preferred_username") }
    }

    /** Otvori preglednik, pričekaj povratak (do 5 minuta) i vrati (email, refresh token, access token). */
    suspend fun signIn(ctx: Context, hint: String? = null): Triple<String, String, String> = withContext(Dispatchers.IO) {
        if (!configured) throw Exception(t("Microsoft prijava još nije podešena u ovoj verziji."))
        val verifier = b64(ByteArray(48).also { SecureRandom().nextBytes(it) })
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = b64(ByteArray(16).also { SecureRandom().nextBytes(it) })
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val redirect = "http://localhost:${server.localPort}"
            val url = "$AUTHORITY/authorize?response_type=code&response_mode=query&prompt=select_account" +
                "&client_id=${enc(CLIENT_ID)}&redirect_uri=${enc(redirect)}&scope=${enc(SCOPE)}" +
                "&code_challenge=$challenge&code_challenge_method=S256&state=$state" + (hint?.let { "&login_hint=${enc(it)}" } ?: "")
            withContext(Dispatchers.Main) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            server.soTimeout = 300_000
            val code = withTimeout(300_000) {
                var result: String? = null
                // Preglednik ponekad prvo zatraži favicon: čekaj zahtjev koji nosi code ili error.
                while (result == null) server.accept().use { sock ->
                    val line = sock.getInputStream().bufferedReader().readLine() ?: ""
                    val query = line.substringAfter("?", "").substringBefore(" ")
                    val q = query.split("&").filter { it.contains("=") }.associate {
                        it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
                    }
                    if (q["code"] == null && q["error"] == null) {
                        sock.getOutputStream().apply { write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); flush() }
                        return@use
                    }
                    val ok = q["code"] != null && q["state"] == state
                    val back = "intent://open#Intent;scheme=wemail;package=${ctx.packageName};end"
                    val html = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                        <style>body{font-family:sans-serif;background:#1d1d1d;color:#f7f7f7;display:flex;flex-direction:column;align-items:center;justify-content:center;height:90vh;text-align:center}
                        a{background:#E95420;color:#fff;padding:14px 26px;border-radius:24px;text-decoration:none;font-weight:bold;margin-top:18px}</style></head>
                        <body><h2>${if (ok) t("Prijava je uspjela") else t("Prijava nije uspjela.")}</h2><p>${t("Vrati se u WeMail.")}</p><a href="$back">WeMail</a>
                        <script>setTimeout(function(){location.href="$back"},600)</script></body></html>"""
                    val bytes = html.toByteArray()
                    sock.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes); flush()
                    }
                    if (!ok) throw Exception(q["error_description"]?.lineSequence()?.first() ?: q["error"] ?: t("Prijava je otkazana."))
                    result = q["code"]
                }
                result!!
            }
            val o = post(mapOf("client_id" to CLIENT_ID, "code" to code, "redirect_uri" to redirect,
                "grant_type" to "authorization_code", "code_verifier" to verifier, "scope" to SCOPE))
            val access = o.getString("access_token")
            val refresh = o.optString("refresh_token").ifEmpty { throw Exception(t("Microsoft nije vratio dozvolu.")) }
            val email = emailFrom(o.optString("id_token")).ifBlank { hint ?: throw Exception(t("Microsoft nije vratio adresu računa.")) }
            cache[email.lowercase()] = Cached(access, System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000 - 60_000)
            Triple(email, refresh, access)
        }
    }

    /**
     * Pristupni token. [saveRefresh] dobije novi refresh token kad ga Microsoft zamijeni.
     * null = dozvola je opozvana ili istekla (treba nova prijava).
     */
    fun accessToken(email: String, refresh: String, saveRefresh: (String) -> Unit): String? {
        cache[email.lowercase()]?.takeIf { it.until > System.currentTimeMillis() }?.let { return it.token }
        return try {
            val o = post(mapOf("client_id" to CLIENT_ID, "refresh_token" to refresh, "grant_type" to "refresh_token", "scope" to SCOPE))
            val tok = o.getString("access_token")
            o.optString("refresh_token").takeIf { it.isNotEmpty() && it != refresh }?.let(saveRefresh)
            cache[email.lowercase()] = Cached(tok, System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000 - 60_000)
            tok
        } catch (e: HttpError) {
            if (e.code == 400 || e.code == 401) null else throw e
        }
    }
}
