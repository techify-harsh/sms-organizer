package com.example.smsclone.data.sms

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.provider.Telephony.Sms

/** One SMS as the system provider holds it. Bodies live here, never copied into Room except the FTS mirror. */
data class ProviderSms(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int, // Sms.MESSAGE_TYPE_INBOX / SENT / OUTBOX / FAILED
    val read: Boolean,
    val status: Int = Sms.STATUS_NONE, // delivery report: STATUS_COMPLETE / PENDING / FAILED, NONE when never asked
    val subId: Int = -1, // the SIM's subscription id, -1 when the provider does not say
) {
    val incoming: Boolean get() = type == Sms.MESSAGE_TYPE_INBOX
}

/** Thin, synchronous access to content://sms. Call from Dispatchers.IO. */
class SmsStore(private val context: Context) {

    private val projection = arrayOf(
        Sms._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.READ, Sms.STATUS, Sms.SUBSCRIPTION_ID,
    )

    fun get(id: Long): ProviderSms? = query("${Sms._ID} = ?", arrayOf(id.toString()), null).firstOrNull()

    fun forThreads(threadIds: List<Long>): List<ProviderSms> {
        if (threadIds.isEmpty()) return emptyList()
        val placeholders = threadIds.joinToString(",") { "?" }
        return query("${Sms.THREAD_ID} in ($placeholders)", threadIds.map { it.toString() }.toTypedArray(), "${Sms.DATE} asc")
    }

    fun all(): List<ProviderSms> = query(null, null, "${Sms.DATE} asc")

    fun byIds(ids: List<Long>): List<ProviderSms> {
        if (ids.isEmpty()) return emptyList()
        val placeholders = ids.joinToString(",") { "?" }
        return query("${Sms._ID} in ($placeholders)", ids.map { it.toString() }.toTypedArray(), null)
    }

