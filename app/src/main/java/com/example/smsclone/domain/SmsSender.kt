package com.example.smsclone.domain

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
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
    /** [subId] picks the SIM (fix #6); null sends from the phone's default SMS SIM. */
    suspend fun send(address: String, body: String, subId: Int? = null): Long? {
        // A group thread's address is its members joined by ","; replies from the conversation and send-later land here too.
        if (',' in address) return sendGroup(address.split(','), body, subId)
        val text = body.trim()
        if (text.isEmpty() || address.isBlank()) return null
        val sentAt = System.currentTimeMillis()
        val id = store.insertOutgoing(address, text, sentAt, subId = subId) ?: return null
        radio(id, listOf(address), text, sentAt, subId)
        ingest.ingest(id)
        return id
    }

    /**
     * S28 Chat mode: one provider row in the group's own thread (Telephony.Threads for the member set), and one SMS
     * per member over the radio, since plain SMS has no group delivery. Replies come back in each member's own thread.
     */
    suspend fun sendGroup(members: List<String>, body: String, subId: Int? = null): Long? {
        val to = members.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (to.size < 2) return to.firstOrNull()?.let { send(it, body, subId) }
        val text = body.trim()
        if (text.isEmpty()) return null
        val threadId = Telephony.Threads.getOrCreateThreadId(context, to.toSet())
        val sentAt = System.currentTimeMillis()
        val id = store.insertOutgoing(to.sorted().joinToString(","), text, sentAt, threadId, subId) ?: return null
        radio(id, to, text, sentAt, subId)
        ingest.ingest(id)
        return id
    }

    private fun radio(id: Long, to: List<String>, text: String, sentAt: Long, subId: Int? = null) {
        val manager = when {
            subId != null && subId >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
            subId != null && subId >= 0 -> @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subId)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> context.getSystemService(SmsManager::class.java)
            else -> @Suppress("DEPRECATION") SmsManager.getDefault()
        }
        val parts = manager.divideMessage(text)
        to.forEachIndexed { member, address ->
            val sentIntents = ArrayList<PendingIntent>()
            val deliveryIntents = ArrayList<PendingIntent>()
            parts.forEachIndexed { index, _ ->
                // The last part to the last member is the one that decides "sent" for the row.
                val last = index == parts.lastIndex && member == to.lastIndex
                val code = (id * 31 + member * 8 + index).toInt()
                val intent = Intent(context, SmsSentReceiver::class.java)
                    .setAction("${SmsSentReceiver.ACTION_SENT}.$id.$member.$index")
                    .putExtra(SmsSentReceiver.EXTRA_SMS_ID, id)
                    .putExtra(SmsSentReceiver.EXTRA_LAST_PART, last)
                sentIntents += PendingIntent.getBroadcast(
                    context, code, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                // Mutable so the radio can fill in the report PDU; the intent is explicit, so nothing else can claim it.
                val delivered = Intent(context, SmsDeliveredReceiver::class.java)
                    .setAction("${SmsDeliveredReceiver.ACTION_DELIVERED}.$id.$member.$index")
                    .putExtra(SmsDeliveredReceiver.EXTRA_SMS_ID, id)
                    .putExtra(SmsDeliveredReceiver.EXTRA_LAST_PART, last)
                    .putExtra(SmsDeliveredReceiver.EXTRA_SENT_AT, sentAt)
                deliveryIntents += PendingIntent.getBroadcast(
                    context, code, delivered,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            }
            try {
                manager.sendMultipartTextMessage(address, null, parts, sentIntents, deliveryIntents)
            } catch (e: Exception) {
                store.setType(id, Telephony.Sms.MESSAGE_TYPE_FAILED)
            }
        }
    }
}
