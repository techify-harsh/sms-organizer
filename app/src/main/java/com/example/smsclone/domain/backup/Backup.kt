package com.example.smsclone.domain.backup

import android.content.ContentProviderOperation
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import android.provider.Telephony.Sms
import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.BackupRecord
import com.example.smsclone.data.db.ReminderType
import com.example.smsclone.data.settings.Settings
import com.example.smsclone.data.sms.LegacyFamily
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.data.sms.SmsStore
import com.example.smsclone.domain.Classifier
import com.example.smsclone.domain.Ingest
import com.example.smsclone.domain.reminders.Reminders
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A plain JSON file: every message in the provider, the per-sender flags and categories, the user's rules,
 * quick replies and custom reminders. No account needed. Restore skips messages that are already there.
 */
class Backup(
    private val context: Context,
    private val db: AppDatabase,
    private val store: SmsStore,
    private val ingest: Ingest,
    private val reminders: Reminders,
    private val settings: Settings,
) {
    data class Summary(val messages: Int, val bytes: Long)

    /** The picked folder is gone or its permission was revoked: retrying will not help, the user has to pick it again. */
    class FolderUnavailable(message: String) : IllegalStateException(message)

    companion object {
        const val PREFIX = "inbox-backup-"
        const val KEEP = 3
    }
    data class RestoreSummary(val added: Int, val skipped: Int, val threads: Int)

    suspend fun export(out: OutputStream): Summary {
        val root = JSONObject()
        root.put("format", "inbox-clone-backup")
        root.put("version", 2) // 2: chats keyed by the exact sender ID (0.3)
        root.put("createdAt", System.currentTimeMillis())
        val messages = JSONArray()
        for (m in store.all()) {
            messages.put(JSONObject().apply {
                put("address", m.address); put("body", m.body); put("date", m.date); put("type", m.type); put("read", m.read)
            })
        }
        root.put("messages", messages)
        val threads = JSONArray()
        for (t in db.threads().all().groupBy { it.senderFamily }.values.map { g -> g.maxBy { it.updatedAt } }) {
            if (!t.pinned && !t.muted && !t.blocked && !t.archived && t.categorySource != "user") continue
            threads.put(JSONObject().apply {
                put("family", t.senderFamily); put("category", t.category); put("categorySource", t.categorySource); put("categoryReason", t.categoryReason)
                put("pinned", t.pinned); put("muted", t.muted); put("blocked", t.blocked); put("archived", t.archived)
            })
        }
        root.put("threads", threads)
        root.put("rules", JSONArray().apply {
            db.rules().all().filter { it.createdBy == "user" }.forEach { put(JSONObject().apply { put("pattern", it.pattern); put("matchType", it.matchType); put("category", it.category); put("moveFuture", it.moveFuture) }) }
        })
        root.put("quickReplies", JSONArray().apply { db.quickReplies().all().forEach { put(it.text) } })
        root.put("customReminders", JSONArray().apply {
            db.reminders().active().filter { it.type == ReminderType.CUSTOM }.forEach { put(JSONObject().apply { put("title", it.title); put("subtitle", it.subtitle ?: ""); put("at", it.scheduledAt ?: it.dueAt ?: 0L) }) }
        })
        val bytes = root.toString().toByteArray()
        out.use { it.write(bytes) }
        val now = System.currentTimeMillis()
        db.backups().insert(BackupRecord(location = "file", uri = null, messageCount = messages.length(), sizeBytes = bytes.size.toLong(), status = "done", createdAt = now))
        settings.setLastBackup(now, bytes.size.toLong())
        return Summary(messages.length(), bytes.size.toLong())
    }

    suspend fun exportTo(uri: Uri): Summary {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("cannot open $uri")
        return export(out)
    }

    /**
     * Writes "inbox-backup-YYYYMMDD-HHmmss-SSS.json" into a folder and keeps the newest [KEEP]. The folder is a tree picked
     * with ACTION_OPEN_DOCUMENT_TREE (content://) or a plain directory (file://, used by the e2e spec); DocumentFile hides
     * the difference. Drive's appDataFolder will be a third kind of folder behind the same export.
     */
    suspend fun backupToFolder(folderUri: Uri): Summary {
        val folder = folderOf(folderUri)?.takeIf { it.canWrite() } ?: throw FolderUnavailable("cannot open folder $folderUri")
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        // No extension here: DocumentFile adds ".json" from the MIME type on both kinds of folder.
        val file = folder.createFile("application/json", "$PREFIX$stamp") ?: throw FolderUnavailable("cannot create a file in $folderUri")
        val summary = try {
            exportTo(file.uri)
        } catch (e: Exception) {
            file.delete(); throw e
        }
        prune(folder)
        return summary
    }

    /** Backup files in the folder, newest first. */
    fun backupsIn(folderUri: Uri): List<DocumentFile> = folderOf(folderUri)?.let { backupFiles(it) }.orEmpty()

    private fun backupFiles(folder: DocumentFile): List<DocumentFile> =
        folder.listFiles()
            .filter { val n = it.name.orEmpty(); n.startsWith(PREFIX) && n.endsWith(".json") }
            .sortedWith(compareByDescending<DocumentFile> { it.lastModified() }.thenByDescending { it.name })

    private fun prune(folder: DocumentFile) {
        backupFiles(folder).drop(KEEP).forEach { runCatching { it.delete() } }
    }

    private fun folderOf(uri: Uri): DocumentFile? = when (uri.scheme) {
        "file" -> uri.path?.let { DocumentFile.fromFile(java.io.File(it)) }
        else -> if (DocumentsContract.isTreeUri(uri)) DocumentFile.fromTreeUri(context, uri) else null
    }

    /** Reads a backup file and writes what is missing into the provider and Room. Only while this app holds the SMS role. */
    suspend fun restore(input: InputStream): RestoreSummary {
        if (!SmsStore.isDefaultSmsApp(context)) error("not the SMS app")
        val text = input.bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        if (root.optString("format") != "inbox-clone-backup") error("not a backup file")
        val existing = HashSet<String>()
        for (m in store.all()) existing += key(m.address, m.body, m.date)
        val messages = root.optJSONArray("messages") ?: JSONArray()
        var added = 0; var skipped = 0
        var batch = ArrayList<ContentProviderOperation>()
        suspend fun flush() {
            if (batch.isEmpty()) return
            context.contentResolver.applyBatch(Sms.CONTENT_URI.authority!!, batch)
            batch = ArrayList()
        }
        for (i in 0 until messages.length()) {
            val m = messages.getJSONObject(i)
            val address = m.optString("address"); val body = m.optString("body"); val date = m.optLong("date")
            if (address.isBlank() || key(address, body, date) in existing) { skipped++; continue }
            batch += ContentProviderOperation.newInsert(Sms.CONTENT_URI)
                .withValue(Sms.ADDRESS, address).withValue(Sms.BODY, body).withValue(Sms.DATE, date)
                .withValue(Sms.TYPE, m.optInt("type", Sms.MESSAGE_TYPE_INBOX)).withValue(Sms.READ, if (m.optBoolean("read", true)) 1 else 0).withValue(Sms.SEEN, 1)
                .build()
            added++
            if (batch.size >= 200) flush()
        }
        flush()
        ingest.fullSync()
        val threads = root.optJSONArray("threads") ?: JSONArray()
        val now = System.currentTimeMillis()
        // A version-1 backup (0.2) keyed chats by header: "HDFCBK" stands for every chat that header split into.
        val legacy = root.optInt("version", 1) < 2
        val split: Map<String, List<String>> = if (!legacy) emptyMap() else
            db.threads().all().groupBy({ LegacyFamily.of(it.address) }, { it.senderFamily }).mapValues { it.value.distinct() }
        for (i in 0 until threads.length()) {
            val t = threads.getJSONObject(i)
            val family = t.optString("family"); if (family.isBlank()) continue
            val fams = if (legacy) split[family].orEmpty() else listOf(family)
            if (fams.isEmpty()) continue
            if (t.optString("categorySource") == "user") {
                val category = t.optString("category", "personal")
                val allowed = fams.filter { Classifier.allowed(category, SenderNormalizer.normalize(it)) }
                if (allowed.isNotEmpty()) db.threads().setCategory(allowed, category, "user", t.optString("categoryReason").ifBlank { now.toString() }, now)
            }
            if (t.optBoolean("pinned")) db.threads().setPinned(fams, true, now)
            if (t.optBoolean("muted")) db.threads().setMuted(fams, true, now)
            if (t.optBoolean("blocked")) db.threads().setBlocked(fams, true, now)
            if (t.optBoolean("archived")) db.threads().setArchived(fams, true, now)
        }
        val rules = root.optJSONArray("rules") ?: JSONArray()
        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            val rule = com.example.smsclone.data.db.SenderRule(pattern = r.optString("pattern"), matchType = r.optString("matchType", "family"), category = r.optString("category", "personal"), moveFuture = r.optBoolean("moveFuture", true), createdBy = "user", createdAt = now)
            val upgraded = if (legacy) LegacyFamily.upgradeRule(rule, split[rule.pattern].orEmpty()) else listOf(rule)
            upgraded.forEach { db.rules().upsert(it) }
        }
        val qr = root.optJSONArray("quickReplies")
        if (qr != null && qr.length() > 0) {
            db.quickReplies().clear()
            db.quickReplies().insertAll((0 until qr.length()).map { com.example.smsclone.data.db.QuickReply(text = qr.getString(it), position = it) })
        }
        val custom = root.optJSONArray("customReminders") ?: JSONArray()
        for (i in 0 until custom.length()) {
            val c = custom.getJSONObject(i)
            val at = c.optLong("at"); if (at <= now) continue
            reminders.createCustom(c.optString("title"), c.optString("subtitle").ifBlank { null }, at, null, null)
        }
        db.backups().insert(BackupRecord(location = "file", uri = null, messageCount = added, sizeBytes = text.length.toLong(), status = "restored", createdAt = now))
        return RestoreSummary(added, skipped, threads.length())
    }

    suspend fun restoreFrom(uri: Uri): RestoreSummary {
        val input = context.contentResolver.openInputStream(uri) ?: error("cannot open $uri")
        return restore(input)
    }

    private fun key(address: String, body: String, date: Long): String {
        val d = MessageDigest.getInstance("SHA-1").digest("${SenderNormalizer.normalize(address).family}|$date|$body".toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
