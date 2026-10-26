package com.example.smsclone.receivers

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import com.example.smsclone.Graph
import kotlinx.coroutines.launch

/** Radio result for an outgoing SMS part. The last successful part flips the row to SENT; any failure flips it to FAILED. */
class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_SMS_ID, -1L)
        if (id < 0) return
        val last = intent.getBooleanExtra(EXTRA_LAST_PART, true)
        val ok = resultCode == Activity.RESULT_OK
        Graph.init(context)
        val pending = goAsync()
        Graph.scope.launch {
            try {
                when {
                    !ok -> Graph.store.setType(id, Sms.MESSAGE_TYPE_FAILED)
                    last -> Graph.store.setType(id, Sms.MESSAGE_TYPE_SENT)
                }
                Graph.ingest.ingest(id)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SENT = "com.example.smsclone.SMS_SENT"
        const val EXTRA_SMS_ID = "sms_id"
        const val EXTRA_LAST_PART = "last_part"
    }
}