    fun unreadCountsByThread(): Map<Long, Int> {
        val out = HashMap<Long, Int>()
        context.contentResolver.query(
            Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID), "${Sms.READ} = 0 and ${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX}", null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val t = c.getLong(0)
                out[t] = (out[t] ?: 0) + 1
            }
        }
        return out
    }

    fun insertIncoming(address: String, body: String, date: Long, dateSent: Long, subscriptionId: Int): Long? {
        val values = ContentValues().apply {
            put(Sms.ADDRESS, address)
            put(Sms.BODY, body)
            put(Sms.DATE, date)
            put(Sms.DATE_SENT, dateSent)
            put(Sms.READ, 0)
            put(Sms.SEEN, 0)
            put(Sms.TYPE, Sms.MESSAGE_TYPE_INBOX)
            if (subscriptionId >= 0) put(Sms.SUBSCRIPTION_ID, subscriptionId)
        }
        val uri = context.contentResolver.insert(Sms.Inbox.CONTENT_URI, values) ?: return null
        return uri.lastPathSegment?.toLongOrNull()
    }

    /** Fix #5: puts a binned message back as it was: same type, date, read flag and SIM. */
    fun insertRestored(address: String, body: String, date: Long, type: Int, read: Boolean, subId: Int): Long? {
        val values = ContentValues().apply {
            put(Sms.ADDRESS, address)
            put(Sms.BODY, body)
            put(Sms.DATE, date)
            put(Sms.TYPE, type)
            put(Sms.READ, if (read) 1 else 0)
            put(Sms.SEEN, 1)
            if (subId >= 0) put(Sms.SUBSCRIPTION_ID, subId)
        }
        val uri = context.contentResolver.insert(Sms.CONTENT_URI, values) ?: return null
        return uri.lastPathSegment?.toLongOrNull()
    }

    /** [threadId] pins the row to a thread the provider would not pick from the address (S28 group threads). */
    fun insertOutgoing(address: String, body: String, date: Long, threadId: Long? = null, subId: Int? = null): Long? {
        val values = ContentValues().apply {
            put(Sms.ADDRESS, address)
            if (threadId != null) put(Sms.THREAD_ID, threadId)
            put(Sms.BODY, body)
            put(Sms.DATE, date)
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
            put(Sms.TYPE, Sms.MESSAGE_TYPE_OUTBOX)
            if (subId != null && subId >= 0) put(Sms.SUBSCRIPTION_ID, subId)
        }
        val uri = context.contentResolver.insert(Sms.CONTENT_URI, values) ?: return null
        return uri.lastPathSegment?.toLongOrNull()
    }

    /** The delivery report column, so another SMS app (or a re-sync after a schema change) sees it too. */
    fun setStatus(id: Long, status: Int) {
        val values = ContentValues().apply { put(Sms.STATUS, status) }
        context.contentResolver.update(uriFor(id), values, null, null)
    }

    fun setType(id: Long, type: Int) {
        val values = ContentValues().apply { put(Sms.TYPE, type) }
        context.contentResolver.update(uriFor(id), values, null, null)
    }

    fun markThreadsRead(threadIds: List<Long>) {
        if (threadIds.isEmpty()) return
        val values = ContentValues().apply { put(Sms.READ, 1); put(Sms.SEEN, 1) }
        val placeholders = threadIds.joinToString(",") { "?" }
        context.contentResolver.update(
            Sms.CONTENT_URI, values,
            "${Sms.THREAD_ID} in ($placeholders) and ${Sms.READ} = 0",
            threadIds.map { it.toString() }.toTypedArray(),
        )
    }

    fun deleteThreads(threadIds: List<Long>) {
        if (threadIds.isEmpty()) return
        val placeholders = threadIds.joinToString(",") { "?" }
        context.contentResolver.delete(Sms.CONTENT_URI, "${Sms.THREAD_ID} in ($placeholders)", threadIds.map { it.toString() }.toTypedArray())
    }

    /** Flags the newest incoming message of each thread unread, so the thread shows as unread again. */
    fun markLatestUnread(threadIds: List<Long>) {
        for (t in threadIds) {
            val latest = query("${Sms.THREAD_ID} = ? and ${Sms.TYPE} = ${Sms.MESSAGE_TYPE_INBOX}", arrayOf(t.toString()), "${Sms.DATE} desc").firstOrNull() ?: continue
            val values = ContentValues().apply { put(Sms.READ, 0) }
            context.contentResolver.update(uriFor(latest.id), values, null, null)
        }
    }

    fun delete(ids: List<Long>) {
        if (ids.isEmpty()) return
        val placeholders = ids.joinToString(",") { "?" }
        context.contentResolver.delete(Sms.CONTENT_URI, "${Sms._ID} in ($placeholders)", ids.map { it.toString() }.toTypedArray())
    }

    private fun uriFor(id: Long): Uri = Uri.withAppendedPath(Sms.CONTENT_URI, id.toString())

    private fun query(selection: String?, args: Array<String>?, order: String?): List<ProviderSms> {
        val out = ArrayList<ProviderSms>()
        val cursor = try {
            context.contentResolver.query(Sms.CONTENT_URI, projection, selection, args, order)
        } catch (e: SecurityException) {
            null
        } ?: return out
        cursor.use { c ->
            val iId = c.getColumnIndexOrThrow(Sms._ID)
            val iThread = c.getColumnIndexOrThrow(Sms.THREAD_ID)
            val iAddr = c.getColumnIndexOrThrow(Sms.ADDRESS)
            val iBody = c.getColumnIndexOrThrow(Sms.BODY)
            val iDate = c.getColumnIndexOrThrow(Sms.DATE)
            val iType = c.getColumnIndexOrThrow(Sms.TYPE)
            val iRead = c.getColumnIndexOrThrow(Sms.READ)
            val iStatus = c.getColumnIndexOrThrow(Sms.STATUS)
            val iSub = c.getColumnIndex(Sms.SUBSCRIPTION_ID)
            while (c.moveToNext()) {
                out += ProviderSms(
                    id = c.getLong(iId),
                    threadId = c.getLong(iThread),
                    address = c.getString(iAddr) ?: "",
                    body = c.getString(iBody) ?: "",
                    date = c.getLong(iDate),
                    type = c.getInt(iType),
                    read = c.getInt(iRead) == 1,
                    status = if (c.isNull(iStatus)) Sms.STATUS_NONE else c.getInt(iStatus),
                    subId = if (iSub < 0 || c.isNull(iSub)) -1 else c.getInt(iSub),
                )
            }
        }
        return out
    }

    companion object {
        /**
         * Asks RoleManager on Android 10+. On Android 16 `Telephony.Sms.getDefaultSmsPackage` returns null even while
         * this app holds the SMS role, which made the whole app think it was not the SMS app.
         */
        fun isDefaultSmsApp(context: Context): Boolean =
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS) == true
            } else {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }
    }
}
