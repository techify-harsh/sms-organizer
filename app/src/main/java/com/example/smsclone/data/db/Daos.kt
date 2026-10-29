package com.example.smsclone.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ThreadDao {
    @Query(
        "select * from threads_meta where category = :category and archived = 0 and blocked = 0 " +
            "order by pinned desc, lastMessageAt desc",
    )
    fun observeByCategory(category: String): Flow<List<ThreadMeta>>

    @Query("select * from threads_meta where archived = 1 and blocked = 0 order by lastMessageAt desc")
    fun observeArchived(): Flow<List<ThreadMeta>>

    @Query("select * from threads_meta where blocked = 1 order by lastMessageAt desc")
    fun observeBlocked(): Flow<List<ThreadMeta>>

    @Query("select * from threads_meta where threadId = :threadId")
    suspend fun get(threadId: Long): ThreadMeta?

    @Query("select * from threads_meta where senderFamily = :family order by lastMessageAt desc")
    suspend fun byFamily(family: String): List<ThreadMeta>

    @Query("select * from threads_meta where senderFamily in (:families)")
    suspend fun byFamilies(families: List<String>): List<ThreadMeta>

    @Query("select * from threads_meta where senderFamily = :family order by lastMessageAt desc")
    fun observeByFamily(family: String): Flow<List<ThreadMeta>>

    @Query("select * from threads_meta")
    suspend fun all(): List<ThreadMeta>

    @Query(
        "select * from threads_meta where blocked = 0 and (displayName like '%' || :q || '%' or senderFamily like '%' || :q || '%') " +
            "order by lastMessageAt desc limit 50",
    )
    suspend fun searchNames(q: String): List<ThreadMeta>

    @Upsert
    suspend fun upsert(thread: ThreadMeta)

    @Query("update threads_meta set unreadCount = 0, updatedAt = :now where senderFamily = :family")
    suspend fun markFamilyRead(family: String, now: Long)

    @Query("update threads_meta set unreadCount = 0, updatedAt = :now where category = :category")
    suspend fun markCategoryRead(category: String, now: Long)

    @Query("update threads_meta set unreadCount = :count, updatedAt = :now where threadId = :threadId")
    suspend fun setUnread(threadId: Long, count: Int, now: Long)

    @Query("update threads_meta set pinned = :on, updatedAt = :now where senderFamily in (:families)")
    suspend fun setPinned(families: List<String>, on: Boolean, now: Long)

    @Query("update threads_meta set muted = :on, updatedAt = :now where senderFamily in (:families)")
    suspend fun setMuted(families: List<String>, on: Boolean, now: Long)

    @Query("update threads_meta set blocked = :on, updatedAt = :now where senderFamily in (:families)")
    suspend fun setBlocked(families: List<String>, on: Boolean, now: Long)

    @Query("update threads_meta set archived = :on, updatedAt = :now where senderFamily in (:families)")
    suspend fun setArchived(families: List<String>, on: Boolean, now: Long)

    @Query("update threads_meta set category = :category, categorySource = :source, categoryReason = :reason, updatedAt = :now where senderFamily in (:families)")
    suspend fun setCategory(families: List<String>, category: String, source: String, reason: String?, now: Long)

    @Query("update threads_meta set snippet = :snippet, lastMessageAt = :at, updatedAt = :now where threadId = :threadId")
    suspend fun setSnippet(threadId: Long, snippet: String, at: Long, now: Long)

    @Query("delete from threads_meta where threadId in (:threadIds)")
    suspend fun delete(threadIds: List<Long>)

    @Query("delete from threads_meta where threadId not in (:keep)")
    suspend fun deleteNotIn(keep: List<Long>)

    @Query("select category, sum(unreadCount) as unread from threads_meta where archived = 0 and blocked = 0 group by category")
    fun observeUnreadByCategory(): Flow<List<CategoryUnread>>
}

data class CategoryUnread(val category: String, val unread: Int)

