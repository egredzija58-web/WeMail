package com.egredzija.wemail.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.egredzija.wemail.BuildConfig
import com.egredzija.wemail.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ažuriranje s GitHuba: zadnji release (tag v{verzija}-build.{n}) s APK-om.
 * APK je potpisan istim ključem, pa se instalira preko postojeće aplikacije.
 */
object Updater {
    private const val API = "https://api.github.com/repos/egredzija58-web/WeMail/releases?per_page=10"

    data class Release(val version: String, val apkUrl: String, val size: Long)

    var checking by mutableStateOf(false); private set
    var available by mutableStateOf<Release?>(null); private set
    var upToDate by mutableStateOf(false); private set
    /** 0..1 dok se preuzima, null kad se ne preuzima. */
    var progress by mutableStateOf<Float?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    /** Traka na dnu za novu verziju (jednom po pokretanju). */
    var showBanner by mutableStateOf(false)

    private val scope = MainScope()
    private var checkedOnLaunch = false

    /** Usporedba verzija 0.1.2 < 0.1.10 < 0.2.0. */
    fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    private fun fetchLatest(): Release? {
        val c = URL(API).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 15_000; c.readTimeout = 20_000
        if (c.responseCode != 200) throw Exception("GitHub HTTP ${c.responseCode}")
        val arr = JSONArray(c.inputStream.bufferedReader().use { it.readText() })
        val tag = Regex("""^v(\d+(?:\.\d+)*)-build\.(\d+)$""")
        return (0 until arr.length()).map { arr.getJSONObject(it) }.mapNotNull { r ->
            val m = tag.find(r.optString("tag_name")) ?: return@mapNotNull null
            val assets = r.optJSONArray("assets") ?: return@mapNotNull null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return@mapNotNull null
            Triple(m.groupValues[2].toInt(), m.groupValues[1], apk)
        }.maxByOrNull { it.first }?.let { (_, v, a) -> Release(v, a.getString("browser_download_url"), a.optLong("size")) }
    }

    fun check(onLaunch: Boolean = false) {
        if (checking) return
        if (onLaunch) { if (checkedOnLaunch) return; checkedOnLaunch = true }
        checking = true; error = null; upToDate = false
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { fetchLatest() } }
                .onSuccess { r ->
                    if (r != null && newer(r.version, BuildConfig.VERSION_NAME)) {
                        available = r; if (onLaunch) showBanner = true
                    } else { available = null; upToDate = true }
                }
                .onFailure { if (!onLaunch) error = it.message ?: t("Provjera nije uspjela") }
            checking = false
        }
    }

    /** Preuzme APK i otvori Androidov instalacijski prozor. */
    fun downloadAndInstall(ctx: Context) {
        val r = available ?: return
        if (progress != null) return
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(ctx, t("Dopusti WeMailu instaliranje aplikacija, pa ponovno dodirni Ažuriraj."), Toast.LENGTH_LONG).show()
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        error = null; progress = 0f
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "update").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                    val f = File(dir, "WeMail-${r.version}.apk")
                    val c = URL(r.apkUrl).openConnection() as HttpURLConnection
                    c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = true
                    if (c.responseCode != 200) throw Exception("HTTP ${c.responseCode}")
                    val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
                    c.inputStream.use { input ->
                        f.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024); var done = 0L
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                out.write(buf, 0, n); done += n
                                if (total > 0) withContext(Dispatchers.Main) { progress = (done.toFloat() / total).coerceIn(0f, 1f) }
                            }
                        }
                    }
                    f
                }
            }
            progress = null
            res.onSuccess { f ->
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { error = t("Preuzimanje nije uspjelo: {0}", it.message) }
        }
    }
}

/** Traka „Dostupna je nova verzija” s gumbom Ažuriraj. */
@androidx.compose.runtime.Composable
fun UpdateBanner() {
    val wm = LocalWm.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val r = Updater.available ?: return
    val p = Updater.progress
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.padding(horizontal = 12.dp).fillMaxWidth().shadow(10.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp)).background(wm.toast).padding(start = 14.dp, end = 4.dp).height(54.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f)) {
            androidx.compose.material3.Text(t("Dostupna je nova verzija {0}", r.version), color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            androidx.compose.material3.Text(if (p != null) t("Preuzimanje… {0} %", (p * 100).toInt()) else Updater.error ?: t("Sad imaš {0}", BuildConfig.VERSION_NAME),
                color = androidx.compose.ui.graphics.Color(0xFFBBBBBB), fontSize = 12.sp, maxLines = 1)
        }
        if (p == null) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.clip(RoundedCornerShape(10.dp)).clickable { Updater.downloadAndInstall(ctx) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
            androidx.compose.material3.Text(t("Ažuriraj"), color = fit(wm.accent, wm.toast, androidx.compose.ui.graphics.Color.White), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        IconBtn(androidx.compose.material.icons.Icons.Filled.Close, t("Zatvori"), tint = androidx.compose.ui.graphics.Color(0xFFBBBBBB)) { Updater.showBanner = false }
    }
}
