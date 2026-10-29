package com.example.smsclone

import android.content.Context
import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.settings.Settings
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.domain.ContactResolver
import com.example.smsclone.domain.Inbound
import com.example.smsclone.domain.Ingest
import com.example.smsclone.domain.RecycleBin
import com.example.smsclone.domain.MessageActions
import com.example.smsclone.domain.QuickReplies
import com.example.smsclone.domain.ScheduledSender
import com.example.smsclone.domain.backup.Backup
import com.example.smsclone.domain.finance.Finance
import com.example.smsclone.domain.Search
import com.example.smsclone.domain.SmsSender
import com.example.smsclone.domain.ThreadActions
import com.example.smsclone.domain.reminders.ReminderScheduler
import com.example.smsclone.domain.reminders.Reminders
import com.example.smsclone.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-wired object graph. Still small enough to read in one screen; Hilt when WorkManager arrives. */
object Graph {
    lateinit var appContext: Context
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var settings: Settings
        private set
    lateinit var store: SmsStore
        private set
    lateinit var contacts: ContactResolver
        private set
    lateinit var scheduler: ReminderScheduler
        private set
    lateinit var reminders: Reminders
        private set
    lateinit var finance: Finance
        private set
    lateinit var ingest: Ingest
        private set
    lateinit var notifier: Notifier
        private set
    lateinit var sender: SmsSender
        private set
    lateinit var inbound: Inbound
        private set
    lateinit var threadActions: ThreadActions
        private set
    lateinit var messageActions: MessageActions
    lateinit var recycleBin: RecycleBin
        private set
    lateinit var search: Search
        private set
    lateinit var scheduledSender: ScheduledSender
        private set
    lateinit var quickReplies: QuickReplies
        private set
    lateinit var backup: Backup
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        if (this::db.isInitialized) return
        appContext = context.applicationContext
        db = AppDatabase.build(appContext)
        settings = Settings(appContext)
        store = SmsStore(appContext)
        contacts = ContactResolver(appContext)
        scheduler = ReminderScheduler(appContext)
        reminders = Reminders(db, scheduler)
        finance = Finance(appContext, db)
        ingest = Ingest(appContext, db, store, contacts, reminders, finance)
        notifier = Notifier(appContext)
        sender = SmsSender(appContext, store, ingest)
        inbound = Inbound(appContext, store, ingest, notifier, settings)
        recycleBin = RecycleBin(db, store, ingest)
        threadActions = ThreadActions(db, store, notifier, recycleBin)
        messageActions = MessageActions(appContext, db, store, recycleBin)
        search = Search(db)
        scheduledSender = ScheduledSender(db, sender, scheduler)
        quickReplies = QuickReplies(db)
        backup = Backup(appContext, db, store, ingest, reminders, settings, scheduledSender)
    }
}