/** A starred message or a search hit: message meta joined to its thread and its FTS body. */
data class MessageHit(
    val smsId: Long,
    val threadId: Long,
    val receivedAt: Long,
    val direction: String,
    val displayName: String,
    val senderFamily: String,
    val category: String,
    val body: String,
)

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: MessageMeta): Long

    @Query("select smsId from messages_meta")
    suspend fun allIds(): List<Long>

    @Query("select smsId from messages_meta where starred = 1")
    suspend fun starredIds(): List<Long>

    @Query("select * from messages_meta where threadId in (:threadIds)")
    fun observeForThreads(threadIds: List<Long>): Flow<List<MessageMeta>>

    @Query("select * from messages_meta where threadId in (:threadIds)")
    suspend fun forThreads(threadIds: List<Long>): List<MessageMeta>

    /** Fix #6: threads with at least one message on that SIM. */
    @Query("select distinct threadId from messages_meta where subId = :subId")
    fun observeThreadIdsForSim(subId: Int): Flow<List<Long>>

    @Query("select * from messages_meta where smsId = :smsId")
    suspend fun get(smsId: Long): MessageMeta?

    @Query("select * from messages_meta where direction = 'in' and receivedAt >= :since order by receivedAt desc")
    suspend fun incomingSince(since: Long): List<MessageMeta>

    @Query("update messages_meta set starred = :on where smsId in (:ids)")
    suspend fun setStarred(ids: List<Long>, on: Boolean)

    @Query("update messages_meta set delivery = :state where smsId = :smsId")
    suspend fun setDelivery(smsId: Long, state: String): Int

    @Query("update messages_meta set parserVersion = :version where smsId = :smsId")
    suspend fun setParserVersion(smsId: Long, version: Int)

    @Query("delete from messages_meta where smsId in (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("delete from messages_meta where threadId in (:threadIds)")
    suspend fun deleteForThreads(threadIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFts(fts: MessageFts)

    @Query("delete from messages_fts where smsId in (:ids)")
    suspend fun deleteFts(ids: List<Long>)

    @Query("select body from messages_fts where smsId = :smsId limit 1")
    suspend fun body(smsId: Long): String?

    @Query(
        "select m.smsId, m.threadId, m.receivedAt, m.direction, t.displayName, t.senderFamily, t.category, f.body " +
            "from messages_meta m join threads_meta t on t.threadId = m.threadId " +
            "join messages_fts f on f.smsId = m.smsId " +
            "where m.starred = 1 order by m.receivedAt desc",
    )
    fun observeStarred(): Flow<List<MessageHit>>

    @Query(
        "select m.smsId, m.threadId, m.receivedAt, m.direction, t.displayName, t.senderFamily, t.category, f.body " +
            "from messages_fts f join messages_meta m on m.smsId = f.smsId " +
            "join threads_meta t on t.threadId = m.threadId " +
            "where messages_fts match :query and t.blocked = 0 order by m.receivedAt desc limit 200",
    )
    suspend fun search(query: String): List<MessageHit>
}

@Dao
interface RuleDao {
    @Query("select * from sender_rules")
    suspend fun all(): List<SenderRule>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rules: List<SenderRule>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: SenderRule)

    @Query("delete from sender_rules where pattern = :pattern and matchType = :matchType and createdBy = 'user'")
    suspend fun deleteUserRule(pattern: String, matchType: String)

    @Query("select count(*) from sender_rules")
    suspend fun count(): Int
}

@Dao
interface ReminderDao {
    @Query("select * from reminders where sourceSmsId = :smsId limit 1")
    suspend fun bySourceSms(smsId: Long): Reminder?

    @Query("select * from reminders where status = 'active' order by case when dueAt is null then 1 else 0 end, dueAt asc, scheduledAt asc")
    fun observeActive(): Flow<List<Reminder>>

    @Query("select * from reminders where status != 'active' order by updatedAt desc limit 200")
    fun observeHistory(): Flow<List<Reminder>>

    @Query("select * from reminders where status = 'active'")
    suspend fun active(): List<Reminder>

    @Query("select * from reminders where status != 'active'")
    suspend fun closed(): List<Reminder>

    @Query("select * from reminders where id = :id")
    suspend fun get(id: Long): Reminder?

