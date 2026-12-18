package com.egredzija.wemail.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.egredzija.wemail.WeMailApp
import com.egredzija.wemail.data.FakeMail
import com.egredzija.wemail.data.Settings
import java.util.concurrent.TimeUnit

/** Automatska sinkronizacija. U testnoj verziji samo „povuče” jedan lažni mail. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = (applicationContext as WeMailApp).store
        val s = store.value
        if (s.accounts.isEmpty()) return Result.success()
        val acc = s.accounts.random()
        val fresh = FakeMail.generate(store, listOf(acc.id), 1..1)
        if (!WeMailApp.inForeground) Notifier.show(applicationContext, store.value.settings, store.value.accounts, fresh)
        return Result.success()
    }

    companion object {
        private const val NAME = "wemail_sync"

        fun schedule(ctx: Context, s: Settings) {
            val wm = WorkManager.getInstance(ctx)
            if (s.syncMinutes <= 0) { wm.cancelUniqueWork(NAME); return }
            val req = PeriodicWorkRequestBuilder<SyncWorker>(s.syncMinutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES).build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
