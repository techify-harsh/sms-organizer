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

        /** A statement whose due date is long gone says nothing about today: the row and banner skip it. */
        fun currentStatement(now: Long): FinanceEvent? = statement?.takeIf { (it.dueDate ?: it.smsDate) >= now - 7 * 24 * 60 * 60 * 1000L }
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
        val hidden = hiddenRows(events, keyed)
        val groups = events.groupBy { keyed[it.smsId]!! }
        val built = groups.map { (key, list) -> account(key, list, hidden, issuerName) }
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

    private const val DAY = 24 * 60 * 60 * 1000L

    /**
     * Rows that repeat money already counted (the original showed them twice):
     *  - a "processed" notice (standing instruction, autopay, the payee-style confirmation) when a spend of the same
     *    amount, same direction, same bank and account (or none named) lies within three days of it;
     *  - an exact duplicate: same account, kind, direction, amount and merchant, the same day, within two hours.
     * Hidden rows still count for the balance; they only leave the list.
     */
    fun hiddenRows(events: List<FinanceEvent>, keyed: Map<Long, String>): Set<Long> {
        val hidden = HashSet<Long>()
        val moves = events.filter { it.amountPaise != null && it.kind != FinanceKind.STATEMENT && it.kind != FinanceKind.BALANCE }
        val primary = moves.filter { !it.confirmation && it.kind != FinanceKind.UNPARSED }.groupBy { it.issuer to it.amountPaise }
        for (c in moves.filter { it.confirmation }) {
            val ck = keyed[c.smsId]!!
            val match = primary[c.issuer to c.amountPaise].orEmpty().any { p ->
                p.direction == c.direction && kotlin.math.abs(p.eventDate - c.eventDate) <= 3 * DAY &&
                    (keyed[p.smsId] == ck || ck.contains("|$OTHER|") || c.accountKind == null)
            }
            if (match) hidden += c.smsId
        }
        moves.filter { it.smsId !in hidden }
            .groupBy { listOf(keyed[it.smsId], it.kind, it.direction, it.amountPaise, it.merchant?.lowercase(), FinanceDates.dayOf(it.eventDate)) }
            .values.forEach { same ->
                val sorted = same.sortedBy { it.smsDate }
                for (i in 1 until sorted.size) if (sorted[i].smsDate - sorted[i - 1].smsDate <= 2 * 60 * 60 * 1000L) hidden += sorted[i].smsId
            }
        return hidden
    }

    private fun account(key: String, list: List<FinanceEvent>, hidden: Set<Long>, issuerName: (String) -> String): Account {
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
            rows = sorted.filter { it.kind != FinanceKind.STATEMENT && it.kind != FinanceKind.BALANCE && it.smsId !in hidden },
        )
    }

    /** Credit, debit or neither (an unparsed money SMS) for colouring a row. */
    fun isCredit(e: FinanceEvent): Boolean? = when (e.direction) {
        "credit" -> true
        "debit" -> false
        else -> null
    }
}
