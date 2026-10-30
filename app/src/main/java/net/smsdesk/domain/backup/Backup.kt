package net.smsdesk.domain.backup

import android.content.ContentProviderOperation
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import android.provider.Telephony.Sms
import net.smsdesk.data.db.AppDatabase
import net.smsdesk.data.db.BackupRecord
import net.smsdesk.data.db.BinnedSms
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.ReminderStatus
import net.smsdesk.data.db.ReminderType
import net.smsdesk.data.settings.Settings
import net.smsdesk.data.sms.LegacyFamily
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.data.sms.SmsStore
import net.smsdesk.domain.Classifier
import net.smsdesk.domain.Ingest
import net.smsdesk.domain.ScheduledSender
import net.smsdesk.domain.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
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
 * Version 3 adds what a reinstall or a new package id would otherwise lose: stars, the recycle bin, settings,
 * scheduled messages, finished and dismissed reminders, and the SIM each message used.
 */
class Backup(
    private val context: Context,
    private val db: AppDatabase,
    private val store: SmsStore,
    private val ingest: Ingest,
    private val reminders: Reminders,
    private val settings: Settings,
    private val scheduled: ScheduledSender,
    /** The app's scope: a restore outlives the screen that started it. */
    private val scope: CoroutineScope,
) {
    data class Summary(val messages: Int, val bytes: Long)

    /**
     * Where a restore is, for the first-run screen, Settings › Backup and the inbox banner. [done] of [total] counts the
     * file's messages while they are added; the inbox fills as each batch lands.
     */
    data class RestoreProgress(val phase: Phase, val done: Int = 0, val total: Int = 0, val result: RestoreSummary? = null, val error: String? = null) {
        enum class Phase { READING, ADDING, SORTING, FINISHING, DONE, FAILED }
        val running: Boolean get() = phase != Phase.DONE && phase != Phase.FAILED
    }

    private val _progress = MutableStateFlow<RestoreProgress?>(null)
    val progress: StateFlow<RestoreProgress?> = _progress

    /** The picked folder is gone or its permission was revoked: retrying will not help, the user has to pick it again. */
    class FolderUnavailable(message: String) : IllegalStateException(message)

    companion object {
        const val FORMAT = "smsdesk-backup"
        /** What 0.1 to 0.3.1 wrote, under the old package id. Read forever: it is how data moves to net.smsdesk. */
        const val FORMAT_BEFORE_RENAME = "inbox-clone-backup"
        const val PREFIX = "inbox-backup-"
        const val KEEP = 3
    }
    data class RestoreSummary(val added: Int, val skipped: Int, val threads: Int)

    suspend fun export(out: OutputStream): Summary {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", 3) // 2: chats keyed by the exact sender ID (0.3); 3: stars, bin, settings, scheduled, closed reminders, SIM
        root.put("createdAt", System.currentTimeMillis())
        val messages = JSONArray()
        val all = store.all()
        for (m in all) {
            messages.put(JSONObject().apply {
                put("address", m.address); put("body", m.body); put("date", m.date); put("type", m.type); put("read", m.read)
                if (m.subId >= 0) put("subId", m.subId)
            })
        }
        root.put("messages", messages)
        // Stars by message key: provider ids change on another phone or after a restore, the key does not.
        val starred = db.messages().starredIds().toHashSet()
        root.put("starred", JSONArray().apply { all.filter { it.id in starred }.forEach { put(key(it.address, it.body, it.date)) } })
        root.put("bin", JSONArray().apply {
            db.bin().all().forEach { b ->
                put(JSONObject().apply {
                    put("address", b.address); put("senderFamily", b.senderFamily); put("displayName", b.displayName); put("body", b.body)
                    put("date", b.date); put("type", b.type); put("read", b.read); put("subId", b.subId); put("starred", b.starred); put("deletedAt", b.deletedAt)
                })
            }
        })
        root.put("settings", settings.exportChoices())
        root.put("scheduled", JSONArray().apply {
            db.scheduled().pending().forEach { s -> put(JSONObject().apply { put("address", s.address); put("family", s.senderFamily); put("body", s.body); put("sendAt", s.sendAt) }) }
        })
        root.put("closedReminders", JSONArray().apply {
            db.reminders().closed().forEach { r ->
                put(JSONObject().apply {
                    put("type", r.type); put("title", r.title); put("subtitle", r.subtitle ?: ""); put("vendor", r.vendor ?: "")
                    r.amountPaise?.let { put("amountPaise", it) }; put("currency", r.currency)
                    r.dueAt?.let { put("dueAt", it) }; r.scheduledAt?.let { put("scheduledAt", it) }
                    put("status", r.status); put("sourceFamily", r.sourceFamily ?: ""); put("parserId", r.parserId ?: "")
                    put("parserVersion", r.parserVersion); put("dedupeKey", r.dedupeKey); put("createdAt", r.createdAt); put("updatedAt", r.updatedAt)
                })
            }
        })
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

    /**
     * Starts a restore in the app's scope, so leaving the screen (or Skip on the first-run screen) never stops it halfway,
     * with its rows in the provider and the pins, rules and settings not yet back. False when one is already running.
     */
    fun startRestore(uri: Uri): Boolean {
        synchronized(this) {
            if (_progress.value?.running == true) return false
            _progress.value = RestoreProgress(RestoreProgress.Phase.READING)
        }
        scope.launch { runCatching { restoreFrom(uri) } } // the outcome lands in [progress]
        return true
    }

    /** Reads a backup file and writes what is missing into the provider and Room. Only while this app holds the SMS role. */
    suspend fun restore(input: InputStream): RestoreSummary = try {
        restoreFile(input)
    } catch (e: Exception) {
        android.util.Log.w("Backup", "restore failed", e)
        _progress.value = RestoreProgress(RestoreProgress.Phase.FAILED, error = e.message ?: e.javaClass.simpleName)
        throw e
    }

    private suspend fun restoreFile(input: InputStream): RestoreSummary {
        _progress.value = RestoreProgress(RestoreProgress.Phase.READING)
        if (!SmsStore.isDefaultSmsApp(context)) error("not the SMS app")
        val text = input.bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        if (root.optString("format") !in setOf(FORMAT, FORMAT_BEFORE_RENAME)) error("not a backup file")
        val existing = HashSet<String>()
        for (m in store.all()) existing += key(m.address, m.body, m.date)
        val messages = root.optJSONArray("messages") ?: JSONArray()
        var added = 0; var skipped = 0
        var batch = ArrayList<ContentProviderOperation>()
        val total = messages.length()
        _progress.value = RestoreProgress(RestoreProgress.Phase.ADDING, 0, total)
        // Each batch is read into Room as soon as the provider has it, so the inbox fills while the rest is added. The
        // next batch goes into the provider while the last one is read in: the provider is the slow half (~25 SMS/s on
        // an emulator, a row and a thread update at a time), so the reading in costs almost nothing extra.
        coroutineScope {
            var reading: Deferred<Unit>? = null
            suspend fun flush(done: Int) {
                if (batch.isEmpty()) return
                val ids = context.contentResolver.applyBatch(Sms.CONTENT_URI.authority!!, batch).mapNotNull { r -> r.uri?.lastPathSegment?.toLongOrNull() }
                batch = ArrayList()
                reading?.await()
                reading = async {
                    ingest.ingestAll(store.byIds(ids).sortedBy { it.date })
                    _progress.value = RestoreProgress(RestoreProgress.Phase.ADDING, done, total)
                }
            }
            for (i in 0 until messages.length()) {
                val m = messages.getJSONObject(i)
                val address = m.optString("address"); val body = m.optString("body"); val date = m.optLong("date")
                if (address.isBlank() || key(address, body, date) in existing) { skipped++; continue }
                batch += ContentProviderOperation.newInsert(Sms.CONTENT_URI)
                    .withValue(Sms.ADDRESS, address).withValue(Sms.BODY, body).withValue(Sms.DATE, date)
                    .withValue(Sms.TYPE, m.optInt("type", Sms.MESSAGE_TYPE_INBOX)).withValue(Sms.READ, if (m.optBoolean("read", true)) 1 else 0).withValue(Sms.SEEN, 1)
                    .apply { if (m.has("subId")) withValue(Sms.SUBSCRIPTION_ID, m.optInt("subId", -1)) }
                    .build()
                added++
                if (batch.size >= Ingest.BATCH) flush(i + 1)
            }
            flush(total)
            reading?.await()
        }
        // Sorting: a last pass over the whole inbox (unread counts, anything the batches missed), then the user's own data.
        _progress.value = RestoreProgress(RestoreProgress.Phase.SORTING, total, total)
        ingest.fullSync()
        _progress.value = RestoreProgress(RestoreProgress.Phase.FINISHING, total, total)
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
            val rule = net.smsdesk.data.db.SenderRule(pattern = r.optString("pattern"), matchType = r.optString("matchType", "family"), category = r.optString("category", "personal"), moveFuture = r.optBoolean("moveFuture", true), createdBy = "user", createdAt = now)
            val upgraded = if (legacy) LegacyFamily.upgradeRule(rule, split[rule.pattern].orEmpty()) else listOf(rule)
            upgraded.forEach { db.rules().upsert(it) }
        }
        val qr = root.optJSONArray("quickReplies")
        if (qr != null && qr.length() > 0) {
            db.quickReplies().clear()
            db.quickReplies().insertAll((0 until qr.length()).map { net.smsdesk.data.db.QuickReply(text = qr.getString(it), position = it) })
        }
        val custom = root.optJSONArray("customReminders") ?: JSONArray()
        for (i in 0 until custom.length()) {
            val c = custom.getJSONObject(i)
            val at = c.optLong("at"); if (at <= now) continue
            reminders.createCustom(c.optString("title"), c.optString("subtitle").ifBlank { null }, at, null, null)
        }
        restoreV3(root, now)
        db.backups().insert(BackupRecord(location = "file", uri = null, messageCount = added, sizeBytes = text.length.toLong(), status = "restored", createdAt = now))
        return RestoreSummary(added, skipped, threads.length()).also { _progress.value = RestoreProgress(RestoreProgress.Phase.DONE, total, total, it) }
    }

    /** The version-3 parts. Each is optional, so older files skip them; each is safe to apply twice. */
    private suspend fun restoreV3(root: JSONObject, now: Long) {
        root.optJSONArray("starred")?.takeIf { it.length() > 0 }?.let { a ->
            val wanted = (0 until a.length()).map { a.getString(it) }.toHashSet()
            val ids = store.all().filter { key(it.address, it.body, it.date) in wanted }.map { it.id }
            ids.chunked(400).forEach { db.messages().setStarred(it, true) }
        }
        root.optJSONArray("bin")?.let { a ->
            val have = db.bin().all().map { key(it.address, it.body, it.date) }.toHashSet()
            val rows = (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { b ->
                val address = b.optString("address"); val body = b.optString("body"); val date = b.optLong("date")
                if (address.isBlank() || !have.add(key(address, body, date))) return@mapNotNull null
                BinnedSms(
                    address = address, senderFamily = b.optString("senderFamily").ifBlank { SenderNormalizer.normalize(address).family },
                    displayName = b.optString("displayName").ifBlank { address }, body = body, date = date,
                    type = b.optInt("type", Sms.MESSAGE_TYPE_INBOX), read = b.optBoolean("read", true), subId = b.optInt("subId", -1),
                    starred = b.optBoolean("starred"), deletedAt = b.optLong("deletedAt", now),
                )
            }
            if (rows.isNotEmpty()) db.bin().insertAll(rows)
        }
        root.optJSONArray("closedReminders")?.let { a ->
            for (i in 0 until a.length()) {
                val r = a.getJSONObject(i)
                val dedupe = r.optString("dedupeKey"); val status = r.optString("status")
                if (dedupe.isBlank() || status == ReminderStatus.ACTIVE) continue
                val existing = db.reminders().byDedupeKey(dedupe)
                // The re-read SMS may have made it active again: close it the way the user did, alarm included.
                if (existing != null) { if (existing.status == ReminderStatus.ACTIVE) reminders.setStatus(existing.id, status); continue }
                db.reminders().upsert(
                    Reminder(
                        type = r.optString("type"), title = r.optString("title"), subtitle = r.optString("subtitle").ifBlank { null },
                        vendor = r.optString("vendor").ifBlank { null }, amountPaise = if (r.has("amountPaise")) r.getLong("amountPaise") else null,
                        currency = r.optString("currency", "INR"), dueAt = if (r.has("dueAt")) r.getLong("dueAt") else null,
                        scheduledAt = if (r.has("scheduledAt")) r.getLong("scheduledAt") else null, status = status,
                        sourceFamily = r.optString("sourceFamily").ifBlank { null }, parserId = r.optString("parserId").ifBlank { null },
                        parserVersion = r.optInt("parserVersion"), dedupeKey = dedupe, createdAt = r.optLong("createdAt", now), updatedAt = r.optLong("updatedAt", now),
                    ),
                )
            }
        }
        root.optJSONArray("scheduled")?.let { a ->
            val pending = db.scheduled().pending().map { Triple(it.address, it.body, it.sendAt) }.toHashSet()
            for (i in 0 until a.length()) {
                val s = a.getJSONObject(i)
                val address = s.optString("address"); val body = s.optString("body"); val at = s.optLong("sendAt")
                // A send time already past is dropped, not fired late on the new install.
                if (address.isBlank() || body.isBlank() || at <= now || !pending.add(Triple(address, body.trim(), at))) continue
                scheduled.schedule(address, s.optString("family").ifBlank { SenderNormalizer.normalize(address).family }, body, at)
            }
        }
        root.optJSONObject("settings")?.let { settings.importChoices(it) }
    }

    suspend fun restoreFrom(uri: Uri): RestoreSummary {
        val input = try { context.contentResolver.openInputStream(uri) } catch (e: Exception) { null }
        if (input == null) {
            _progress.value = RestoreProgress(RestoreProgress.Phase.FAILED, error = "cannot open $uri")
            error("cannot open $uri")
        }
        return restore(input)
    }

    private fun key(address: String, body: String, date: Long): String {
        val d = MessageDigest.getInstance("SHA-1").digest("${SenderNormalizer.normalize(address).family}|$date|$body".toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
