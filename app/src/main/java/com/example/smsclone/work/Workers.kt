package com.example.smsclone.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.settings.AutoBackup
import com.example.smsclone.domain.OldSmsRule
import com.example.smsclone.domain.backup.Backup
import java.util.concurrent.TimeUnit

/** S09: deletes old OTP, promotional and blocked messages once a day, per the Message rules settings, then clears old messages by tab. */
class RetentionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        Retention.run()
        OldSms.run()
        return Result.success()
    }
}

object Retention {
    /** Returns how many messages were deleted. Public so Settings can run it on demand. */
    suspend fun run(now: Long = System.currentTimeMillis()): Int {
        val p = Graph.settings.prefsNow()
        val db = Graph.db
        val threads = db.threads().all()
        val ids = LinkedHashSet<Long>()
        fun cutoff(days: Int) = now - days * 86_400_000L
        if (p.deleteOtpAfterDays > 0) {
            val c = cutoff(p.deleteOtpAfterDays)
            db.messages().forThreads(threads.map { it.threadId }).filter { it.isOtp && !it.starred && it.receivedAt < c }.forEach { ids += it.smsId }
        }
        if (p.deletePromoAfterDays > 0) {
            val c = cutoff(p.deletePromoAfterDays)
            val promo = threads.filter { it.category == Category.PROMOTIONS }.map { it.threadId }
            db.messages().forThreads(promo).filter { !it.starred && it.receivedAt < c }.forEach { ids += it.smsId }
        }
        if (p.deleteBlockedAfterDays > 0) {
            val c = cutoff(p.deleteBlockedAfterDays)
            val blocked = threads.filter { it.blocked }.map { it.threadId }
            db.messages().forThreads(blocked).filter { !it.starred && it.receivedAt < c }.forEach { ids += it.smsId }
        }
        Graph.recycleBin.purge(now)
        if (ids.isEmpty()) return 0
        Graph.messageActions.delete(ids.toList(), keepInBin = false)
        return ids.size
    }
}

/** Message rules › Clear old messages: old, unstarred messages in the ticked tabs go to the Recycle bin (30 days to restore). */
object OldSms {
    private const val CHUNK = 400 // under SQLite's 999 bound variables on older Androids

    /** Returns how many messages went to the bin. 0 when the rule is off or no tab is ticked. */
    suspend fun run(now: Long = System.currentTimeMillis()): Int {
        val p = Graph.settings.prefsNow()
        if (!p.clearOldOn || p.clearOldTabs.isEmpty()) return 0
        val db = Graph.db
        val cutoff = OldSmsRule.cutoff(now, p.clearOldMonths)
        val threadIds = OldSmsRule.threadsIn(db.threads().all(), p.clearOldTabs)
        val ids = threadIds.chunked(CHUNK).flatMap { OldSmsRule.pick(db.messages().forThreads(it), cutoff) }
        ids.chunked(CHUNK).forEach { Graph.messageActions.delete(it, keepInBin = true) }
        return ids.size
    }
}

/** S08: writes a backup file into the folder the user picked, daily or weekly, and keeps the last three. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        return try {
            FolderBackup.run()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

object FolderBackup {
    /**
     * The worker's body: one backup into the chosen folder when auto-backup is on. Null when it is off or no folder is set.
     * Fix #3: a failure is never silent. It is recorded for Backup & restore and posted as a notification, then rethrown
     * so WorkManager retries.
     */
    suspend fun run(): Backup.Summary? {
        val p = Graph.settings.prefsNow()
        if (p.autoBackup == AutoBackup.OFF || p.backupFolderUri.isBlank()) return null
        return try {
            Graph.backup.backupToFolder(android.net.Uri.parse(p.backupFolderUri))
        } catch (e: Exception) {
            val reason = Graph.notifier.backupFailureReason(e)
            Graph.settings.setBackupError(System.currentTimeMillis(), reason)
            Graph.notifier.notifyBackupFailed(reason)
            throw e
        }
    }
}

object Jobs {
    private const val RETENTION = "retention"
    private const val AUTO_BACKUP = "auto_backup"

    fun scheduleRetention(context: Context) {
        val req = PeriodicWorkRequestBuilder<RetentionWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(RETENTION, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun scheduleAutoBackup(context: Context, mode: String) {
        val wm = WorkManager.getInstance(context)
        if (mode == AutoBackup.OFF) { wm.cancelUniqueWork(AUTO_BACKUP); return }
        val days = if (mode == AutoBackup.DAILY) 1L else 7L
        val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(days, TimeUnit.DAYS).build()
        wm.enqueueUniquePeriodicWork(AUTO_BACKUP, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}
