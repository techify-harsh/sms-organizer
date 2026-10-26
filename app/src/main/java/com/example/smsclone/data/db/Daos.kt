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

    @Query("select * from threads_meta where threadId = :threadId")
    suspend fun get(threadId: Long): ThreadMeta?

    @Query("select * from threads_meta where senderFamily = :family order by lastMessageAt desc")
    suspend fun byFamily(family: String): List<ThreadMeta>

    @Query("select * from threads_meta where senderFamily = :family order by lastMessageAt desc")
    fun observeByFamily(family: String): Flow<List<ThreadMeta>>

    @Query("select * from threads_meta")
    suspend fun all(): List<ThreadMeta>

    @Upsert
    suspend fun upsert(thread: ThreadMeta)

    @Query("update threads_meta set unreadCount = 0, updatedAt = :now where senderFamily = :family")
    suspend fun markFamilyRead(family: String, now: Long)

    @Query("update threads_meta set unreadCount = 0, updatedAt = :now where category = :category")
    suspend fun markCategoryRead(category: String, now: Long)

    @Query("update threads_meta set unreadCount = :count, updatedAt = :now where threadId = :threadId")
    suspend fun setUnread(threadId: Long, count: Int, now: Long)

    @Query("delete from threads_meta where threadId not in (:keep)")
    suspend fun deleteNotIn(keep: List<Long>)

    @Query("select category, sum(unreadCount) as unread from threads_meta where archived = 0 and blocked = 0 group by category")
    fun observeUnreadByCategory(): Flow<List<CategoryUnread>>
}

data class CategoryUnread(val category: String, val unread: Int)

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: MessageMeta): Long

    @Query("select smsId from messages_meta")
    suspend fun allIds(): List<Long>

    @Query("select * from messages_meta where threadId in (:threadIds)")
    fun observeForThreads(threadIds: List<Long>): Flow<List<MessageMeta>>

    @Query("select * from messages_meta where smsId = :smsId")
    suspend fun get(smsId: Long): MessageMeta?

    @Query("delete from messages_meta where smsId in (:ids)")
    suspend fun delete(ids: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFts(fts: MessageFts)
}

@Dao
interface RuleDao {
    @Query("select * from sender_rules")
    suspend fun all(): List<SenderRule>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rules: List<SenderRule>)

    @Query("select count(*) from sender_rules")
    suspend fun count(): Int
}
