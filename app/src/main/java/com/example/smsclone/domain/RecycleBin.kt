package com.example.smsclone.domain

import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.BinnedSms
import com.example.smsclone.data.sms.ProviderSms
import com.example.smsclone.data.sms.SmsStore

/**
 * Fix #5 (fixes.md): deleted messages wait here 30 days before they go for good. The provider row is removed on delete,
 * as the user expects, so the bin keeps a full copy and restore writes a new provider row from it. Message rules
 * (S09 auto-delete) skip the bin: the user already chose to clear those.
 */
class RecycleBin(private val db: AppDatabase, private val store: SmsStore, private val ingest: Ingest) {

    /** Copies the rows into the bin; call before the provider delete. Returns the bin ids, for an Undo. */
    suspend fun keep(rows: List<ProviderSms>, now: Long = System.currentTimeMillis()): List<Long> {
        if (rows.isEmpty()) return emptyList()
        val metas = rows.mapNotNull { db.messages().get(it.id) }.associateBy { it.smsId }
        val threads = metas.values.map { it.threadId }.distinct().mapNotNull { db.threads().get(it) }.associateBy { it.threadId }
        return db.bin().insertAll(
            rows.map { sms ->
                val meta = metas[sms.id]
                val thread = threads[meta?.threadId ?: sms.threadId]
                BinnedSms(
                    address = sms.address,
                    senderFamily = thread?.senderFamily ?: sms.address,
                    displayName = thread?.displayName ?: sms.address,
                    body = sms.body,
                    date = sms.date,
                    type = sms.type,
                    read = sms.read,
                    subId = sms.subId,
                    starred = meta?.starred ?: false,
                    deletedAt = now,
                )
            },
        )
    }

    /** Writes the messages back into the provider and the app's tables, oldest first. Returns how many came back. */
    suspend fun restore(ids: List<Long>): Int {
        val rows = db.bin().byIds(ids)
        var restored = 0
        for (r in rows) {
            val id = store.insertRestored(r.address, r.body, r.date, r.type, r.read, r.subId) ?: continue
            ingest.ingest(id) ?: continue
            if (r.starred) db.messages().setStarred(listOf(id), true)
            restored++
        }
        db.bin().delete(rows.map { it.id })
        return restored
    }

    suspend fun deleteForever(ids: List<Long>) = db.bin().delete(ids)
    suspend fun empty() = db.bin().clear()

    /** Daily, from the retention job. */
    suspend fun purge(now: Long = System.currentTimeMillis()): Int = db.bin().purgeBefore(now - KEEP_DAYS * DAY_MS)

    companion object {
        const val KEEP_DAYS = 30
        const val DAY_MS = 86_400_000L

        fun daysLeft(deletedAt: Long, now: Long): Int = (KEEP_DAYS - ((now - deletedAt) / DAY_MS).toInt()).coerceAtLeast(0)
    }
}
