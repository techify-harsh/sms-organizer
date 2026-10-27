package com.example.smsclone.domain

import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.ScheduledSms
import com.example.smsclone.data.db.ScheduledStatus
import com.example.smsclone.domain.reminders.ReminderScheduler

/** S23: send later. One row per message, one exact alarm per row, status moves pending -> sending -> sent / failed. */
class ScheduledSender(
    private val db: AppDatabase,
    private val sender: SmsSender,
    private val scheduler: ReminderScheduler,
) {
    suspend fun schedule(address: String, family: String, body: String, sendAt: Long): ScheduledSms {
        val now = System.currentTimeMillis()
        val id = db.scheduled().upsert(ScheduledSms(address = address, senderFamily = family, body = body.trim(), sendAt = sendAt, createdAt = now, updatedAt = now))
        scheduler.scheduleSms(id, sendAt)
        return db.scheduled().get(id)!!
    }

    suspend fun cancel(id: Long) {
        scheduler.cancelSms(id)
        db.scheduled().setStatus(id, ScheduledStatus.CANCELLED, System.currentTimeMillis())
    }

    /** The alarm fired, or the user tapped Send now. Idempotent: only a pending row is sent. */
    suspend fun fire(id: Long) {
        val row = db.scheduled().get(id) ?: return
        if (row.status != ScheduledStatus.PENDING) return
        val now = System.currentTimeMillis()
        db.scheduled().setStatus(id, ScheduledStatus.SENDING, now, attempt = 1)
        scheduler.cancelSms(id)
        val smsId = try { sender.send(row.address, row.body) } catch (e: Exception) { null }
        if (smsId != null) {
            db.scheduled().setStatus(id, ScheduledStatus.SENT, System.currentTimeMillis(), sentSmsId = smsId)
        } else {
            db.scheduled().setStatus(id, ScheduledStatus.FAILED, System.currentTimeMillis(), error = "send failed")
        }
    }

    suspend fun rearmAll() {
        val now = System.currentTimeMillis()
        for (row in db.scheduled().pending()) {
            if (row.sendAt <= now) fire(row.id) else scheduler.scheduleSms(row.id, row.sendAt)
        }
    }
}
