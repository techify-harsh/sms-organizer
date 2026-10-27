package com.example.smsclone.domain

import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.QuickReply

/** The editable list of one-tap replies. Our own defaults; the user can rewrite them all. */
class QuickReplies(private val db: AppDatabase) {
    suspend fun ensureSeeded() {
        if (db.quickReplies().count() > 0) return
        db.quickReplies().insertAll(DEFAULTS.mapIndexed { i, t -> QuickReply(text = t, position = i) })
    }

    suspend fun add(text: String) {
        val next = (db.quickReplies().all().maxOfOrNull { it.position } ?: -1) + 1
        db.quickReplies().upsert(QuickReply(text = text.trim(), position = next))
    }

    suspend fun update(id: Long, text: String) {
        val row = db.quickReplies().all().firstOrNull { it.id == id } ?: return
        db.quickReplies().upsert(row.copy(text = text.trim()))
    }

    suspend fun remove(id: Long) = db.quickReplies().delete(id)

    suspend fun resetToDefaults() {
        db.quickReplies().clear()
        db.quickReplies().insertAll(DEFAULTS.mapIndexed { i, t -> QuickReply(text = t, position = i) })
    }

    companion object {
        val DEFAULTS = listOf("Will call you back soon", "In a meeting, will reply later", "On my way", "Running a little late", "Thanks!")
    }
}
