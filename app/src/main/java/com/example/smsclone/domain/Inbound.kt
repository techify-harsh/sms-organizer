package com.example.smsclone.domain

import android.content.Context
import android.telephony.SmsMessage
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.settings.Settings
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.notify.Notifier
import com.example.smsclone.notify.ScreenWake

/** Incoming SMS: store in the provider, ingest, notify. Runs inside the receiver's goAsync window, so keep it light. */
class Inbound(
    private val context: Context,
    private val store: SmsStore,
    private val ingest: Ingest,
    private val notifier: Notifier,
    private val settings: Settings,
) {
    suspend fun handle(messages: Array<SmsMessage>, subscriptionId: Int) {
        if (messages.isEmpty()) return
        val address = messages[0].displayOriginatingAddress ?: messages[0].originatingAddress ?: return
        val body = messages.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
        val sentAt = messages[0].timestampMillis
        val id = store.insertIncoming(address, body, System.currentTimeMillis(), sentAt, subscriptionId) ?: return
        val result = ingest.ingest(id) ?: return
        if (!result.isNew || result.thread.muted || result.thread.blocked) return
        val prefs = settings.notifyNow()
        val wanted = when {
            result.message.otpCode != null -> prefs.otp
            result.reminder != null -> prefs.reminders || prefs.personal
            result.thread.category == Category.PROMOTIONS -> prefs.promotions
            else -> prefs.personal
        }
        if (!wanted) return
        notifier.notifyIncoming(result)
        if (ScreenWake.shouldWake(prefs.wakeScreen, result.thread.category, result.message.otpCode != null, result.thread.muted, ScreenWake.screenOn(context))) {
            ScreenWake.wake(context)
        }
    }
}
