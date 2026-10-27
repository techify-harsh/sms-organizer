package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsMessage
import com.example.smsclone.Graph
import com.example.smsclone.data.db.DeliveryStatus
import com.example.smsclone.domain.Delivery
import kotlinx.coroutines.launch

/**
 * Delivery report for an outgoing SMS part. Not exported: only our own PendingIntent reaches it.
 * The radio fills in the report PDU; [handle] does the work so a test can call it without a broadcast.
 */
class SmsDeliveredReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_SMS_ID, -1L)
        if (id < 0) return
        val result = resultCode
        Graph.init(context)
        val pending = goAsync()
        Graph.scope.launch {
            try {
                handle(
                    id, result, intent.getByteArrayExtra("pdu"), intent.getStringExtra("format"), intent.getBooleanExtra(EXTRA_LAST_PART, true),
                    sentAt = intent.getLongExtra(EXTRA_SENT_AT, -1L).takeIf { it > 0 },
                )
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DELIVERED = "com.example.smsclone.SMS_DELIVERED"
        const val EXTRA_SMS_ID = "sms_id"
        const val EXTRA_LAST_PART = "last_part"
        const val EXTRA_SENT_AT = "sent_at"

        /**
         * Writes one report to the provider's status column and to messages_meta. A long SMS counts as delivered
         * when its last part is; any part failing marks the whole message. Returns the state written, or null.
         *
         * A report can arrive after its message was deleted, and the provider reuses the highest `_id` once that row
         * is gone; [sentAt] (the row's date when it was sent) keeps a late report off whatever message took the id.
         */
        suspend fun handle(smsId: Long, resultCode: Int, pdu: ByteArray?, format: String?, lastPart: Boolean = true, sentAt: Long? = null): String? {
            if (sentAt != null && Graph.store.get(smsId)?.date != sentAt) return null
            val status = pdu?.let { runCatching { SmsMessage.createFromPdu(it, format)?.status }.getOrNull() }
            val state = Delivery.state(resultCode, status) ?: return null
            if (state == DeliveryStatus.DELIVERED && !lastPart) return null
            Graph.store.setStatus(smsId, Delivery.providerStatus(state))
            Graph.db.messages().setDelivery(smsId, state)
            return state
        }
    }
}
