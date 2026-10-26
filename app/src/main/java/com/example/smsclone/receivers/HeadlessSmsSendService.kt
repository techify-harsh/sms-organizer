package com.example.smsclone.receivers

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.example.smsclone.Graph
import com.example.smsclone.data.sms.SenderNormalizer
import kotlinx.coroutines.launch

/** "Reply with message" from the phone app while a call is ringing. Required by the SMS role. */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val data = intent?.data
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (data == null || text.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        Graph.init(this)
        val recipients = data.schemeSpecificPart.substringBefore("?").split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }
        Graph.scope.launch {
            try {
                recipients.forEach { Graph.sender.send(SenderNormalizer.e164(it), text) }
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }
}
