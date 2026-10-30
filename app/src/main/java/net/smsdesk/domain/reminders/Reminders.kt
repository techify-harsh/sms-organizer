package net.smsdesk.domain.reminders

import net.smsdesk.data.db.AppDatabase
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.ReminderStatus
import net.smsdesk.data.sms.ProviderSms
import net.smsdesk.domain.parse.ParserRegistry

/** Reminder cards: extracted on ingest, re-extracted by Refresh cards, closed by the user. */
class Reminders(
    private val db: AppDatabase,
    private val scheduler: ReminderScheduler,
) {
    /** Runs the parsers over one incoming SMS. Returns the card when one was created or updated. */
    suspend fun extract(sms: ProviderSms, family: String): Reminder? {
        if (!sms.incoming) return null
        val found = ParserRegistry.run(sms.body, family, sms.date) ?: return null
        val now = System.currentTimeMillis()
        val existing = db.reminders().byDedupeKey(found.dedupeKey)
        // A full sync replays old messages: never let an older SMS overwrite a card a newer one produced.
        if (existing?.sourceSmsId != null && existing.sourceSmsId != sms.id) {
            val existingAt = db.messages().get(existing.sourceSmsId)?.receivedAt ?: 0L
            if (existingAt > sms.date) {
                db.messages().setParserVersion(sms.id, ParserRegistry.VERSION)
                return existing
            }
        }
        val parserId = ParserRegistry.all.first { found.dedupeKey.startsWith(it.id + ":") }.id
        val row = ParserRegistry.toReminder(found, sms.id, family, parserId, now, existing?.id ?: 0)
            .copy(
                status = existing?.status ?: ReminderStatus.ACTIVE,
                createdAt = existing?.createdAt ?: now,
                notifiedAt = existing?.notifiedAt,
                // The parsers never set it: on a card it is the user's Remind again time, kept through a re-read.
                scheduledAt = existing?.scheduledAt,
            )
        // A delivered order closes its card instead of keeping it on the list.
        val closed = found.type == net.smsdesk.data.db.ReminderType.ORDER && net.smsdesk.domain.parse.OrderParser.isClosed(sms.body)
        val toSave = if (closed) row.copy(status = ReminderStatus.DONE) else row
        val id = db.reminders().upsert(toSave).let { if (it > 0) it else toSave.id }
        db.messages().setParserVersion(sms.id, ParserRegistry.VERSION)
        val saved = db.reminders().get(id) ?: return null
        if (saved.status == ReminderStatus.ACTIVE) scheduler.schedule(saved) else scheduler.cancel(saved.id)
        return saved
    }

    /** Refresh cards: re-run the parsers over the last 90 days of incoming messages. Returns how many cards were touched. */
    suspend fun refresh(bodies: suspend (List<Long>) -> Map<Long, ProviderSms>): Int {
        val since = System.currentTimeMillis() - 90L * 86_400_000L
        val metas = db.messages().incomingSince(since)
        val threads = db.threads().all().associateBy { it.threadId }
        var touched = 0
        for (chunk in metas.chunked(200)) {
            val smsById = bodies(chunk.map { it.smsId })
            for (m in chunk) {
                val sms = smsById[m.smsId] ?: continue
                val family = threads[m.threadId]?.senderFamily ?: continue
                if (extract(sms, family) != null) touched++
            }
        }
        // Cards from an older parser that this pass did not refresh came from an extraction we no longer make.
        val stale = db.reminders().active().filter { it.sourceSmsId != null && it.parserVersion < ParserRegistry.VERSION }
        stale.forEach { scheduler.cancel(it.id); db.reminders().delete(it.id) }
        return touched + stale.size
    }

    suspend fun setStatus(id: Long, status: String) {
        db.reminders().setStatus(id, status, System.currentTimeMillis())
        if (status != ReminderStatus.ACTIVE) scheduler.cancel(id) else db.reminders().get(id)?.let { scheduler.schedule(it) }
    }

    /**
     * Remind again (0.4.4): the card alerts once more at [at]. A typed-in reminder moves to that time; a bill, order or
     * trip keeps its own date and gets the extra alert. Returns the card as it was, for Undo ([put]).
     */
    suspend fun remindAgain(id: Long, at: Long): Reminder? {
        val old = db.reminders().get(id) ?: return null
        val moved = if (old.type == net.smsdesk.data.db.ReminderType.CUSTOM) old.copy(scheduledAt = at, dueAt = at) else old.copy(scheduledAt = at)
        put(moved.copy(updatedAt = System.currentTimeMillis()))
        return old
    }

    /** Saves a card as given and arms its alarms (Undo of a swipe). */
    suspend fun put(r: Reminder) {
        db.reminders().upsert(r)
        if (r.status == ReminderStatus.ACTIVE) scheduler.schedule(r) else scheduler.cancel(r.id)
    }

    /** A reminder the user typed in (S18). */
    suspend fun createCustom(name: String, description: String?, at: Long, smsId: Long?, family: String?): Reminder {
        val now = System.currentTimeMillis()
        val row = Reminder(
            type = net.smsdesk.data.db.ReminderType.CUSTOM,
            title = name.trim(),
            subtitle = description?.trim()?.ifBlank { null },
            scheduledAt = at,
            dueAt = at,
            sourceSmsId = smsId,
            sourceFamily = family,
            dedupeKey = "custom:$now",
            createdAt = now,
            updatedAt = now,
        )
        val id = db.reminders().upsert(row)
        val saved = db.reminders().get(id)!!
        scheduler.schedule(saved)
        return saved
    }

    suspend fun rescheduleAll() {
        db.reminders().active().forEach { scheduler.schedule(it) }
    }
}
