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
 * Gmail prijava u pregledniku: OAuth 2.0 s PKCE i povratkom na 127.0.0.1 (Google „Desktop app” klijent
 * „WeMail preglednik” u projektu wemail-518210). Google račun ne mora biti dodan na telefonu.
 * Refresh token se sprema šifrirano ([Crypto]); pristupni token se obnavlja po potrebi.
 */
object OAuthBrowser {
    // Upisuju se pri buildu iz GitHub tajni GOOGLE_BROWSER_CLIENT_ID / GOOGLE_BROWSER_CLIENT_SECRET (nisu u repozitoriju).
    private val CLIENT_ID = com.egredzija.wemail.BuildConfig.GOOGLE_BROWSER_ID
    private val CLIENT_SECRET = com.egredzija.wemail.BuildConfig.GOOGLE_BROWSER_SECRET
    val configured: Boolean get() = CLIENT_ID.isNotEmpty() && CLIENT_SECRET.isNotEmpty()
    private const val TOKEN_URL = "https://oauth2.googleapis.com/token"

    private class Cached(val token: String, val until: Long)
    private val cache = ConcurrentHashMap<String, Cached>()

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun post(params: Map<String, String>): JSONObject {
        val c = URL(TOKEN_URL).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 20_000; c.readTimeout = 20_000
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(params.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }.toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        val o = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        if (code !in 200..299) throw HttpError(code, o.optString("error_description", o.optString("error", "HTTP $code")))
        return o
    }

    /**
     * Otvori preglednik, pričekaj povratak s kodom (do 5 minuta) i vrati (email, refresh token, access token).
     * [hint] = adresa koju Google predloži (kod ponovne prijave).
     */
    suspend fun signIn(ctx: Context, hint: String? = null): Triple<String, String, String> = withContext(Dispatchers.IO) {
        if (!configured) throw Exception(t("Prijava u pregledniku nije podešena u ovoj verziji."))
        val verifier = b64(ByteArray(48).also { SecureRandom().nextBytes(it) })
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = b64(ByteArray(16).also { SecureRandom().nextBytes(it) })
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val redirect = "http://127.0.0.1:${server.localPort}"
            val url = "https://accounts.google.com/o/oauth2/v2/auth?response_type=code&access_type=offline&prompt=consent" +
                "&client_id=${enc(CLIENT_ID)}&redirect_uri=${enc(redirect)}&scope=${enc(GoogleAuth.SCOPE)}" +
                "&code_challenge=$challenge&code_challenge_method=S256&state=$state" + (hint?.let { "&login_hint=${enc(it)}" } ?: "")
            withContext(Dispatchers.Main) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            server.soTimeout = 300_000
            val code = withTimeout(300_000) {
                server.accept().use { sock ->
                    val line = sock.getInputStream().bufferedReader().readLine() ?: ""
                    val query = line.substringAfter("?", "").substringBefore(" ")
                    val q = query.split("&").filter { it.contains("=") }.associate {
                        it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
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
                    if (!ok) throw Exception(q["error"] ?: t("Prijava je otkazana."))
                    q["code"]!!
                }
            }
            val o = post(mapOf("code" to code, "client_id" to CLIENT_ID, "client_secret" to CLIENT_SECRET,
                "redirect_uri" to redirect, "grant_type" to "authorization_code", "code_verifier" to verifier))
            val access = o.getString("access_token")
            val refresh = o.optString("refresh_token").ifEmpty { throw Exception(t("Google nije vratio dozvolu.")) }
            val email = GmailApi(access).profileEmail()
            cache[email.lowercase()] = Cached(access, System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000 - 60_000)
            Triple(email, refresh, access)
        }
    }

    /** Pristupni token iz refresh tokena. null = Google je opozvao pristup (treba nova prijava). */
    fun accessToken(email: String, refresh: String): String? {
        cache[email.lowercase()]?.takeIf { it.until > System.currentTimeMillis() }?.let { return it.token }
        return try {
            val o = post(mapOf("client_id" to CLIENT_ID, "client_secret" to CLIENT_SECRET, "refresh_token" to refresh, "grant_type" to "refresh_token"))
            val tok = o.getString("access_token")
            cache[email.lowercase()] = Cached(tok, System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000 - 60_000)
            tok
        } catch (e: HttpError) {
            if (e.code == 400 || e.code == 401) null else throw e
        }
    }
}
