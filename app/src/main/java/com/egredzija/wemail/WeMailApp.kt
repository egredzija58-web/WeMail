package com.egredzija.wemail

import android.app.Application
import com.egredzija.wemail.data.Store
import com.egredzija.wemail.sync.Notifier
import com.egredzija.wemail.sync.SyncWorker

class WeMailApp : Application() {
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        store.remote = com.egredzija.wemail.mail.MailSync.remote(this, store)
        Notifier.createChannels(this)
        SyncWorker.schedule(this, store.value.settings)
        com.egredzija.wemail.sync.PushService.refresh(this)
    }

    companion object {
        @Volatile var inForeground: Boolean = false
        /** Sinkronizacija pri pokretanju samo jednom po pokretanju aplikacije. */
        @Volatile var launchSynced: Boolean = false
    }
}
