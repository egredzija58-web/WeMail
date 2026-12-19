package com.egredzija.wemail.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.egredzija.wemail.WeMailApp
import com.egredzija.wemail.data.Settings
import java.util.concurrent.TimeUnit

/** Automatska sinkronizacija svih računa u pozadini; za nove mailove šalje obavijest. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = (applicationContext as WeMailApp).store
        val s = store.value
        if (s.accounts.isEmpty()) return Result.success()
        val fresh = mutableListOf<Pair<com.egredzija.wemail.data.Conversation, com.egredzija.wemail.data.Message>>()
        var retry = false
        for (acc in s.accounts) {
            try { fresh += com.egredzija.wemail.mail.MailSync.syncAccount(applicationContext, store, acc.id) }
            catch (e: com.egredzija.wemail.mail.NeedsAuth) { /* račun je označen; korisnik se prijavi u aplikaciji */ }
            catch (e: Exception) { retry = true }
        }
        if (!WeMailApp.inForeground && fresh.isNotEmpty()) Notifier.show(applicationContext, store.value.settings, store.value.accounts, fresh)
        if (retry && fresh.isEmpty()) return Result.retry()
        return Result.success()
    }

    companion object {
        private const val NAME = "wemail_sync"

        fun schedule(ctx: Context, s: Settings) {
            val wm = WorkManager.getInstance(ctx)
            if (s.syncMinutes <= 0) { wm.cancelUniqueWork(NAME); return }
            val req = PeriodicWorkRequestBuilder<SyncWorker>(s.syncMinutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
