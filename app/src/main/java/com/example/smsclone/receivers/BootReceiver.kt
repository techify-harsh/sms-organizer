package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.smsclone.Graph
import kotlinx.coroutines.launch

/** Alarms do not survive a reboot or an update; set them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Graph.init(context)
        val pending = goAsync()
        Graph.scope.launch {
            try { Graph.reminders.rescheduleAll(); Graph.scheduledSender.rearmAll() } finally { pending.finish() }
        }
    }
}
