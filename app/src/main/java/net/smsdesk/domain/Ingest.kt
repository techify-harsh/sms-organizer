package net.smsdesk.domain

import android.content.Context
import android.provider.Telephony.Sms
import net.smsdesk.data.db.AppDatabase
import net.smsdesk.data.db.Category
import net.smsdesk.data.db.CategorySource
import net.smsdesk.data.db.FinanceEvent
import net.smsdesk.data.db.MessageFts
import net.smsdesk.data.db.MessageMeta
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.SenderRule
import net.smsdesk.data.db.ThreadMeta
import net.smsdesk.data.sms.ProviderSms
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.data.sms.SmsStore
import net.smsdesk.domain.finance.Finance
import net.smsdesk.domain.reminders.Reminders
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest

/** Turns one provider row into Room rows: thread, message meta, FTS mirror. Idempotent per sms id. */
class Ingest(
    private val context: Context,
    private val db: AppDatabase,
    private val store: SmsStore,
    private val contacts: ContactResolver,
    private val reminders: Reminders,
    private val finance: Finance,
) {
    /** [alreadyIngested]: this very provider row was ingested a moment earlier (the foreground sync can win the race). */
    data class Result(
        val thread: ThreadMeta,
        val message: MessageMeta,
        val sms: ProviderSms,
        val isNew: Boolean,
        val reminder: Reminder? = null,
        val alreadyIngested: Boolean = false,
        /** A money SMS the Finance parser read: amount, direction, merchant, for the notification. */
        val finance: FinanceEvent? = null,
        /** The account [finance] belongs to, as the Finance page names it ("HDFC XX8045"). */
        val financeAccount: String? = null,
        /** How far to trust the sender of this message; red drops the money and bill summaries from the notification. */
        val trust: SenderTrust.Verdict = SenderTrust.Verdict(SenderTrust.Level.NONE),
    )

    // One message at a time: the receiver and the sync that runs when the app opens can reach the same row together,
    // and the loser used to see "not new" (no notification) and no card.
    private val lock = Mutex()

    suspend fun ingest(smsId: Long): Result? {
        val sms = store.get(smsId) ?: return null
        return ingest(sms)
    }

    suspend fun ingest(sms: ProviderSms, rulesCache: List<SenderRule>? = null): Result? = lock.withLock { ingestLocked(sms, rulesCache) }

    /**
     * Many rows in one Room transaction, so the inbox's observers re-query once per batch instead of three times per
     * message (18,000 restored SMS used to queue ~55,000 refreshes). The lock comes first: an arrival holding it never
     * waits on this transaction while this waits on the lock.
     */
    suspend fun ingestAll(batch: List<ProviderSms>, rulesCache: List<SenderRule>? = null) {
        if (batch.isEmpty()) return
        lock.withLock {
            db.withTransaction {
                val rules = rulesCache ?: db.rules().all()
                for (sms in batch) ingestLocked(sms, rules)
            }
        }
    }

    private suspend fun ingestLocked(sms: ProviderSms, rulesCache: List<SenderRule>?): Result? {
        seedBuiltinRules()
        val rules = rulesCache ?: db.rules().all()
        val sender = SenderNormalizer.normalize(sms.address)
        val now = System.currentTimeMillis()
        val existing = db.threads().get(sms.threadId)

        val group = SenderNormalizer.isGroup(sender.family)
        val decision = if (existing != null && existing.categorySource == CategorySource.USER) {
            Classifier.Decision(existing.category, CategorySource.USER, existing.categoryReason)
        } else if (existing != null && !sms.incoming) {
            Classifier.Decision(existing.category, existing.categorySource, existing.categoryReason)
        } else if (group) {
            // S28: a group the user wrote to is people, whatever the words say.
            Classifier.Decision(Category.PERSONAL, CategorySource.DEFAULT, null)
        } else {
            Classifier.classify(sender, sms.address, sms.body, rules, sms.date)
        }

        val otp = if (sms.incoming) Otp.find(sms.body) else null
        val meta = MessageMeta(
            smsId = sms.id,
            threadId = sms.threadId,
            address = sms.address,
            receivedAt = sms.date,
            direction = if (sms.incoming) "in" else "out",
            isOtp = otp != null,
            otpCode = otp,
            bodyHash = hash(sms.body),
            delivery = if (sms.incoming) null else Delivery.fromProviderStatus(sms.status),
            createdAt = now,
            subId = sms.subId,
        )
        // The provider reuses ids once its newest rows are deleted, by another app or by hand. A Room row under this id
        // with another body or sender belongs to the old message: drop it, or this arrival reads as "already seen".
        db.messages().get(sms.id)?.takeIf { it.bodyHash != meta.bodyHash || it.address != meta.address }?.let {
            db.reminders().deleteForMessages(listOf(sms.id))
            db.messages().deleteFts(listOf(sms.id))
            db.messages().delete(listOf(sms.id))
        }
        val inserted = db.messages().insertIgnore(meta) != -1L
        if (inserted) db.messages().insertFts(MessageFts(sms.id, sms.body))

        val contactName = if (sender.isPhone) contacts.lookupName(sender.family) else null
        val displayName = if (group) {
            SenderNormalizer.groupMembers(sender.family).joinToString(", ") { contacts.lookupName(it) ?: SenderNormalizer.displayPhone(it) }
        } else if (sender.isPhone) {
            contactName ?: SenderNormalizer.displayPhone(sender.family)
        } else sms.address.trim() // the full sender ID as received, never a friendly name
        val trust = if (sms.incoming) SenderTrust.assess(sms.address, sms.body, sms.date, isContact = contactName != null) else SenderTrust.Verdict(SenderTrust.Level.NONE)

        val thread = ThreadMeta(
            threadId = sms.threadId,
            senderFamily = sender.family,
            displayName = displayName,
            address = sms.address,
            category = decision.category,
            categorySource = decision.source,
            categoryReason = decision.reason,
            pinned = existing?.pinned ?: false,
            muted = existing?.muted ?: false,
            blocked = existing?.blocked ?: false,
            // A new incoming message brings an archived sender back to the inbox.
            archived = if (inserted && sms.incoming) false else existing?.archived ?: false,
            lastMessageAt = maxOf(existing?.lastMessageAt ?: 0L, sms.date),
            unreadCount = (existing?.unreadCount ?: 0) + if (inserted && sms.incoming && !sms.read) 1 else 0,
            snippet = if (sms.date >= (existing?.lastMessageAt ?: 0L)) sms.body.take(160) else existing?.snippet ?: sms.body.take(160),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        db.threads().upsert(thread)
        // Finance: a bank SMS becomes (or, under a reused id, stops being) a parsed money row.
        val recorded = if (inserted && sms.incoming) finance.record(sms, sender) else null
        val alreadyIngested = !inserted && db.messages().get(sms.id) != null
        val money = recorded ?: if (alreadyIngested && sms.incoming) db.finance().get(sms.id) else null
        val reminder = when {
            // A red sender gets no card: a fake bill's Pay button would open the fraudster's link.
            inserted && sms.incoming && !thread.blocked && !trust.red -> try { reminders.extract(sms, sender.family) } catch (e: Exception) { null }
            alreadyIngested && sms.incoming -> db.reminders().bySourceSms(sms.id)
            else -> null
        }
        return Result(thread, db.messages().get(sms.id) ?: meta, sms, inserted, reminder, alreadyIngested, money, money?.let(finance::accountName), trust)
    }

    /** Imports everything in the provider that Room does not know yet, then fixes unread counts. */
    suspend fun fullSync() {
        seedBuiltinRules()
        backfillFinance()
        val known = db.messages().allIds().toHashSet()
        val rules = db.rules().all()
        val all = store.all()
        // Once per rules version: every bank SMS already here is parsed again. Under the lock, so an arrival's row
        // written meanwhile is not wiped by the rebuild.
        lock.withLock { finance.reparseIfNeeded(all) }
        all.filter { it.id !in known }.chunked(BATCH).forEach { ingestAll(it, rules) }
        val unread = store.unreadCountsByThread()
        val now = System.currentTimeMillis()
        val threadIds = all.map { it.threadId }.distinct()
        for (t in db.threads().all()) {
            val c = unread[t.threadId] ?: 0
            if (c != t.unreadCount) db.threads().setUnread(t.threadId, c, now)
        }
        if (threadIds.isNotEmpty()) db.threads().deleteNotIn(threadIds)
    }

    /** Finance's Refresh: parse every bank SMS again with the current rules. */
    suspend fun refreshFinance() {
        val all = store.all()
        lock.withLock { finance.reparseIfNeeded(all, force = true) }
    }

    suspend fun markFamilyRead(family: String) {
        val threads = db.threads().byFamily(family)
        store.markThreadsRead(threads.map { it.threadId })
        db.threads().markFamilyRead(family, System.currentTimeMillis())
    }

    /**
     * Once, on the first sync of 0.3: every chat the app sorted itself is decided again from its latest incoming
     * message under the sender-ID rules, so a shop or an ID without an operator code leaves Transactions. Moves the
     * user made stay (the v8 migration already took back a move to Transactions on an unregistered ID).
     */
    private suspend fun backfillFinance() {
        val prefs = context.getSharedPreferences(MIGRATIONS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(FINANCE_BACKFILL, false)) return
        val now = System.currentTimeMillis()
        val rules = db.rules().all()
        for (t in db.threads().all()) {
            if (t.categorySource == CategorySource.USER || t.senderFamily.startsWith("+") || SenderNormalizer.isGroup(t.senderFamily)) continue
            val latest = store.forThreads(listOf(t.threadId)).lastOrNull { it.incoming } ?: continue
            // A chat quiet since before July 2025 keeps its tab: the sender-ID rules judge only what came after.
            if (latest.date < MoneySenders.SUFFIX_CUTOFF) continue
            val d = Classifier.classify(SenderNormalizer.normalize(latest.address), latest.address, latest.body, rules, latest.date)
            if (d.category != t.category || d.reason != t.categoryReason) {
                db.threads().setCategory(listOf(t.senderFamily), d.category, d.source, d.reason, now)
            }
        }
        prefs.edit().putBoolean(FINANCE_BACKFILL, true).apply()
    }

    private suspend fun seedBuiltinRules() {
        if (db.rules().count() > 0) return
        val now = System.currentTimeMillis()
        db.rules().insertAll(
            listOf("reply stop", "unsubscribe", "% off", "use code", "shop now", "flat ", "cashback").map {
                SenderRule(pattern = it, matchType = "keyword", category = Category.PROMOTIONS, createdBy = "builtin", createdAt = now)
            },
        )
    }

    private fun hash(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }.take(16)
    }

    companion object {
        private const val MIGRATIONS = "migrations"
        private const val FINANCE_BACKFILL = "sender_id_v3_done"
        /** Rows per transaction: big enough to stop the refresh storm, small enough that an arrival waits well under a second. */
        const val BATCH = 200

        fun isIncomingType(type: Int) = type == Sms.MESSAGE_TYPE_INBOX
    }
}
