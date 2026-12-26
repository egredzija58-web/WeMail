package com.egredzija.wemail.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import kotlin.reflect.KProperty

/**
 * Prijelaz „slojeva”: novi ekran (mapa, razgovor, cijeli mail) uklizne s desnog ruba preko starog,
 * a pri povratku izlazi udesno. Stari ekran se snimi (PixelCopy) pa se pomiče i tamni ispod.
 */
object LayerFx {
    /** Testovi ga gase da bi koraci bili trenutni. */
    @JvmStatic var enabled = true
    /** Iz postavki: uključeno i trajanje (ms). */
    var prefs: () -> Pair<Boolean, Int> = { true to 500 }
    /** Strana bočne ručke: novi sloj dolazi s te strane (true = desno). */
    var fromRight: () -> Boolean = { true }
    /** 1 = sloj dolazi s desna, -1 = s lijeva (zrcalno). */
    private var dir by mutableStateOf(1f)
    private var durationMs = 500
    internal var window: WeakReference<Window>? = null
    internal var scope: CoroutineScope? = null
    var shot by mutableStateOf<ImageBitmap?>(null); private set
    var forward by mutableStateOf(true); private set
    val p = Animatable(1f)
    private var busy = false
    private val main = Handler(Looper.getMainLooper())
    private val ease = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** Izvrši promjenu ekrana uz animaciju sloja (naprijed = novi sloj dolazi s desna). */
    fun go(forward: Boolean, action: () -> Unit) {
        val w = window?.get(); val sc = scope
        val (userOn, ms) = runCatching { prefs() }.getOrDefault(true to 500); durationMs = ms
        val off = w == null || sc == null || busy || !enabled || !userOn || durationMs <= 0 ||
            android.provider.Settings.Global.getFloat(w.context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        val v = w?.decorView
        if (off || v == null || v.width == 0 || v.height == 0) { action(); return }
        busy = true
        val bmp = runCatching { Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888) }.getOrNull()
        if (bmp == null) { busy = false; action(); return }
        try {
            PixelCopy.request(w, bmp, { res ->
                if (res != PixelCopy.SUCCESS) { busy = false; action(); return@request }
                sc!!.launch {
                    p.snapTo(0f)
                    this@LayerFx.forward = forward
                    dir = if (runCatching { fromRight() }.getOrDefault(true)) 1f else -1f
                    shot = bmp.asImageBitmap()
                    action()
                    runCatching { p.animateTo(1f, tween(durationMs, easing = ease)) }
                    p.snapTo(1f)
                    shot = null
                    busy = false
                }
            }, main)
        } catch (e: Exception) { busy = false; action() }
    }

    private const val UNDER = 0.18f
    private const val DIM = 0.45f
    private val EDGE = Color(0xFF1E1E1E)

    /** Tamna linija na rubu sloja koji ulazi ili izlazi (strana s koje dolazi). */
    private fun androidx.compose.ui.graphics.drawscope.DrawScope.edge() {
        val w = 4.dp.toPx()
        drawRect(EDGE, Offset(if (dir > 0f) 0f else size.width - w, 0f), Size(w, size.height))
    }

    /** Pomak živog sadržaja (gornji sloj kad ide naprijed, donji kad se vraća). */
    fun Modifier.liveLayer(): Modifier = this
        .graphicsLayer {
            val s = shot; val k = p.value
            translationX = dir * when { s == null -> 0f; forward -> size.width * (1f - k); else -> -UNDER * size.width * (1f - k) }
        }
        .drawWithContent {
            drawContent()
            val s = shot ?: return@drawWithContent
            val k = p.value
            if (forward) edge() else drawRect(Color.Black, alpha = DIM * (1f - k))
        }

    /** Snimka starog ekrana: ispod (naprijed) ili iznad (natrag) živog sadržaja. */
    @Composable
    fun Shot(above: Boolean) {
        val s = shot ?: return
        if (forward == above) return
        Image(s, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
            .graphicsLayer {
                val k = p.value
                translationX = dir * if (forward) -UNDER * size.width * k else size.width * k
            }
            .drawWithContent {
                drawContent()
                val k = p.value
                if (forward) drawRect(Color.Black, alpha = DIM * k) else edge()
            })
    }
}

/** Otvorena mapa u listi: promjena ide kroz animaciju sloja. */
object FolderNav {
    private val saved = HashMap<Pair<String, String>?, Pair<Int, Int>>()
    operator fun getValue(thisRef: Any?, property: KProperty<*>): Pair<String, String>? = InboxListMemory.folder.value
    operator fun setValue(thisRef: Any?, property: KProperty<*>, v: Pair<String, String>?) {
        val old = InboxListMemory.folder.value
        if (old == v) return
        LayerFx.go(forward = v != null) {
            // Svaka mapa pamti svoj položaj; nova mapa kreće od vrha (nepročitani).
            val st = InboxListMemory.state
            saved[old] = st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset
            InboxListMemory.folder.value = v
            val (i, o) = if (v == null) saved[null] ?: (0 to 0) else 0 to 0
            st.requestScrollToItem(i, o)
        }
    }
}
