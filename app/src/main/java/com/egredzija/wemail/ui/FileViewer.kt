package com.egredzija.wemail.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.egredzija.wemail.data.Attachment
import com.egredzija.wemail.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Vrsta prikaza u aplikaciji; null = otvara se vani. */
fun viewKind(a: Attachment): String? {
    val ext = a.name.substringAfterLast('.', "").lowercase()
    val m = a.mime.lowercase()
    return when {
        m.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic") -> "image"
        m == "application/pdf" || ext == "pdf" -> "pdf"
        m.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "3gp", "mov") -> "video"
        m.startsWith("text/") || ext in setOf("txt", "csv", "json", "xml", "log", "md", "ini", "cfg", "yml", "yaml", "html", "htm", "kt", "java", "py") -> "text"
        else -> null
    }
}

/** Kopija privitka s telefona (content://) u predmemoriju, da ga preglednik može čitati kao datoteku. */
fun localCopy(ctx: Context, a: Attachment): File {
    val dir = File(ctx.cacheDir, "att/local").apply { mkdirs() }
    val f = File(dir, a.local.hashCode().toString() + "_" + a.name.replace(Regex("""[\\/:*?"<>|]"""), "_"))
    if (!f.exists() || f.length() == 0L) ctx.contentResolver.openInputStream(android.net.Uri.parse(a.local))!!.use { input -> f.outputStream().use { input.copyTo(it) } }
    return f
}

private fun share(ctx: Context, f: File, a: Attachment, action: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val i = if (action == Intent.ACTION_SEND) Intent(action).setType(a.mime.ifEmpty { "*/*" }).putExtra(Intent.EXTRA_STREAM, uri)
        else Intent(action).setDataAndType(uri, a.mime.ifEmpty { "*/*" })
    runCatching { ctx.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Preglednik privitka preko cijelog zaslona: slika, PDF, tekst ili video. */
@Composable
fun FileViewer(a: Attachment, file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}.systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF1D1D1D)).padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Filled.Close, t("Zatvori pregled"), tint = Color.White, onClick = onClose)
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(a.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(a.size, color = Color(0xFFBBBBBB), fontSize = 12.sp)
            }
            IconBtn(Icons.Outlined.Share, t("Podijeli"), tint = Color.White) { share(ctx, file, a, Intent.ACTION_SEND) }
            IconBtn(Icons.Outlined.OpenInNew, t("Otvori u drugoj aplikaciji"), tint = Color.White) { share(ctx, file, a, Intent.ACTION_VIEW) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (viewKind(a)) {
                "image" -> ImagePane(file)
                "pdf" -> PdfPane(file)
                "video" -> VideoPane(file)
                else -> TextPane(file)
            }
        }
    }
}

@Composable
private fun Loading() = CircularProgressIndicator(color = Color.White)

@Composable
private fun ImagePane(file: File) {
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(file) {
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, o)
                var s = 1; while (o.outWidth / s > 2560 || o.outHeight / s > 2560) s *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
            }.getOrNull()
        }
        failed = bmp == null
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { z, pan, _ ->
        scale = (scale * z).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    val b = bmp
    when {
        b != null -> Image(b.asImageBitmap(), null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().transformable(state)
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f }) }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y })
        failed -> Text(t("Datoteka se ne može prikazati."), color = Color.White)
        else -> Loading()
    }
}

/**
 * PDF se prikazuje pdf.js-om u WebViewu (datoteke u assets/pdfjs), da se vide i ispunjena polja obrazaca.
 * Sve se poslužuje lokalno (appassets.androidplatform.net se ne dohvaća s mreže); ostali zahtjevi se odbijaju.
 */
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PdfPane(file: File) {
    androidx.compose.ui.viewinterop.AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
        android.webkit.WebView(ctx).apply {
            setBackgroundColor(android.graphics.Color.rgb(29, 29, 29))
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.setSupportZoom(true)
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView, request: android.webkit.WebResourceRequest) = true
                override fun shouldInterceptRequest(view: android.webkit.WebView, request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse {
                    val u = request.url
                    fun deny() = android.webkit.WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
                    if (u.host != "appassets.androidplatform.net") return deny()
                    val path = u.path ?: return deny()
                    return runCatching {
                        when {
                            path == "/doc.pdf" -> android.webkit.WebResourceResponse("application/pdf", null, file.inputStream())
                            path.startsWith("/pdfjs/") && !path.contains("..") -> {
                                val mime = when { path.endsWith(".mjs") || path.endsWith(".js") -> "text/javascript"; path.endsWith(".html") -> "text/html"; else -> "application/octet-stream" }
                                android.webkit.WebResourceResponse(mime, "utf-8", ctx.assets.open(path.removePrefix("/")))
                            }
                            else -> deny()
                        }
                    }.getOrElse { deny() }
                }
            }
            loadUrl("https://appassets.androidplatform.net/pdfjs/viewer.html")
        }
    })
}

@Composable
private fun TextPane(file: File) {
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(file) {
        text = withContext(Dispatchers.IO) { runCatching { file.inputStream().use { String(it.readNBytesCompat(1_000_000)) } }.getOrDefault("") }
    }
    val tx = text
    if (tx == null) Loading()
    else SelectionContainer(Modifier.fillMaxSize().background(Color(0xFF242424))) {
        Text(tx, color = Color(0xFFEEEEEE), fontSize = 13.sp, fontFamily = FontFamily.Monospace, lineHeight = 19.sp,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp))
    }
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var total = 0
    while (total < max) { val n = read(buf, 0, minOf(buf.size, max - total)); if (n < 0) break; out.write(buf, 0, n); total += n }
    return out.toByteArray()
}

@Composable
private fun VideoPane(file: File) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    DisposableEffect(Unit) { onDispose { view?.stopPlayback() } }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
        VideoView(ctx).apply {
            val mc = MediaController(ctx); mc.setAnchorView(this); setMediaController(mc)
            setVideoPath(file.path)
            setOnPreparedListener { start(); mc.show(3000) }
            view = this
        }
    })
}

