package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.smsclone.Graph
import kotlinx.coroutines.launch

/** Fires only while this app holds the SMS role. Must finish fast; the work runs in goAsync. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val subscriptionId = intent.getIntExtra("subscription", -1)
        Graph.init(context)
        val pending = goAsync()
        Graph.scope.launch {
            try {
                Graph.inbound.handle(messages, subscriptionId)
            } finally {
                pending.finish()
            }
        }
    }
}
