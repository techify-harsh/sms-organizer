package com.example.smsclone.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Required to be eligible for the SMS role. MMS download and parsing is a could-have;
 * this milestone only logs the push so nothing crashes and the role stays valid.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("MmsWapPush", "MMS push received; MMS content is not downloaded in this build")
    }
}
