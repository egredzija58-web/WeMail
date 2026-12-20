package com.egredzija.wemail.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.egredzija.wemail.R
import com.egredzija.wemail.WeMailApp
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.Provider
import com.egredzija.wemail.i18n.t
import com.egredzija.wemail.mail.ImapMail
import com.egredzija.wemail.mail.MailSync
import com.egredzija.wemail.mail.MsOAuth
import com.egredzija.wemail.mail.NeedsAuth
import com.sun.mail.imap.IMAPFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.mail.Folder
import javax.mail.Session
import javax.mail.event.MessageCountAdapter
import javax.mail.event.MessageCountEvent

/**
 * Instant obavijesti: za svaki račun stalna IMAP IDLE veza na Pristiglu poštu.
 * Kad stigne mail, račun se odmah sinkronizira i (ako aplikacija nije otvorena) pokaže se obavijest.
 * Gmail i Microsoft se prijavljuju tokenom (XOAUTH2), ostali lozinkom.
 */
class PushService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val pending = ConcurrentHashMap<String, Job>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, t("Instant obavijesti (veza)"), NotificationManager.IMPORTANCE_MIN).apply {
            setShowBadge(false); setSound(null, null); enableVibration(false)
        })
        val open = PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat_wemail)
            .setContentTitle(t("WeMail čeka nove mailove"))
            .setContentText(t("Ovu obavijest možeš sakriti u postavkama obavijesti."))
            .setContentIntent(open).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = (application as WeMailApp).store
        val s = store.value
        if (!s.settings.instant || s.accounts.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        val ids = s.accounts.map { it.id }.toSet()
        jobs.keys.filter { it !in ids }.forEach { jobs.remove(it)?.cancel() }
        // Nova prijava ili promijenjen račun: veza se otvara ponovno.
        if (intent?.getBooleanExtra(EXTRA_RESTART, false) == true) { jobs.values.forEach { it.cancel() }; jobs.clear() }
        for (id in ids) if (jobs[id]?.isActive != true) jobs[id] = scope.launch { loop(id) }
        return START_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private suspend fun loop(accountId: String) {
        var wait = 15_000L
        while (scope.isActive) {
            val store = (application as WeMailApp).store
            val acc = store.value.accounts.find { it.id == accountId } ?: return
            if (acc.needsAuth) { delay(5 * 60_000L); continue }
            try {
                idle(acc)
                wait = 15_000L
            } catch (e: NeedsAuth) {
                delay(5 * 60_000L)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                delay(wait); wait = (wait * 2).coerceAtMost(5 * 60_000L)
            }
        }
    }

    private fun idle(acc: Account) {
        val store = (application as WeMailApp).store
        val gmail = acc.provider == Provider.GMAIL
        val (user, pass) = if (gmail) acc.email to MailSync.gmailToken(this, store, acc) else ImapMail.credentials(store, acc)
        val host = if (gmail) "imap.gmail.com" else acc.imapHost
        val port = if (gmail) 993 else acc.imapPort
        val proto = if (port == 143) "imap" else "imaps"
        val props = Properties().apply {
            put("mail.store.protocol", proto)
            put("mail.$proto.host", host); put("mail.$proto.port", port.toString())
            put("mail.$proto.connectiontimeout", "20000"); put("mail.$proto.timeout", "1800000")
            put("mail.$proto.ssl.checkserveridentity", "true")
            if (proto == "imap") { put("mail.imap.starttls.enable", "true"); put("mail.imap.starttls.required", "true") }
            if (gmail || acc.auth == "ms") {
                put("mail.$proto.auth.mechanisms", "XOAUTH2"); put("mail.$proto.auth.login.disable", "true"); put("mail.$proto.auth.plain.disable", "true")
            }
        }
        val st = Session.getInstance(props).getStore(proto)
        st.connect(host, port, user, pass)
        try {
            val folder = st.getFolder("INBOX") as IMAPFolder
            folder.open(Folder.READ_ONLY)
            folder.addMessageCountListener(object : MessageCountAdapter() {
                override fun messagesAdded(e: MessageCountEvent) { onNewMail(acc.id) }
            })
            // Veza se obnavlja svakih 9 minuta (poslužitelji prekidaju predugi IDLE); token se tada osvježi.
            val started = System.currentTimeMillis()
            val keepAlive = scope.launch {
                delay(9 * 60_000L)
                runCatching { folder.messageCount }
            }
            try {
                while (folder.isOpen && System.currentTimeMillis() - started < 9 * 60_000L) folder.idle(false)
            } finally { keepAlive.cancel(); runCatching { folder.close(false) } }
        } finally { runCatching { st.close() } }
    }

    /** Nekoliko mailova zaredom → jedna sinkronizacija. */
    private fun onNewMail(accountId: String) {
        pending[accountId]?.cancel()
        pending[accountId] = scope.launch {
            delay(1500)
            val store = (application as WeMailApp).store
            val fresh = runCatching { MailSync.syncAccount(applicationContext, store, accountId) }.getOrDefault(emptyList())
            if (!WeMailApp.inForeground && fresh.isNotEmpty())
                Notifier.show(applicationContext, store.value.settings, store.value.accounts, fresh)
        }
    }

    companion object {
        private const val CH = "push"
        private const val ID = 4401
        private const val EXTRA_RESTART = "restart"

        /** Pokreni, osvježi ili zaustavi uslugu prema postavkama. */
        fun refresh(ctx: Context, restart: Boolean = false) {
            val store = (ctx.applicationContext as WeMailApp).store
            val s = store.value
            val i = Intent(ctx, PushService::class.java).putExtra(EXTRA_RESTART, restart)
            if (s.settings.instant && s.accounts.isNotEmpty()) runCatching { ctx.startForegroundService(i) }
            else ctx.stopService(i)
        }
    }
}

/** Nakon paljenja telefona ili nadogradnje aplikacije ponovno pokreni instant obavijesti. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { PushService.refresh(ctx) }
}
