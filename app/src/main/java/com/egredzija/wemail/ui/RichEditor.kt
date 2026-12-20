@file:Suppress("DEPRECATION")
package com.egredzija.wemail.ui

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.FormatIndentIncrease
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.egredzija.wemail.i18n.t
import org.json.JSONObject

/** Upravljanje uređivačem (WebView s contenteditable): naredbe oblikovanja i čitanje HTML-a. */
class EditorState {
    internal var view: WebView? = null

    fun exec(cmd: String, arg: String? = null) {
        val a = if (arg == null) "null" else JSONObject.quote(arg)
        view?.evaluateJavascript("document.getElementById('ed').focus();document.execCommand('styleWithCSS',false,true);document.execCommand('$cmd',false,$a);", null)
    }

    /** Zamijeni potpis na dnu (kod promjene računa „Od”); prazno ga uklanja. */
    fun setSignature(sigHtml: String) {
        val block = if (sigHtml.isBlank()) "" else sigBlock(sigHtml)
        view?.evaluateJavascript("(function(){var e=document.getElementById('ed');var s=e.querySelector('.wm-sig');" +
            "if(s){if(${JSONObject.quote(block)}===''){s.remove();}else{s.outerHTML=${JSONObject.quote(block)};}}" +
            "else if(${JSONObject.quote(block)}!==''){e.insertAdjacentHTML('beforeend',${JSONObject.quote(block)});}})()", null)
    }

    /** Vrati HTML sadržaj (asinkrono, na glavnoj niti). */
    fun html(cb: (String) -> Unit) {
        val v = view ?: return cb("")
        v.evaluateJavascript("document.getElementById('ed').innerHTML") { raw ->
            cb(runCatching { org.json.JSONArray("[$raw]").getString(0) }.getOrDefault(""))
        }
    }
}

/** Potpis na dnu maila (kao u Gmailu: „-- ” pa potpis). */
fun sigBlock(sigHtml: String) = "<div class=\"wm-sig\"><br>-- <br>$sigHtml</div>"

