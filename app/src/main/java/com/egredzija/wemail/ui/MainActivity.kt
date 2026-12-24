package com.egredzija.wemail.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.egredzija.wemail.WeMailApp
import com.egredzija.wemail.sync.Notifier
import kotlinx.coroutines.delay

sealed class Screen {
    data object Inbox : Screen()
    data class Thread(val convId: String) : Screen()
    data class Compose(val accountId: String? = null, val to: String = "", val subject: String = "", val body: String = "", val replyConv: String? = null, val draftId: String? = null, val html: String = "", val atts: List<com.egredzija.wemail.data.Attachment> = emptyList()) : Screen()
    data object Settings : Screen()
    data object AddAccount : Screen()
}

/** Početni zaslon traje 1,5 s od hladnog pokretanja (kao u gWorku). */
object Startup {
    const val SPLASH_MS = 1500L
    var coldStart = 0L
    fun splashVisible() = coldStart > 0 && android.os.SystemClock.elapsedRealtime() - coldStart < SPLASH_MS
    fun msUntilSplashEnds() = (SPLASH_MS - (android.os.SystemClock.elapsedRealtime() - coldStart)).coerceAtLeast(0)
}

class MainActivity : ComponentActivity() {
    private val openConv = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        if (savedInstanceState == null) Startup.coldStart = android.os.SystemClock.elapsedRealtime()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        Notifier.resetSummary(this)
        openConv.value = intent?.getStringExtra("conv")
        if (savedInstanceState == null) takeShare(intent)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val store = (application as WeMailApp).store
        LayerFx.window = java.lang.ref.WeakReference(window)
        setContent {
            val state by store.state.collectAsState()
            WeMailTheme(state.settings) {
                AppRoot(store, openConv.value) { openConv.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openConv.value = intent.getStringExtra("conv")
        takeShare(intent)
    }

    private fun takeShare(i: Intent?) {
        if (!ShareIn.isShare(i)) return
        val app = applicationContext
        Thread { runCatching { ShareIn.handle(app, i!!) } }.start()
    }

    override fun onResume() { super.onResume(); WeMailApp.inForeground = true; Notifier.resetSummary(this); Battery.tick++; com.egredzija.wemail.sync.PushService.refresh(this) }
    override fun onPause() { super.onPause(); WeMailApp.inForeground = false }
}

@Composable
fun AppRoot(store: com.egredzija.wemail.data.Store, openConv: String?, consumedOpen: () -> Unit) {
    val wm = LocalWm.current
    val stack = remember { mutableStateListOf<Screen>(Screen.Inbox) }
    var splash by remember { mutableStateOf(Startup.splashVisible()) }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val sync = remember { SyncController(store, appCtx) }

    LaunchedEffect(Unit) {
        if (!WeMailApp.launchSynced) {
            WeMailApp.launchSynced = true
            if (store.value.settings.syncOnLaunch && store.value.accounts.isNotEmpty()) sync.start(null, SyncMode.LAUNCH)
        }
        delay(Startup.msUntilSplashEnds())
        splash = false
    }
    LaunchedEffect(openConv) {
        if (openConv != null) {
            if (store.value.conversations.any { it.id == openConv }) {
                store.markRead(openConv)
                stack.add(Screen.Thread(openConv))
            }
            consumedOpen()
        }
    }

    val fxScope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.SideEffect {
        LayerFx.scope = fxScope
        LayerFx.prefs = { store.value.settings.let { it.layerAnim to it.layerAnimMs } }
        LayerFx.fromRight = { store.value.settings.drawerSide != "left" }
    }
    fun push(s: Screen) = LayerFx.go(true) { stack.add(s) }
    // Poništen novi mail: vrati ga u Novi mail.
    LaunchedEffect(Outbox.reopen) { Outbox.reopen?.let { stack.add(it); Outbox.reopen = null } }
    fun pop() { if (stack.size > 1) LayerFx.go(false) { if (stack.size > 1) stack.removeAt(stack.lastIndex) } }
    BackHandler(enabled = stack.size > 1) { pop() }

    Box(Modifier.fillMaxSize().background(wm.bg)) {
        LayerFx.Shot(above = false)
        Box(with(LayerFx) { Modifier.fillMaxSize().liveLayer() }.background(wm.bg)) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            when (val top = stack.last()) {
                Screen.Inbox -> InboxScreen(store, sync, ::push)
                is Screen.Thread -> ThreadScreen(store, top.convId, ::pop, ::push)
                is Screen.Compose -> ComposeScreen(store, top, ::pop)
                Screen.Settings -> SettingsScreen(store, ::pop, ::push)
                Screen.AddAccount -> AddAccountScreen(store, ::pop)
            }
        }
        }
        LayerFx.Shot(above = true)
        LaunchedEffect(Unit) { if (store.value.settings.autoUpdate) Updater.check(onLaunch = true) }
        if (!splash && stack.last() == Screen.Inbox && store.value.settings.onboarded) BatteryPrompt(store)
        if (!splash) ActionDialogs(store) { push(it) }
        // Uvod pri prvom pokretanju (preko svega).
        if (!splash && !store.value.settings.onboarded) Onboarding(store)
        // Podijeljene datoteke: novi mail ili odgovor u razgovoru.
        if (!splash && store.value.settings.onboarded) ShareSheet(store) { push(it) }
        // Nova verzija na GitHubu.
        if (Updater.showBanner && Updater.available != null && !splash) {
            Box(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 146.dp), contentAlignment = Alignment.BottomCenter) { UpdateBanner() }
        }
        // Traka slanja iznad svih ekrana, iznad polja za odgovor i kartica.
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(bottom = 84.dp), contentAlignment = Alignment.BottomCenter) {
            SendToast(store)
        }
        AnimatedVisibility(visible = splash, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(0)),
            exit = fadeOut(androidx.compose.animation.core.tween(300))) { SplashScreen() }
    }
}