    @Query("select * from reminders where dedupeKey = :key")
    suspend fun byDedupeKey(key: String): Reminder?

    @Query("select count(*) from reminders where status = 'active' and dueAt between :from and :to")
    fun observeDueBetween(from: Long, to: Long): Flow<Int>

    @Upsert
    suspend fun upsert(reminder: Reminder): Long

    @Query("update reminders set status = :status, updatedAt = :now where id = :id")
    suspend fun setStatus(id: Long, status: String, now: Long)

    @Query("update reminders set notifiedAt = :at, updatedAt = :at where id = :id")
    suspend fun setNotified(id: Long, at: Long)

    @Query("delete from reminders where sourceSmsId in (:smsIds)")
    suspend fun deleteForMessages(smsIds: List<Long>)

    @Query("delete from reminders where id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ScheduledSmsDao {
    @Query("select * from scheduled_sms where senderFamily = :family and status in ('pending','sending') order by sendAt asc")
    fun observePendingForFamily(family: String): Flow<List<ScheduledSms>>

    @Query("select * from scheduled_sms where status = 'pending' order by sendAt asc")
    suspend fun pending(): List<ScheduledSms>

    @Query("select * from scheduled_sms where id = :id")
    suspend fun get(id: Long): ScheduledSms?

    @Upsert
    suspend fun upsert(row: ScheduledSms): Long

    @Query("update scheduled_sms set status = :status, sentSmsId = :sentSmsId, lastError = :error, attempts = attempts + :attempt, updatedAt = :now where id = :id")
    suspend fun setStatus(id: Long, status: String, now: Long, sentSmsId: Long? = null, error: String? = null, attempt: Int = 0)

    @Query("delete from scheduled_sms where id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface QuickReplyDao {
    @Query("select * from quick_replies order by position asc")
    fun observeAll(): Flow<List<QuickReply>>

    @Query("select * from quick_replies order by position asc")
    suspend fun all(): List<QuickReply>

    @Query("select count(*) from quick_replies")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rows: List<QuickReply>)

    @Upsert
    suspend fun upsert(row: QuickReply)

    @Query("delete from quick_replies where id = :id")
    suspend fun delete(id: Long)

    @Query("delete from quick_replies")
    suspend fun clear()
}

@Dao
interface BackupDao {
    @Query("select * from backups where status != 'failed' order by createdAt desc limit 1")
    fun observeLatest(): Flow<BackupRecord?>

    @Insert
    suspend fun insert(row: BackupRecord): Long
}

@Dao
interface BinDao {
    @Insert
    suspend fun insertAll(rows: List<BinnedSms>): List<Long>

    @Query("select * from bin order by deletedAt desc, date desc")
    fun observeAll(): Flow<List<BinnedSms>>

    @Query("select * from bin")
    suspend fun all(): List<BinnedSms>

    @Query("select * from bin where id in (:ids) order by date asc")
    suspend fun byIds(ids: List<Long>): List<BinnedSms>

    @Query("delete from bin where id in (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("delete from bin where deletedAt < :cutoff")
    suspend fun purgeBefore(cutoff: Long): Int

    @Query("delete from bin")
    suspend fun clear()
}

@Dao
interface FinanceDao {
    /** Only events whose SMS is still here: deletes, the bin and reused provider ids drop out without bookkeeping. */
    @Query("select f.* from finance_events f join messages_meta m on m.smsId = f.smsId")
    fun observeAll(): Flow<List<FinanceEvent>>

    @Query("select f.* from finance_events f join messages_meta m on m.smsId = f.smsId")
    suspend fun all(): List<FinanceEvent>

    @Query("select * from finance_events where smsId = :smsId")
    suspend fun get(smsId: Long): FinanceEvent?

    @Upsert
    suspend fun upsert(event: FinanceEvent)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<FinanceEvent>)

    @Query("delete from finance_events where smsId = :smsId")
    suspend fun delete(smsId: Long)

    @Query("delete from finance_events")
    suspend fun deleteAll()

    @Query("select count(*) from finance_events")
    suspend fun count(): Int
}