/** Obična tekstna poruka → HTML za početni sadržaj (npr. kod prosljeđivanja). */
fun textToHtml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RichEditor(state: EditorState, initial: String, placeholder: String, modifier: Modifier = Modifier, autoFocus: Boolean = false, onTyped: () -> Unit = {}) {
    // Najnovija verzija povratnog poziva (WebView se stvara samo jednom).
    val typed by androidx.compose.runtime.rememberUpdatedState(onTyped)
    val wm = LocalWm.current
    val fg = String.format("#%06X", wm.fg.toArgb() and 0xFFFFFF)
    val dim = String.format("#%06X", wm.dim.toArgb() and 0xFFFFFF)
    val link = String.format("#%06X", wm.accentText.toArgb() and 0xFFFFFF)
    AndroidView(modifier = modifier, factory = { ctx ->
        WebView(ctx).apply {
            setBackgroundColor(AColor.TRANSPARENT)
            settings.javaScriptEnabled = true          // samo lokalni uređivač, bez vanjskog sadržaja
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = true
                override fun onPageFinished(view: WebView, url: String?) {
                    if (!autoFocus) return
                    // Odmah otvori tipkovnicu s kursorom na kraju teksta.
                    view.requestFocus()
                    // S potpisom kursor ide na početak (iznad potpisa), inače na kraj teksta.
                    view.evaluateJavascript("var e=document.getElementById('ed');e.focus();var r=document.createRange();var g=e.querySelector('.wm-sig');" +
                        "if(g){r.setStart(e,0);r.collapse(true);}else{r.selectNodeContents(e);r.collapse(false);}var s=getSelection();s.removeAllRanges();s.addRange(r);", null)
                    view.postDelayed({
                        (view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                            .showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                    }, 150)
                }
            }
            // Javlja da korisnik tipka (zaglavlje s adresama se tada skloni).
            addJavascriptInterface(EditorBridge { post { typed() } }, "WM")
            val doc = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>html,body{margin:0;padding:0;background:transparent}
                #ed{min-height:100vh;padding:14px 18px;box-sizing:border-box;outline:none;color:$fg;font-family:sans-serif;font-size:16px;line-height:1.5;word-wrap:break-word}
                #ed:empty:before{content:attr(data-ph);color:$dim}
                a{color:$link} img{max-width:100%}</style></head>
                <body><div id="ed" contenteditable="true" data-ph="${placeholder.replace("\"", "")}">$initial</div>
                <script>document.getElementById('ed').addEventListener('input',function(){WM.typed()});</script></body></html>"""
            loadDataWithBaseURL("https://wemail.invalid/", doc, "text/html", "utf-8", null)
            state.view = this
        }
    })
}

/** Alatna traka za oblikovanje teksta i privitke. */
@Composable
fun EditorToolbar(state: EditorState, onAttach: () -> Unit) {
    val wm = LocalWm.current
    var sizeMenu by remember { mutableStateOf(false) }
    var colorMenu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(wm.header).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Tool(Icons.Filled.AttachFile, t("Dodaj privitak"), highlight = true, onClick = onAttach)
        Sep()
        Tool(Icons.Filled.FormatBold, t("Podebljano")) { state.exec("bold") }
        Tool(Icons.Filled.FormatItalic, t("Kurziv")) { state.exec("italic") }
        Tool(Icons.Filled.FormatUnderlined, t("Podcrtano")) { state.exec("underline") }
        Tool(Icons.Filled.FormatStrikethrough, t("Precrtano")) { state.exec("strikeThrough") }
        Box {
            Tool(Icons.Filled.FormatSize, t("Veličina slova")) { sizeMenu = true }
            DropdownMenu(sizeMenu, { sizeMenu = false }) {
                listOf("2" to t("Mala"), "3" to t("Normalna"), "5" to t("Velika"), "6" to t("Vrlo velika")).forEach { (v, l) ->
                    DropdownMenuItem(text = { Text(l, fontSize = when (v) { "2" -> 13.sp; "5" -> 19.sp; "6" -> 23.sp; else -> 16.sp }) },
                        onClick = { sizeMenu = false; state.exec("fontSize", v) })
                }
            }
        }
        Box {
            Tool(Icons.Filled.FormatColorText, t("Boja teksta")) { colorMenu = true }
            DropdownMenu(colorMenu, { colorMenu = false }) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0xFF000000, 0xFFE01B24, 0xFFE95420, 0xFFC88800, 0xFF26A269, 0xFF1C71D8, 0xFF9141AC, 0xFF77767B).forEach { c ->
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(c)).border(1.dp, wm.border, CircleShape)
                            .clickable { colorMenu = false; state.exec("foreColor", String.format("#%06X", c.toInt() and 0xFFFFFF)) })
                    }
                }
            }
        }
        Sep()
        Tool(Icons.Filled.FormatAlignLeft, t("Poravnaj lijevo")) { state.exec("justifyLeft") }
        Tool(Icons.Filled.FormatAlignCenter, t("Centriraj")) { state.exec("justifyCenter") }
        Tool(Icons.Filled.FormatAlignRight, t("Poravnaj desno")) { state.exec("justifyRight") }
        Tool(Icons.Filled.FormatAlignJustify, t("Obostrano poravnanje")) { state.exec("justifyFull") }
        Sep()
        Tool(Icons.Filled.FormatListBulleted, t("Popis s točkama")) { state.exec("insertUnorderedList") }
        Tool(Icons.Filled.FormatListNumbered, t("Popis s brojevima")) { state.exec("insertOrderedList") }
        Tool(Icons.Filled.FormatIndentIncrease, t("Uvuci")) { state.exec("indent") }
        Tool(Icons.Filled.FormatClear, t("Ukloni oblikovanje")) { state.exec("removeFormat") }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, highlight: Boolean = false, onClick: () -> Unit) {
    val wm = LocalWm.current
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (highlight) mix(wm.header, wm.accent, 0.18f) else Color.Transparent)
        .clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (highlight) wm.accentText else wm.fg, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Sep() {
    val wm = LocalWm.current
    Spacer(Modifier.width(2.dp)); Box(Modifier.width(1.dp).height(24.dp).background(wm.border)); Spacer(Modifier.width(2.dp))
}

/** Most za JavaScript (javna klasa, da je R8 ne preimenuje). */
class EditorBridge(private val onTyped: () -> Unit) {
    @android.webkit.JavascriptInterface fun typed() = onTyped()
}
