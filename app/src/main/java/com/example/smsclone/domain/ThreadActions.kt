package com.example.smsclone.domain

import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.db.SenderRule
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.notify.Notifier

/** Everything the thread selection bar and the conversation menu can do to a sender family. */
class ThreadActions(
    private val db: AppDatabase,
    private val store: SmsStore,
    private val notifier: Notifier,
    private val bin: RecycleBin? = null,
) {
    /** Chats without an operator code never go to Transactions, even by hand: those [families] are skipped. */
    suspend fun move(requested: List<String>, category: String, moveFuture: Boolean) {
        val families = requested.filter { Classifier.allowed(category, SenderNormalizer.normalize(it)) }
        if (families.isEmpty()) return
        val now = System.currentTimeMillis()
        db.threads().setCategory(families, category, CategorySource.USER, now.toString(), now)
        for (family in families) {
            if (moveFuture) {
                db.rules().upsert(SenderRule(pattern = family, matchType = "family", category = category, moveFuture = true, createdBy = "user", createdAt = now))
            } else {
                db.rules().deleteUserRule(family, "family")
            }
        }
    }

    suspend fun pin(families: List<String>, on: Boolean) = db.threads().setPinned(families, on, System.currentTimeMillis())

    suspend fun mute(families: List<String>, on: Boolean) = db.threads().setMuted(families, on, System.currentTimeMillis())

    suspend fun archive(families: List<String>, on: Boolean) = db.threads().setArchived(families, on, System.currentTimeMillis())

    suspend fun block(families: List<String>, on: Boolean) {
        db.threads().setBlocked(families, on, System.currentTimeMillis())
        if (on) families.forEach { notifier.cancel(it) }
    }

    suspend fun markUnread(families: List<String>) {
        val now = System.currentTimeMillis()
        for (family in families) {
            val latest = db.threads().byFamily(family).firstOrNull() ?: continue
            store.markLatestUnread(listOf(latest.threadId))
            db.threads().setUnread(latest.threadId, maxOf(1, latest.unreadCount), now)
        }
    }

    suspend fun markRead(families: List<String>) {
        val threads = db.threads().byFamilies(families)
        store.markThreadsRead(threads.map { it.threadId })
        val now = System.currentTimeMillis()
        families.forEach { db.threads().markFamilyRead(it, now); notifier.cancel(it) }
    }

    /** Removes the family from the provider and from Room, reminders included. Returns the bin ids it kept. */
    suspend fun delete(families: List<String>): List<Long> {
        val threads = db.threads().byFamilies(families)
        val threadIds = threads.map { it.threadId }
        if (threadIds.isEmpty()) return emptyList()
        val smsIds = db.messages().forThreads(threadIds).map { it.smsId }
        val binIds = bin?.keep(store.forThreads(threadIds)).orEmpty()
        store.deleteThreads(threadIds)
        db.reminders().deleteForMessages(smsIds)
        db.messages().deleteFts(smsIds)
        db.messages().deleteForThreads(threadIds)
        db.threads().delete(threadIds)
        families.forEach { notifier.cancel(it) }
        return binIds
    }
}
