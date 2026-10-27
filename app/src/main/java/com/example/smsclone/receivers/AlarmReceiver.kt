package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ReminderStatus
import kotlinx.coroutines.launch

/** A reminder's time has come: show its notification if it is still active. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SEND_SCHEDULED) {
            val sid = intent.getLongExtra(EXTRA_SCHEDULED_ID, -1L)
            if (sid < 0) return
            Graph.init(context)
            val pending = goAsync()
            Graph.scope.launch { try { Graph.scheduledSender.fire(sid) } finally { pending.finish() } }
            return
        }
        if (intent.action != ACTION_REMINDER) return
        val id = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        Log.i("AlarmReceiver", "fired for reminder $id")
        if (id < 0) return
        Graph.init(context)
        val pending = goAsync()
        Graph.scope.launch {
            try {
                val r = Graph.db.reminders().get(id)
                if (r == null) { Log.i("AlarmReceiver", "no such reminder $id"); return@launch }
                if (r.status != ReminderStatus.ACTIVE) { Log.i("AlarmReceiver", "reminder $id is ${r.status}"); return@launch }
                if (!Graph.settings.notifyNow().reminders) { Log.i("AlarmReceiver", "reminder notifications are off"); return@launch }
                val body = r.sourceSmsId?.let { Graph.db.messages().body(it) }
                Graph.notifier.notifyReminder(r, body)
                Graph.db.reminders().setNotified(id, System.currentTimeMillis())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMINDER = "com.example.smsclone.REMINDER_DUE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val ACTION_SEND_SCHEDULED = "com.example.smsclone.SEND_SCHEDULED"
        const val EXTRA_SCHEDULED_ID = "scheduled_id"
    }
}
