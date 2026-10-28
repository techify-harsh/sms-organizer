package com.example.smsclone.e2e

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.smsclone.Graph
import com.example.smsclone.data.settings.AutoBackup
import com.example.smsclone.domain.backup.Backup
import com.example.smsclone.ui.MainActivity
import com.example.smsclone.work.AutoBackupWorker
import com.example.smsclone.work.FolderBackup
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * F13 auto-backup end to end: a folder the test makes in the app's external files dir (a file:// folder, so no picker),
 * the real AutoBackupWorker through WorkManager, then its body three more times to prove the prune keeps three.
 */
@RunWith(AndroidJUnit4::class)
class F13AutoBackupTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private lateinit var dir: File
    private var savedMode = AutoBackup.OFF
    private var savedFolder = ""

    @Before fun setUp() {
        h = Harness(rule)
        val p = h.prefs()
        savedMode = p.autoBackup; savedFolder = p.backupFolderUri
        dir = File(rule.activity.getExternalFilesDir(null), "e2e-backups-${System.currentTimeMillis()}").apply { mkdirs() }
    }

    @After fun tearDown() {
        runBlocking { Graph.settings.setAutoBackup(savedMode); Graph.settings.setBackupFolderUri(savedFolder) }
        dir.deleteRecursively()
        h.cleanup()
    }

    private fun backups() = dir.listFiles().orEmpty().filter { it.name.startsWith(Backup.PREFIX) && it.name.endsWith(".json") }

    @Test
    fun bk_h3_workerWritesAFileAndPruneKeepsThree() {
        val number = h.number("5501")
        h.receive(number, "Keep this one in the backup")
        val folder = Uri.fromFile(dir).toString()

        // Off: the worker body does nothing even with a folder set.
        runBlocking { Graph.settings.setBackupFolderUri(folder); Graph.settings.setAutoBackup(AutoBackup.OFF) }
        assertNull(runBlocking { FolderBackup.run() })
        assertEquals(0, backups().size)

        // On: App re-schedules the periodic "auto_backup" job when the mode changes, and its first run is immediate.
        val lastBefore = h.prefs().lastBackupAt
        runBlocking { Graph.settings.setAutoBackup(AutoBackup.DAILY) }
        // lastBackupAt moves only after the file is fully written.
        h.waitFor(30_000, "periodic worker wrote a file") { backups().isNotEmpty() && h.prefs().lastBackupAt > lastBefore }
        val wm = WorkManager.getInstance(rule.activity)
        assertTrue(wm.getWorkInfosForUniqueWork("auto_backup").get().any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })
        val json = JSONObject(backups().first().readText())
        assertEquals("inbox-clone-backup", json.getString("format"))
        val bodies = json.getJSONArray("messages").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("body") } }
        assertTrue("seeded message is in the file", "Keep this one in the backup" in bodies)

        // The same worker class as a one-time request: SUCCEEDED and one more file.
        val before = backups().size
        val req = OneTimeWorkRequestBuilder<AutoBackupWorker>().build()
        wm.enqueue(req).result.get()
        h.waitFor(30_000, "worker finished") { wm.getWorkInfoById(req.id).get()?.state?.isFinished == true }
        assertEquals(WorkInfo.State.SUCCEEDED, wm.getWorkInfoById(req.id).get()?.state)
        assertEquals(before + 1, backups().size)

        // More runs of the body: the folder never holds more than three.
        repeat(3) { assertNotNull(runBlocking { FolderBackup.run() }) }
        val left = backups().map { it.name }.sorted()
        assertEquals("prune keeps three: $left", Backup.KEEP, left.size)
        assertEquals(3, Graph.backup.backupsIn(Uri.fromFile(dir)).size)
        assertTrue(h.prefs().lastBackupAt > 0)
    }

    /** Fix #3: a scheduled backup that fails says so, in a notification and in Backup & restore, and the next good one clears it. */
    @Test
    fun bk_h4_aFailedScheduledBackupIsNeverSilent() {
        val gone = Uri.fromFile(File(dir, "missing/never-made")).toString()
        runBlocking { Graph.settings.setBackupFolderUri(gone); Graph.settings.setAutoBackup(AutoBackup.DAILY) }
        h.waitFor(30_000, "failure recorded") { h.prefs().lastBackupErrorAt > 0 && h.prefs().lastBackupErrorAt > h.prefs().lastBackupAt }
        assertTrue(h.prefs().lastBackupError.contains("can no longer be reached"))
        val nm = rule.activity.getSystemService(android.app.NotificationManager::class.java)
        h.waitFor(5_000, "failure notification") { nm.activeNotifications.any { it.notification.channelId == "app" } }
        assertEquals(com.example.smsclone.ui.settings.BackupWarning.FAILED, com.example.smsclone.ui.settings.backupWarning(h.prefs(), System.currentTimeMillis()))

        h.openSettings()
        h.text("Backup & restore").performClick()
        h.waitForText("Last attempt failed on", substring = true)
        h.screenshot("bk_h4_failed")

        runBlocking { Graph.settings.setBackupFolderUri(Uri.fromFile(dir).toString()) }
        assertNotNull(runBlocking { FolderBackup.run() })
        assertNull(com.example.smsclone.ui.settings.backupWarning(h.prefs(), System.currentTimeMillis()))
        h.waitGone("Last attempt failed on", substring = true)
        nm.activeNotifications.filter { it.notification.channelId == "app" }.forEach { nm.cancel(it.id) }
    }

    @Test
    fun bk_h5_aStoppedScheduleReadsAsOverdue() {
        val p = h.prefs().copy(autoBackup = AutoBackup.WEEKLY, backupFolderUri = "file:///x", lastBackupAt = 1_000L, lastBackupErrorAt = 0)
        val day = 86_400_000L
        assertNull(com.example.smsclone.ui.settings.backupWarning(p, 1_000L + 8 * day))
        assertEquals(com.example.smsclone.ui.settings.BackupWarning.OVERDUE, com.example.smsclone.ui.settings.backupWarning(p, 1_000L + 10 * day))
        assertNull("off is never late", com.example.smsclone.ui.settings.backupWarning(p.copy(autoBackup = AutoBackup.OFF), 1_000L + 100 * day))
    }
}
