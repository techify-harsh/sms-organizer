package com.example.smsclone.domain.finance

import com.example.smsclone.data.db.AccountKind
import com.example.smsclone.data.db.BalanceKind
import com.example.smsclone.data.db.FinanceEvent
import com.example.smsclone.data.db.FinanceKind
import java.util.Locale

/**
 * Reads one bank SMS, strictest first:
 *  1. a named per-bank rule from rules.json;
 *  2. the noise filter (OTPs, reminders, collect requests, offers...): not money that moved, so no row;
 *  3. a generic reading: a currency-marked amount, a debit or credit word, an account hint, a balance label;
 *  4. "unparsed money": a bank SMS with an amount and a money word that nothing understood. Kept as a row, never dropped.
 * Pure Kotlin, so JVM tests run every rule's examples and the coverage count over a real inbox.
 */
class FinanceParser(val rules: FinanceRules) {

    enum class Layer { RULE, NOISE, GENERIC, UNPARSED, NONE }

    data class Outcome(val layer: Layer, val event: FinanceEvent?, val ruleId: String?)

    private val amount = Regex(FinanceRules.expand("(?<![A-Za-z]){CUR}(?<n>{NUM})(?:/-)?"), RegexOption.IGNORE_CASE)
    private val bareNumber = Regex(FinanceRules.expand("^\\s*[:\\-]?\\s*(?:{CUR})?(?<n>{NUM})"), RegexOption.IGNORE_CASE)
    private val whitespace = Regex("[\\s\\u00A0\\u2009\\u202F]+")

    /** Senders Finance reads at all: the issuer table, plus any sender named like a bank. */
    fun isMoneySender(family: String): Boolean {
        val f = family.uppercase(Locale.ROOT)
        return rules.issuerFor(f) != null || f.endsWith("BK") || f.endsWith("BNK") || f.contains("BANK")
    }

    /** The generic layers skip issuers marked "generic": false (a shop's wallet). */
    private fun genericAllowed(family: String) = rules.issuerFor(family)?.generic ?: true

    fun parse(smsId: Long, family: String, rawBody: String, smsDate: Long): Outcome {
        val fam = family.uppercase(Locale.ROOT)
        if (!isMoneySender(fam)) return Outcome(Layer.NONE, null, null)
        val body = whitespace.replace(rawBody, " ").trim()

        for (rule in rules.rulesFor(fam)) {
            val m = rule.regex.find(body) ?: continue
            val e = fromRule(rule, m, body, smsId, fam, smsDate) ?: continue
            return Outcome(Layer.RULE, e, rule.id)
        }
        rules.noise.firstOrNull { it.regex.containsMatchIn(body) }?.let { return Outcome(Layer.NOISE, null, it.id) }
        if (!genericAllowed(fam)) return Outcome(Layer.NONE, null, null)
        generic(body, smsId, fam, smsDate)?.let { return Outcome(Layer.GENERIC, it, it.ruleId) }
        unparsed(body, smsId, fam, smsDate)?.let { return Outcome(Layer.UNPARSED, it, it.ruleId) }
        return Outcome(Layer.NONE, null, null)
    }

