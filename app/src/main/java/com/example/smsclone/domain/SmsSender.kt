package com.example.smsclone.domain

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.receivers.SmsDeliveredReceiver
import com.example.smsclone.receivers.SmsSentReceiver

/** Writes the outgoing SMS to the provider first (the default app owns that row), then hands it to the radio. */
class SmsSender(
    private val context: Context,
    private val store: SmsStore,
    private val ingest: Ingest,
) {
    suspend fun send(address: String, body: String): Long? {
        val text = body.trim()
        if (text.isEmpty() || address.isBlank()) return null
        val sentAt = System.currentTimeMillis()
        val id = store.insertOutgoing(address, text, sentAt) ?: return null
        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION") SmsManager.getDefault()
        }
        val parts = manager.divideMessage(text)
        val sentIntents = ArrayList<PendingIntent>()
        val deliveryIntents = ArrayList<PendingIntent>()
        parts.forEachIndexed { index, _ ->
            val intent = Intent(context, SmsSentReceiver::class.java)
                .setAction("${SmsSentReceiver.ACTION_SENT}.$id.$index")
                .putExtra(SmsSentReceiver.EXTRA_SMS_ID, id)
                .putExtra(SmsSentReceiver.EXTRA_LAST_PART, index == parts.lastIndex)
            sentIntents += PendingIntent.getBroadcast(
                context, (id * 31 + index).toInt(), intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            // Mutable so the radio can fill in the report PDU; the intent is explicit, so nothing else can claim it.
            val delivered = Intent(context, SmsDeliveredReceiver::class.java)
                .setAction("${SmsDeliveredReceiver.ACTION_DELIVERED}.$id.$index")
                .putExtra(SmsDeliveredReceiver.EXTRA_SMS_ID, id)
                .putExtra(SmsDeliveredReceiver.EXTRA_LAST_PART, index == parts.lastIndex)
                .putExtra(SmsDeliveredReceiver.EXTRA_SENT_AT, sentAt)
            deliveryIntents += PendingIntent.getBroadcast(
                context, (id * 31 + index).toInt(), delivered,
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        try {
            manager.sendMultipartTextMessage(address, null, parts, sentIntents, deliveryIntents)
        } catch (e: Exception) {
            store.setType(id, android.provider.Telephony.Sms.MESSAGE_TYPE_FAILED)
        }
        ingest.ingest(id)
        return id
    }
}
