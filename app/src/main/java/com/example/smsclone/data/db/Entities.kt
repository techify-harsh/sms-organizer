package com.example.smsclone.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

object Category {
    const val PERSONAL = "personal"
    const val TRANSACTIONS = "transactions"
    const val PROMOTIONS = "promotions"
    val ALL = listOf(PERSONAL, TRANSACTIONS, PROMOTIONS)
}

object CategorySource {
    const val DEFAULT = "default"
    const val HEADER = "header"
    const val KEYWORD = "keyword"
    const val USER = "user"
}

@Entity(
    tableName = "threads_meta",
    indices = [
        Index(value = ["category", "archived", "blocked", "pinned", "lastMessageAt"]),
        Index(value = ["senderFamily"]),
    ],
)
data class ThreadMeta(
    @PrimaryKey val threadId: Long,
    val senderFamily: String,
    val displayName: String,
    val address: String,
    val category: String,
    val categorySource: String,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val archived: Boolean = false,
    val lastMessageAt: Long,
    val unreadCount: Int = 0,
    val snippet: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages_meta",
    indices = [
        Index(value = ["threadId", "receivedAt"]),
        Index(value = ["starred", "receivedAt"]),
        Index(value = ["isOtp", "receivedAt"]),
        Index(value = ["address", "bodyHash", "receivedAt"], unique = true),
    ],
)
data class MessageMeta(
    @PrimaryKey val smsId: Long,
    val threadId: Long,
    val address: String,
    val receivedAt: Long,
    val direction: String, // "in" | "out"
    val starred: Boolean = false,
    val isOtp: Boolean = false,
    val otpCode: String? = null,
    val parserVersion: Int = 0,
    val bodyHash: String,
    val createdAt: Long,
)

@Fts4(notIndexed = ["smsId"])
@Entity(tableName = "messages_fts")
data class MessageFts(
    @ColumnInfo(name = "smsId") val smsId: Long,
    val body: String,
)

@Entity(tableName = "sender_rules", indices = [Index(value = ["pattern", "matchType"], unique = true)])
data class SenderRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val matchType: String, // family | exact | prefix | contains | keyword
    val category: String,
    val moveFuture: Boolean = true,
    val createdBy: String, // user | builtin
    val createdAt: Long,
)