    private fun fromRule(rule: FinanceRules.Rule, m: MatchResult, body: String, smsId: Long, family: String, smsDate: Long): FinanceEvent? {
        val g = m.groups as? MatchNamedGroupCollection
        fun group(name: String): String? = try { g?.get(name)?.value?.trim()?.takeIf { it.isNotEmpty() } } catch (e: IllegalArgumentException) { null }

        val amountPaise = group("amount")?.let(::paise)
        if (rule.kind != FinanceKind.STATEMENT && rule.kind != FinanceKind.BALANCE && amountPaise == null) return null
        val direction = rule.direction ?: group("dir")?.let(::directionOf)
        val accountKind = rule.account
        val last4 = group("last4")?.filter { it.isDigit() }?.takeLast(4)?.takeIf { it.length >= 2 }
        var balance = group("bal")?.let(::paise)
        var balanceKind = rule.balanceKind
        var outstanding = group("os")?.let(::paise)
        if (balance == null && rule.kind != FinanceKind.STATEMENT) {
            labelledBalance(body)?.let { (kind, value) ->
                if (kind == BalanceKind.OUTSTANDING) outstanding = outstanding ?: value else { balance = value; balanceKind = balanceKind ?: kind }
            }
        }
        if (balance != null) balanceKind = cardAware(balanceKind ?: BalanceKind.AVAILABLE, accountKind)
        if (outstanding == null) labelledBalance(body, only = BalanceKind.OUTSTANDING)?.let { outstanding = it.second }
        return event(
            smsId = smsId, family = family, kind = rule.kind, direction = direction, amountPaise = amountPaise,
            issuer = rule.issuer, accountKind = accountKind, last4 = last4, label = rule.label,
            merchant = group("merchant")?.let(::cleanMerchant) ?: rule.merchant,
            balancePaise = balance, balanceKind = if (balance != null) balanceKind else null, outstandingPaise = outstanding,
            totalDuePaise = group("total")?.let(::paise), minDuePaise = group("min")?.let(::paise),
            dueDate = FinanceDates.dueDate(group("due"), smsDate),
            confirmation = rule.confirmation,
            eventDate = FinanceDates.eventDate(group("date"), smsDate), smsDate = smsDate,
            ruleId = rule.id,
        )
    }

    private fun generic(body: String, smsId: Long, family: String, smsDate: Long): FinanceEvent? {
        val amt = firstAmount(body) ?: return null
        val debit = rules.debitWords.find(body)
        val credit = rules.creditWords.find(body)
        val direction = when {
            debit != null && (credit == null || debit.range.first < credit.range.first) -> "debit"
            credit != null -> "credit"
            else -> return null
        }
        val hint = rules.accountHints.firstNotNullOfOrNull { h -> h.regex.find(body)?.let { h to it } } ?: return null
        val last4 = (hint.second.groups as? MatchNamedGroupCollection)?.get("last4")?.value?.takeLast(4)
        val issuer = rules.issuerFor(family)?.id ?: family
        val bal = labelledBalance(body)
        val balance = bal?.takeIf { it.first != BalanceKind.OUTSTANDING }
        return event(
            smsId = smsId, family = family, kind = FinanceKind.TXN, direction = direction, amountPaise = amt,
            issuer = issuer, accountKind = hint.first.account, last4 = last4, label = null, merchant = null,
            balancePaise = balance?.second, balanceKind = balance?.let { cardAware(it.first, hint.first.account) },
            outstandingPaise = labelledBalance(body, only = BalanceKind.OUTSTANDING)?.second,
            totalDuePaise = null, minDuePaise = null, dueDate = null, confirmation = false,
            eventDate = smsDate, smsDate = smsDate, ruleId = GENERIC,
        )
    }

    private fun unparsed(body: String, smsId: Long, family: String, smsDate: Long): FinanceEvent? {
        val amt = firstAmount(body) ?: return null
        if (!rules.moneyWords.containsMatchIn(body)) return null
        return event(
            smsId = smsId, family = family, kind = FinanceKind.UNPARSED, direction = null, amountPaise = amt,
            issuer = rules.issuerFor(family)?.id ?: family, accountKind = null, last4 = null, label = null, merchant = null,
            balancePaise = null, balanceKind = null, outstandingPaise = null, totalDuePaise = null, minDuePaise = null, dueDate = null,
            confirmation = false, eventDate = smsDate, smsDate = smsDate, ruleId = UNPARSED,
        )
    }

