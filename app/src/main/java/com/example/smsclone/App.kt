package com.example.smsclone

import android.app.Application
import com.example.smsclone.notify.Notifier

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notifier.createChannels(this)
    }
}
