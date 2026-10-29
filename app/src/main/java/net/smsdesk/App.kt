package net.smsdesk

import android.app.Application
import net.smsdesk.notify.Notifier
import net.smsdesk.ui.TimeText
import net.smsdesk.work.Jobs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notifier.createChannels(this)
        Jobs.scheduleRetention(this)
        Graph.scope.launch {
            Graph.quickReplies.ensureSeeded()
            Graph.settings.prefs.collect { p -> TimeText.use24h = p.use24h }
        }
        // Only when the mode changes: re-enqueueing on every settings write would keep nudging the periodic job.
        Graph.scope.launch {
            Graph.settings.prefs.map { it.autoBackup }.distinctUntilChanged().collect { Jobs.scheduleAutoBackup(this@App, it) }
        }
    }
}
