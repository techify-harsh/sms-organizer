package com.example.smsclone

import android.content.Context
import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.domain.ContactResolver
import com.example.smsclone.domain.Inbound
import com.example.smsclone.domain.Ingest
import com.example.smsclone.domain.SmsSender
import com.example.smsclone.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-wired object graph. Small enough for milestone 1; swap for Hilt when the graph grows. */
object Graph {
    lateinit var appContext: Context
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var store: SmsStore
        private set
    lateinit var contacts: ContactResolver
        private set
    lateinit var ingest: Ingest
        private set
    lateinit var notifier: Notifier
        private set
    lateinit var sender: SmsSender
        private set
    lateinit var inbound: Inbound
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        if (this::db.isInitialized) return
        appContext = context.applicationContext
        db = AppDatabase.build(appContext)
        store = SmsStore(appContext)
        contacts = ContactResolver(appContext)
        ingest = Ingest(appContext, db, store, contacts)
        notifier = Notifier(appContext)
        sender = SmsSender(appContext, store, ingest)
        inbound = Inbound(store, ingest, notifier)
    }
}
