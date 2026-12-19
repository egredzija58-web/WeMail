package com.egredzija.wemail.sync

import com.egredzija.wemail.i18n.t
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.egredzija.wemail.R
import com.egredzija.wemail.data.Account
import com.egredzija.wemail.data.Conversation
import com.egredzija.wemail.data.Message
import com.egredzija.wemail.data.NotifMode
import com.egredzija.wemail.data.Settings
import com.egredzija.wemail.ui.MainActivity
import java.time.LocalTime

/**
 * Ponašanje preuzeto iz gWorka:
 * - svaki način ima svoj kanal (Android ne da promijeniti važnost kanala nakon stvaranja),
 * - noćni mod šalje sve na nečujni kanal,
 * - sve obavijesti su u jednoj grupi sa sažetkom; zvoni samo pojedini mail,
 * - isti mail javlja se samo jednom,
 * - pri otvaranju aplikacije sažetak kreće ispočetka.
 */
object Notifier {
    private const val CH_SYSTEM = "wm_system"
    private const val CH_QUIET = "wm_quiet"
    private const val CH_VIBRATE = "wm_vibrate"
    private const val CH_SILENT = "wm_silent"
    private const val CH_SEND = "wm_send"
    private const val GROUP = "wemail_all"
    private const val SUMMARY_ID = 900_000
    private const val ORANGE = 0xFFE95420.toInt()

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SYSTEM, t("Novi mailovi (sistemski)"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_QUIET, t("Novi mailovi (tiho)"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); vibrationPattern = longArrayOf(0)
        })
        nm.createNotificationChannel(NotificationChannel(CH_VIBRATE, t("Novi mailovi (samo vibracija)"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(true); vibrationPattern = longArrayOf(0, 250, 120, 250)
        })
        nm.createNotificationChannel(NotificationChannel(CH_SEND, t("Neuspjelo slanje"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SILENT, t("Novi mailovi (nečujno)"), NotificationManager.IMPORTANCE_MIN).apply {
            setSound(null, null); enableVibration(false); setShowBadge(true)
        })
    }

    fun inNight(s: Settings): Boolean {
        if (!s.nightEnabled) return false
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        return if (s.nightFrom <= s.nightTo) now in s.nightFrom until s.nightTo else now >= s.nightFrom || now < s.nightTo
    }

    private fun channelFor(acc: Account, s: Settings): String {
        if (inNight(s)) return CH_SILENT
        return when (acc.notif) {
            NotifMode.SYSTEM -> CH_SYSTEM
            NotifMode.QUIET -> CH_QUIET
            NotifMode.VIBRATE -> CH_VIBRATE
            NotifMode.SILENT -> CH_SILENT
        }
    }

    @Synchronized
    private fun firstTime(ctx: Context, msgId: String): Boolean {
        val sp = ctx.getSharedPreferences("wemail_seen", Context.MODE_PRIVATE)
        val old = sp.getStringSet("ids", emptySet()) ?: emptySet()
        if (msgId in old) return false
        sp.edit().putStringSet("ids", (old.toList().takeLast(500) + msgId).toSet()).apply()
        return true
    }

    fun show(ctx: Context, s: Settings, accounts: List<Account>, items: List<Pair<Conversation, Message>>) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = NotificationManagerCompat.from(ctx)
        val sp = ctx.getSharedPreferences("wemail_notif", Context.MODE_PRIVATE)
        for ((conv, msg) in items) {
            if (conv.muted || msg.mine) continue
            val acc = accounts.find { it.id == conv.accountId } ?: continue
            if (!firstTime(ctx, msg.id)) continue
            val channel = channelFor(acc, s)
            val open = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("conv", conv.id)
            }
            val pi = PendingIntent.getActivity(ctx, conv.id.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat_wemail)
                .setContentTitle(msg.from.name)
                .setContentText(conv.subject + " — " + msg.body)
                .setSubText(acc.name)
                .setStyle(NotificationCompat.BigTextStyle().bigText(conv.subject + "\n" + msg.body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setColor(ORANGE)
                .setGroup(GROUP)
                .setWhen(msg.time)
                .setCategory(NotificationCompat.CATEGORY_EMAIL)
                .build()
            nm.notify(msg.id.hashCode(), n)

            val lines = (listOf("${msg.from.name} — ${conv.subject}".take(120)) +
                (sp.getString("lines", "") ?: "").split("\n").filter { it.isNotBlank() }).take(6)
            val total = sp.getInt("count", 0) + 1
            sp.edit().putString("lines", lines.joinToString("\n")).putInt("count", total).apply()
            val inbox = NotificationCompat.InboxStyle().setSummaryText("WeMail")
            lines.forEach { inbox.addLine(it) }
            val summary = NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat_wemail)
                .setContentTitle(if (total > 1) t("{0} novih mailova", total) else msg.from.name)
                .setContentText(if (total > 1) lines.first() else conv.subject)
                .setStyle(inbox)
                .setColor(ORANGE)
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setContentIntent(PendingIntent.getActivity(ctx, SUMMARY_ID,
                    Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build()
            nm.notify(SUMMARY_ID, summary)
        }
    }

    /** Mail nije poslan dok aplikacija nije otvorena. Za uspješno slanje nema obavijesti. */
    fun sendFailed(ctx: Context, item: com.egredzija.wemail.ui.Outbox.Item) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val id = ("send" + item.msgId).hashCode()
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("conv", item.convId)
        }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val retry = PendingIntent.getBroadcast(ctx, id, Intent(ctx, com.egredzija.wemail.ui.SendRetryReceiver::class.java)
            .putExtra("conv", item.convId).putExtra("msg", item.msgId), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = t("{0} → {1}\nNema veze s poslužiteljem. Mail čeka u Izlaznoj pošti.", item.subject, item.to)
        val n = NotificationCompat.Builder(ctx, CH_SEND)
            .setSmallIcon(R.drawable.ic_stat_wemail)
            .setContentTitle(t("Mail nije poslan"))
            .setContentText("${item.subject} → ${item.to}")
            .setSubText(item.accountName)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(ORANGE)
            .setContentIntent(open)
            .addAction(0, t("Pokušaj ponovno"), retry)
            .addAction(0, t("Otvori"), open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    fun cancelSendFailed(ctx: Context, msgId: String) = NotificationManagerCompat.from(ctx).cancel(("send" + msgId).hashCode())

    /** Pri otvaranju aplikacije zaboravi retke sažetka. */
    fun resetSummary(ctx: Context) {
        ctx.getSharedPreferences("wemail_notif", Context.MODE_PRIVATE).edit().remove("lines").remove("count").apply()
    }
}
