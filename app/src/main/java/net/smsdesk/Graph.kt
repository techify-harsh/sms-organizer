package net.smsdesk

import android.content.Context
import net.smsdesk.data.db.AppDatabase
import net.smsdesk.data.settings.Settings
import net.smsdesk.data.sms.SmsStore
import net.smsdesk.domain.ContactResolver
import net.smsdesk.domain.Inbound
import net.smsdesk.domain.Ingest
import net.smsdesk.domain.RecycleBin
import net.smsdesk.domain.MessageActions
import net.smsdesk.domain.QuickReplies
import net.smsdesk.domain.ScheduledSender
import net.smsdesk.domain.backup.Backup
import net.smsdesk.domain.finance.Finance
import net.smsdesk.domain.Search
import net.smsdesk.domain.SmsSender
import net.smsdesk.domain.ThreadActions
import net.smsdesk.domain.reminders.ReminderScheduler
import net.smsdesk.domain.reminders.Reminders
import net.smsdesk.notify.Notifier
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
        backup = Backup(appContext, db, store, ingest, reminders, settings, scheduledSender, scope)
    }
}
