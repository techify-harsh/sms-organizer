package com.example.smsclone.domain

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.sms.SmsStore

/** Star, copy and delete for one or more messages. */
class MessageActions(
    private val context: Context,
    private val db: AppDatabase,
    private val store: SmsStore,
    private val bin: RecycleBin,
) {
    suspend fun star(ids: List<Long>, on: Boolean) = db.messages().setStarred(ids, on)

    /** [keepInBin] is false only for S09 rule cleanups. */
    suspend fun delete(ids: List<Long>, keepInBin: Boolean = true) {
        if (ids.isEmpty()) return
        val metas = ids.mapNotNull { db.messages().get(it) }
        if (keepInBin) bin.keep(store.byIds(ids))
        store.delete(ids)
        db.reminders().deleteForMessages(ids)
        db.messages().deleteFts(ids)
        db.messages().delete(ids)
        // Refresh snippet and unread count of each touched thread from what is left in the provider.
        val now = System.currentTimeMillis()
        for (threadId in metas.map { it.threadId }.distinct()) {
            val thread = db.threads().get(threadId) ?: continue
            val remaining = store.forThreads(listOf(threadId))
            if (remaining.isEmpty()) {
                db.messages().deleteForThreads(listOf(threadId))
                db.threads().delete(listOf(threadId))
                continue
            }
            val latest = remaining.last()
            db.threads().setSnippet(threadId, latest.body.take(160), latest.date, now)
            val unread = remaining.count { it.incoming && !it.read }
            if (unread != thread.unreadCount) db.threads().setUnread(threadId, unread, now)
        }
    }

    fun copy(text: String, sensitive: Boolean = false) {
        val clip = ClipData.newPlainText(if (sensitive) "code" else "message", text).apply {
            if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
        }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
}
