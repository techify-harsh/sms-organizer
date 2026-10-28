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
    /** Banks, cards, UPI and wallets, loans, investments, insurance and bills; shown as "Transactions" (the original's name). Split out of Updates on Harsh's ask. */
    const val FINANCE = "finance"
    val ALL = listOf(PERSONAL, FINANCE, TRANSACTIONS, PROMOTIONS)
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
    /** What decided it, for "Why is this message here?": the TRAI suffix for header, the matched phrase for keyword, the move time (epoch ms) for user. */
    val categoryReason: String? = null,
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

/** What the network said about an outgoing SMS. Null until a report arrives (or when the carrier never sends one). */
object DeliveryStatus {
    const val DELIVERED = "delivered"
    const val FAILED = "failed"
}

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
    val delivery: String? = null, // DeliveryStatus, outgoing only
    val createdAt: Long,
    @ColumnInfo(defaultValue = "-1") val subId: Int = -1, // v6: the SIM it came in on or went out from; -1 when unknown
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

object ReminderType {
    const val BILL = "bill"
    const val ORDER = "order"
    const val APPOINTMENT = "appointment"
    const val EVENT = "event"
    const val TRAVEL = "travel"
    const val CUSTOM = "custom"
}

object ReminderStatus {
    const val ACTIVE = "active"
    const val DONE = "done"
    const val DISMISSED = "dismissed"
}

/** One card on the Reminders tab. Extracted from an SMS by a parser, or typed in by the user (custom). */
@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["status", "dueAt", "scheduledAt"]),
        Index(value = ["sourceSmsId"]),
    ],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val subtitle: String? = null,
    val vendor: String? = null,
    val amountPaise: Long? = null,
    val currency: String = "INR",
    val dueAt: Long? = null,
    val scheduledAt: Long? = null,
    val status: String = ReminderStatus.ACTIVE,
    val sourceSmsId: Long? = null,
    val sourceFamily: String? = null,
    val actionLabel: String? = null,
    val actionUrl: String? = null,
    val parserId: String? = null,
    val parserVersion: Int = 0,
    val dedupeKey: String,
    val notifiedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

object ScheduledStatus {
    const val PENDING = "pending"
    const val SENDING = "sending"
    const val SENT = "sent"
    const val FAILED = "failed"
    const val CANCELLED = "cancelled"
}

/** A message the user asked to send later. An exact alarm fires it; BootReceiver re-arms it. */
@Entity(tableName = "scheduled_sms", indices = [Index(value = ["status", "sendAt"]), Index(value = ["senderFamily"])])
data class ScheduledSms(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val address: String,
    val senderFamily: String,
    val body: String,
    val sendAt: Long,
    val status: String = ScheduledStatus.PENDING,
    val sentSmsId: Long? = null,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "quick_replies")
data class QuickReply(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val position: Int,
)

/** One backup written (or restored). Local file or a folder the user picked; Drive comes with the release build. */
@Entity(tableName = "backups")
data class BackupRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val location: String, // file | folder
    val uri: String?,
    val messageCount: Int,
    val sizeBytes: Long,
    val status: String, // done | failed | restored
    val createdAt: Long,
)

/** v6, fix #5: a deleted message, kept 30 days so it can be put back. A full copy, because the provider row is gone. */
@Entity(tableName = "bin", indices = [Index(value = ["deletedAt"])])
data class BinnedSms(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val address: String,
    val senderFamily: String,
    val displayName: String,
    val body: String,
    val date: Long,
    val type: Int,
    val read: Boolean,
    val subId: Int,
    val starred: Boolean,
    val deletedAt: Long,
)

/** What a money SMS turned out to be. Txn moves money; balance only reports one; the rest are card dues and payments. */
object FinanceKind {
    const val TXN = "txn"
    const val BALANCE = "balance"
    const val BILL_PAYMENT = "bill-payment"
    const val STATEMENT = "statement"
    const val REVERSAL = "reversal"
    /** A money SMS from a bank that no rule understood: kept and shown, never dropped. */
    const val UNPARSED = "unparsed"
}

object AccountKind {
    const val ACCOUNT = "account"
    const val CARD = "card"
    const val WALLET = "wallet"
}

object BalanceKind {
    const val AVAILABLE = "available"
    const val LIMIT = "limit"
    const val OUTSTANDING = "outstanding"
}

/**
 * v7, Finance: one parsed money SMS. The Finance tab is a view over these rows, so a better rule re-parses history
 * without touching the screen. [accountKey] is issuer|kind|last digits (or the wallet's name); null when the SMS names
 * no account. [confirmation]: a "payment processed" notice that may repeat a spend already counted (standing
 * instructions, autopay); the ledger shows it only when no matching spend exists.
 */
@Entity(
    tableName = "finance_events",
    indices = [Index(value = ["accountKey", "eventDate"]), Index(value = ["smsDate"])],
)
data class FinanceEvent(
    @PrimaryKey val smsId: Long,
    val senderFamily: String,
    val kind: String,
    val direction: String?, // "debit" | "credit"
    val amountPaise: Long?,
    val issuer: String?,
    val accountKind: String?,
    val last4: String?,
    val label: String?, // wallet name, e.g. "PayZapp"
    val accountKey: String?,
    val merchant: String?,
    val balancePaise: Long?,
    val balanceKind: String?,
    val outstandingPaise: Long?,
    val totalDuePaise: Long?,
    val minDuePaise: Long?,
    val dueDate: Long?,
    val confirmation: Boolean,
    val eventDate: Long,
    val smsDate: Long,
    val ruleId: String,
    val rulesVersion: Int,
)
