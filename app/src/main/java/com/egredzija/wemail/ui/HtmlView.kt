package com.egredzija.wemail.ui

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.egredzija.wemail.data.Attachment

/**
 * Prikaz cijelog HTML maila: slike, tablice, gumbi. JavaScript je isključen;
 * poveznice se otvaraju u vanjskoj aplikaciji, a ugrađene slike (cid:) preuzimaju se iz privitaka.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlView(html: String, inline: List<Attachment>, loadInline: (Attachment) -> java.io.File?, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(AColor.WHITE)
                settings.javaScriptEnabled = false
                settings.loadWithOverviewMode = true
                setInitialScale(0)
                settings.useWideViewPort = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkImage = false
                // Mnogi mailovi vuku slike preko http://; u prikazu maila to dopuštamo.
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.textZoom = 100
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url.toString()
                        if (url.startsWith("http") || url.startsWith("mailto:") || url.startsWith("tel:")) openExternal(ctx, url)
                        return true
                    }

                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val url = request.url.toString()
                        if (!url.startsWith("cid:", true)) return null
                        val cid = url.substring(4).trim().removePrefix("<").removeSuffix(">")
                        val a = inline.firstOrNull { it.cid.equals(cid, true) } ?: return null
                        val f = runCatching { loadInline(a) }.getOrNull() ?: return null
                        return WebResourceResponse(a.mime.ifEmpty { "image/png" }, null, f.inputStream())
                    }
                }
            }
        },
        update = { wv ->
            if (wv.tag != html) {
                wv.tag = html
                // Bez initial-scale: preglednik sam smanji široke mailove (tablice od 600+ px) na širinu zaslona,
                // kao u web verziji; slike ne smiju biti šire od zaslona.
                val head = "<meta name=\"viewport\" content=\"width=device-width\"><style>html,body,*{-webkit-text-size-adjust:none!important;text-size-adjust:none!important}img{max-width:100%!important;height:auto}body{margin:8px}</style>"
                val doc = head + html.replace(Regex("<meta[^>]+name=[\"']?viewport[^>]*>", RegexOption.IGNORE_CASE), "")
                wv.loadDataWithBaseURL("https://wemail.invalid/", doc, "text/html", "utf-8", null)
            }
        }
    )
}
