package com.example.smsclone.domain.finance

import com.example.smsclone.data.db.AccountKind
import com.example.smsclone.data.db.FinanceEvent
import com.example.smsclone.data.db.FinanceKind

/**
 * Turns parsed money SMS into what the Finance tab shows: one entry per account, card and wallet, with its latest
 * balance (and where it came from), the card's latest statement, and its money rows. Pure, so the rules for which
 * balance wins and which rows count are JVM-tested.
 */
object FinanceLedger {

    data class Account(
        val key: String,
        val issuer: String,
        val issuerName: String,
        val kind: String, // AccountKind, or OTHER for an issuer's messages that name no account
        val last4: String?,
        val label: String?,
        /** The event carrying the latest balance: its date is the "as of", its SMS the source. */
        val balance: FinanceEvent?,
        val outstanding: FinanceEvent?,
        val statement: FinanceEvent?,
        /** Card bill payments since the latest statement arrived. */
        val paidSinceStatementPaise: Long,
        val lastActivity: Long,
        val rows: List<FinanceEvent>,
    ) {
        val title: String
            get() = when (kind) {
                AccountKind.WALLET -> listOfNotNull(issuerName, label).joinToString(" ")
                OTHER -> issuerName
                else -> if (last4.isNullOrEmpty()) issuerName else "$issuerName XX$last4"
            }

        /** The date the row's "as of" names: the balance's own date, else the latest activity. */
        val asOf: Long get() = balance?.eventDate ?: lastActivity
        val statementPaid: Boolean get() = statement?.totalDuePaise?.let { it > 0 && paidSinceStatementPaise >= it } ?: false
    }

    data class Book(val accounts: List<Account>, val cards: List<Account>, val wallets: List<Account>, val other: List<Account>) {
        val all: List<Account> get() = accounts + cards + wallets + other
        fun find(key: String): Account? = all.firstOrNull { it.key == key }
        val isEmpty: Boolean get() = all.isEmpty()
    }

    const val OTHER = "other"

    /** Newest first: by the date the money moved, then by when the SMS came. */
    val newestFirst: Comparator<FinanceEvent> = compareByDescending<FinanceEvent> { it.eventDate }.thenByDescending { it.smsDate }

    fun build(events: List<FinanceEvent>, issuerName: (String) -> String): Book {
        val keyed = resolveAccounts(events)
        val groups = events.groupBy { keyed[it.smsId]!! }
        val built = groups.map { (key, list) -> account(key, list, issuerName) }
        fun of(kind: String) = built.filter { it.kind == kind }.sortedByDescending { it.asOf }
        return Book(of(AccountKind.ACCOUNT), of(AccountKind.CARD), of(AccountKind.WALLET), of(OTHER))
    }

    /**
     * Each event's account key. Full keys (four digits, or a wallet) name accounts outright. An SMS that gives fewer
     * digits, or none, joins the one account of that bank and kind its digits fit; with no fit it gets its own entry
     * (digits) or goes to the bank's "other" list (none), so it is never lost.
     */
    fun resolveAccounts(events: List<FinanceEvent>): Map<Long, String> {
        val full = events.filter { isFullKey(it) }.mapNotNull { it.accountKey }.toSet()
        val fullByBankKind = full.groupBy { it.substringBeforeLast('|') }
        return events.associate { e ->
            val key = when {
                e.issuer == null || e.accountKind == null -> otherKey(e.issuer ?: e.senderFamily)
                isFullKey(e) -> e.accountKey!!
                else -> {
                    val digits = e.last4.orEmpty()
                    val fits = fullByBankKind["${e.issuer}|${e.accountKind}"].orEmpty().filter { it.substringAfterLast('|').endsWith(digits) }
                    when {
                        fits.size == 1 -> fits.single()
                        digits.isNotEmpty() -> e.accountKey!!
                        else -> otherKey(e.issuer)
                    }
                }
            }
            e.smsId to key
        }
    }

    private fun isFullKey(e: FinanceEvent) =
        e.accountKey != null && (e.accountKind == AccountKind.WALLET || (e.last4?.length ?: 0) >= 4)

    fun otherKey(issuer: String) = "$issuer|$OTHER|"

    private fun account(key: String, list: List<FinanceEvent>, issuerName: (String) -> String): Account {
        val parts = key.split('|')
        val issuer = parts[0]
        val kind = parts.getOrElse(1) { OTHER }
        val tail = parts.getOrElse(2) { "" }.ifEmpty { null }
        val sorted = list.sortedWith(newestFirst)
        val statement = list.filter { it.kind == FinanceKind.STATEMENT }.maxByOrNull { it.smsDate }
        val paid = statement?.let { s ->
            list.filter { it.kind == FinanceKind.BILL_PAYMENT && it.smsDate > s.smsDate }.sumOf { it.amountPaise ?: 0L }
        } ?: 0L
        return Account(
            key = key,
            issuer = issuer,
            issuerName = issuerName(issuer),
            kind = kind,
            last4 = if (kind == AccountKind.WALLET) null else tail,
            label = if (kind == AccountKind.WALLET) tail else null,
            balance = sorted.firstOrNull { it.balancePaise != null },
            outstanding = sorted.firstOrNull { it.outstandingPaise != null },
            statement = statement,
            paidSinceStatementPaise = paid,
            lastActivity = sorted.firstOrNull()?.eventDate ?: 0L,
            rows = sorted.filter { it.kind != FinanceKind.STATEMENT && it.kind != FinanceKind.BALANCE },
        )
    }

    /** Credit, debit or neither (an unparsed money SMS) for colouring a row. */
    fun isCredit(e: FinanceEvent): Boolean? = when (e.direction) {
        "credit" -> true
        "debit" -> false
        else -> null
    }
}