    private fun event(
        smsId: Long, family: String, kind: String, direction: String?, amountPaise: Long?, issuer: String?, accountKind: String?,
        last4: String?, label: String?, merchant: String?, balancePaise: Long?, balanceKind: String?, outstandingPaise: Long?,
        totalDuePaise: Long?, minDuePaise: Long?, dueDate: Long?, confirmation: Boolean, eventDate: Long, smsDate: Long, ruleId: String,
    ) = FinanceEvent(
        smsId = smsId, senderFamily = family, kind = kind, direction = direction, amountPaise = amountPaise,
        issuer = issuer, accountKind = accountKind, last4 = last4, label = label,
        accountKey = accountKey(issuer, accountKind, last4, label),
        merchant = merchant, balancePaise = balancePaise, balanceKind = balanceKind, outstandingPaise = outstandingPaise,
        totalDuePaise = totalDuePaise, minDuePaise = minDuePaise, dueDate = dueDate, confirmation = confirmation,
        eventDate = eventDate, smsDate = smsDate, ruleId = ruleId, rulesVersion = rules.version,
    )

    /** The first currency-marked amount that is not a balance: "Avl bal: Rs 500" never becomes the amount spent. */
    private fun firstAmount(body: String): Long? {
        val balanceSpans = rules.balanceLabels.flatMap { l -> l.regex.findAll(body).map { it.range.first..(it.range.last + 25) } }
        return amount.findAll(body)
            .filterNot { a -> balanceSpans.any { a.range.first in it } }
            .firstNotNullOfOrNull { paise(it.groups[1]!!.value) }
            ?.takeIf { it > 0 }
    }

    /** (kind, paise) from the first balance label followed by a number, in the order rules.json lists the labels. */
    fun labelledBalance(body: String, only: String? = null): Pair<String, Long>? {
        for (label in rules.balanceLabels) {
            if (only != null && label.kind != only) continue
            if (only == null && label.kind == BalanceKind.OUTSTANDING) continue
            for (m in label.regex.findAll(body)) {
                val after = body.substring(m.range.last + 1)
                val n = bareNumber.find(after) ?: continue
                paise(n.groups[1]!!.value)?.let { return label.kind to it }
            }
        }
        return null
    }

    private fun directionOf(word: String): String? = when {
        rules.creditWords.containsMatchIn(word) -> "credit"
        rules.debitWords.containsMatchIn(word) -> "debit"
        else -> null
    }

    companion object {
        const val GENERIC = "generic"
        const val UNPARSED = "unparsed"

        fun accountKey(issuer: String?, kind: String?, last4: String?, label: String?): String? {
            if (issuer == null || kind == null) return null
            return when (kind) {
                AccountKind.WALLET -> "$issuer|$kind|${label.orEmpty()}"
                else -> "$issuer|$kind|${last4.orEmpty()}"
            }
        }

        /** On a card, "available balance" is the available limit. */
        fun cardAware(kind: String, accountKind: String?): String =
            if (accountKind == AccountKind.CARD && kind == BalanceKind.AVAILABLE) BalanceKind.LIMIT else kind

        fun paise(s: String): Long? {
            val clean = s.replace(",", "").trim().trimEnd('.')
            if (clean.isEmpty() || clean == "-") return null
            val v = clean.toBigDecimalOrNull() ?: return null
            return v.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        }

        private val phoneLike = Regex("^[+\\d][\\d\\s/-]{5,}$")
        private val callWord = Regex("^(?:call|sms|dial|contact|report)\\b", RegexOption.IGNORE_CASE)

        /** A merchant only from a named field; never a phone number, a "call ..." line or bare digits. */
        fun cleanMerchant(raw: String): String? {
            val m = raw.trim().trim('.', ',', ';', ':', '-', ' ').replace(Regex("\\s+"), " ")
            if (m.isEmpty() || m.none { it.isLetter() }) return null
            if (phoneLike.matches(m) || callWord.containsMatchIn(m)) return null
            return m.removePrefix("VPA ").removePrefix("vpa ")
        }
    }
}
