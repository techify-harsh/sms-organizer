package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.smsclone.Graph
import com.example.smsclone.R
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Graph.init(context)
        val family = intent.getStringExtra(EXTRA_FAMILY) ?: return
        val address = intent.getStringExtra(EXTRA_ADDRESS) ?: family
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)

        when (intent.action) {
            ACTION_COPY -> {
                val code = intent.getStringExtra(EXTRA_CODE) ?: return
                val clip = ClipData.newPlainText("code", code).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                    }
                }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
                }
                NotificationManagerCompat.from(context).cancel(notificationId)
                markRead(family)
            }
            ACTION_MARK_READ -> {
                NotificationManagerCompat.from(context).cancel(notificationId)
                markRead(family)
            }
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()?.trim()
                NotificationManagerCompat.from(context).cancel(notificationId)
                val pending = goAsync()
                Graph.scope.launch {
                    try {
                        if (!text.isNullOrEmpty()) Graph.sender.send(address, text)
                        Graph.ingest.markFamilyRead(family)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private fun markRead(family: String) {
        val pending = goAsync()
        Graph.scope.launch {
            try { Graph.ingest.markFamilyRead(family) } finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION_REPLY = "com.example.smsclone.REPLY"
        const val ACTION_MARK_READ = "com.example.smsclone.MARK_READ"
        const val ACTION_COPY = "com.example.smsclone.COPY_CODE"
        const val EXTRA_FAMILY = "family"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_CODE = "code"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val KEY_REPLY = "reply"
    }
}
