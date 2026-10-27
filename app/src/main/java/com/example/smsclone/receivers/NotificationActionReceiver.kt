package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.smsclone.Graph
import com.example.smsclone.R
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Graph.init(context)
        if (intent.action == ACTION_REMINDER_DONE) {
            val rid = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
            NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
            if (rid >= 0) async { Graph.reminders.setStatus(rid, com.example.smsclone.data.db.ReminderStatus.DONE) }
            return
        }
        val family = intent.getStringExtra(EXTRA_FAMILY) ?: return
        val address = intent.getStringExtra(EXTRA_ADDRESS) ?: family
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        val nm = NotificationManagerCompat.from(context)

        when (intent.action) {
            ACTION_COPY -> {
                val code = intent.getStringExtra(EXTRA_CODE) ?: return
                Graph.messageActions.copy(code, sensitive = true)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
                }
                nm.cancel(notificationId)
                async { Graph.ingest.markFamilyRead(family) }
            }
            ACTION_MARK_READ -> {
                nm.cancel(notificationId)
                async { Graph.ingest.markFamilyRead(family) }
            }
            ACTION_DELETE -> {
                val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)
                nm.cancel(notificationId)
                async { if (smsId >= 0) Graph.messageActions.delete(listOf(smsId)) }
            }
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()?.trim()
                nm.cancel(notificationId)
                async {
                    if (!text.isNullOrEmpty()) Graph.sender.send(address, text)
                    Graph.ingest.markFamilyRead(family)
                }
            }
        }
    }

    private fun async(block: suspend () -> Unit) {
        val pending = goAsync()
        Graph.scope.launch {
            try { block() } finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION_REPLY = "com.example.smsclone.REPLY"
        const val ACTION_MARK_READ = "com.example.smsclone.MARK_READ"
        const val ACTION_COPY = "com.example.smsclone.COPY_CODE"
        const val ACTION_DELETE = "com.example.smsclone.DELETE_SMS"
        const val ACTION_REMINDER_DONE = "com.example.smsclone.REMINDER_DONE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_FAMILY = "family"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_CODE = "code"
        const val EXTRA_SMS_ID = "sms_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val KEY_REPLY = "reply"
    }
}
