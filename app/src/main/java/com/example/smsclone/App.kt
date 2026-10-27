package com.example.smsclone

import android.app.Application
import com.example.smsclone.notify.Notifier
import com.example.smsclone.ui.TimeText
import com.example.smsclone.work.Jobs
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notifier.createChannels(this)
        Jobs.scheduleRetention(this)
        Graph.scope.launch {
            Graph.quickReplies.ensureSeeded()
            Graph.settings.prefs.collect { p ->
                TimeText.use24h = p.use24h
                Jobs.scheduleAutoBackup(this@App, p.autoBackup)
            }
        }
    }
}
