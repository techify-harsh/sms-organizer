package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.db.SenderRule
import com.example.smsclone.data.sms.SenderNormalizer

/**
 * Rules-based category decision. Precedence: user rule > TRAI -P suffix > phone number > Transactions (a listed money
 * sender's registered ID) > other TRAI suffixes > keyword rules on alphanumeric headers > Updates by default.
 * Returns the category and why, so Settings can explain it and replica-diff can measure it.
 */
object Classifier {

    /** Reason prefix when the sender is on the money list ("sender:JM-HDFCBK-S", the full ID). */
    const val SENDER_REASON = "sender:"

    /** A phone number whose incoming messages read like offers this many times gets the "Move to Offers" banner. */
    const val PROMO_SUGGEST_THRESHOLD = 3

    /** [reason] is what "Why is this message here?" quotes: the header suffix, the matched phrase, or a user rule's time. */
    data class Decision(val category: String, val source: String, val reason: String? = null)

    private val promoKeywords = listOf(
        "% off", "%off", "offer", "sale", "cashback", "t&c", "tnc", "reply stop", "unsubscribe",
        "hurry", "discount", "coupon", "flat ", "deal", "free delivery", "limited time", "shop now",
        "exclusive", "buy now", "use code",
    )
    private val transactionalSignals = Regex(
        "(otp|one[- ]time|verification code|passcode|debited|credited|spent|withdrawn|deposited|" +
            "a/c|acct|account|balance|bal:|due on|due date|bill|invoice|order|pnr|booking|ticket|" +
            "appointment|delivered|shipped|arriving|flight|train|payment|paid|txn|transaction|upi|emi)",
        RegexOption.IGNORE_CASE,
    )
    private val amount = Regex("(rs\\.?|inr|₹)\\s?[0-9][0-9,]*(\\.[0-9]{1,2})?", RegexOption.IGNORE_CASE)

    private val financeWords = Regex(
        "\\b(debited|credited|a/c|acct|account no|avl bal|available bal|upi|neft|imps|rtgs|card ending|credit card|" +
            "debit card|emi|loan|sip|mutual fund|folio|demat|premium|policy no|txn|transaction|spent|withdrawn|" +
            "deposited|statement|amount due|bill amount|minimum due|autopay|mandate|refund)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** A money word next to an amount, or null. It no longer sorts anything: SenderTrust uses it to spot bank wording. */
    fun financeWord(body: String): String? = if (amount.containsMatchIn(body)) financeWords.find(body)?.value else null

    /**
     * Transactions (category "finance") takes only senders on [MoneySenders]' fixed list, by their exact registered
     * ID and the message's date (for IDs from before the -S/-T suffixes). No name patterns and no message wording:
     * a fraud SMS can copy either. A user's move to Transactions holds only for a registered ID.
     */
    fun classify(
        sender: SenderNormalizer.Sender,
        address: String,
        body: String,
        rules: List<SenderRule>,
        date: Long = System.currentTimeMillis(),
    ): Decision {
        val lower = body.lowercase()
        val addr = address.trim()

        rules.filter { it.createdBy == "user" && allowed(it.category, sender) }.firstOrNull { it.matches(sender, addr, lower) }?.let {
            return Decision(it.category, CategorySource.USER, it.createdAt.toString())
        }

        if (sender.headerSuffix == 'P') return Decision(Category.PROMOTIONS, CategorySource.HEADER, "P")

        if (sender.isPhone) return Decision(Category.PERSONAL, CategorySource.DEFAULT)

        if (MoneySenders.admits(sender, date)) return Decision(Category.FINANCE, CategorySource.KEYWORD, SENDER_REASON + addr)

        when (val suffix = sender.headerSuffix) {
            'S', 'T', 'G' -> return Decision(Category.TRANSACTIONS, CategorySource.HEADER, suffix.toString())
        }

        rules.filter { it.createdBy == "builtin" && allowed(it.category, sender) }.firstOrNull { it.matches(sender, addr, lower) }?.let {
            if (it.category == Category.PROMOTIONS && looksTransactional(body)) {
                return Decision(Category.TRANSACTIONS, CategorySource.KEYWORD, transactionalWord(body))
            }
            return Decision(it.category, CategorySource.KEYWORD, it.pattern.trim())
        }

        return if (looksPromotional(body)) {
            Decision(Category.PROMOTIONS, CategorySource.KEYWORD, promoKeywords.first { lower.contains(it) }.trim())
        } else {
            Decision(Category.TRANSACTIONS, CategorySource.DEFAULT)
        }
    }

    /** Transactions is closed to anything without an operator code, whoever asks. */
    fun allowed(category: String, sender: SenderNormalizer.Sender): Boolean = category != Category.FINANCE || sender.registered

    /** Offer wording without the amount-plus-debit/OTP signals that pin a message to Updates. */
    fun looksPromotional(body: String): Boolean {
        val lower = body.lowercase()
        return promoKeywords.any { lower.contains(it) } && !looksTransactional(body)
    }

    /**
     * Step 5 of the architecture: numbers stay in People (a person may forward one offer), but a number that sends
     * offer wording in [PROMO_SUGGEST_THRESHOLD] or more messages is offered a move. Never after the user chose.
     */
    fun promoSuggestionCount(sender: SenderNormalizer.Sender, category: String, source: String, incomingBodies: List<String>): Int {
        if (!sender.isPhone || category != Category.PERSONAL || source == CategorySource.USER) return 0
        val hits = incomingBodies.count { looksPromotional(it) }
        return if (hits >= PROMO_SUGGEST_THRESHOLD) hits else 0
    }

    /** The word that pinned an offer-looking message to Updates ("debited", "OTP"), as the user wrote it. */
    fun transactionalWord(body: String): String? = transactionalSignals.find(body)?.value

    fun looksTransactional(body: String): Boolean =
        transactionalSignals.containsMatchIn(body) && (amount.containsMatchIn(body) || Otp.find(body) != null)

    /**
     * "family" and "exact" are the chat's own key, case and all. "header" (a move carried over from 0.2, when chats were
     * per header) matches registered IDs only. "prefix" and "contains" never match an ID without an operator code, so
     * a rule made on a bank cannot pull in "HDFCBK-S".
     */
    private fun SenderRule.matches(sender: SenderNormalizer.Sender, addr: String, lowerBody: String): Boolean =
        when (matchType) {
            "family" -> pattern == sender.family
            "exact" -> pattern == addr
            "header" -> sender.registered && pattern.equals(sender.header, ignoreCase = true)
            "prefix" -> !offRegister(sender) && addr.uppercase().startsWith(pattern.uppercase())
            "contains" -> !offRegister(sender) && addr.uppercase().contains(pattern.uppercase())
            "keyword" -> lowerBody.contains(pattern.lowercase())
            else -> false
        }

    private fun offRegister(sender: SenderNormalizer.Sender) =
        sender.kind == SenderNormalizer.Kind.UNPREFIXED || sender.kind == SenderNormalizer.Kind.MALFORMED || sender.kind == SenderNormalizer.Kind.NON_ASCII
}

/** One-time-password detection. Code plus context word within the same message. */
object Otp {
    // "is your Amazon code" and the WebOTP line "@amazon.in #629104" (the format Android 17 guards) count as context too.
    private val context = Regex(
        "(otp|one[- ]time|verification code|passcode|security code|login code|code is|code:|is your code|is your [\\p{L} ]{1,30}code|@[a-z0-9.-]+\\.[a-z]{2,}\\s+#[0-9]{4,8})",
        RegexOption.IGNORE_CASE,
    )
    private val code = Regex("(?<![0-9])([0-9]{4,8})(?![0-9])")
    private val notCodes = Regex("(rs\\.?|inr|₹)\\s?[0-9]", RegexOption.IGNORE_CASE)

    fun find(body: String): String? {
        if (!context.containsMatchIn(body)) return null
        // prefer a 6-digit code, then 4, then anything in range; skip numbers that follow a currency mark
        val candidates = code.findAll(body)
            .filter { m -> val start = m.range.first; start < 3 || !notCodes.containsMatchIn(body.substring(maxOf(0, start - 4), start + 1)) }
            .map { it.groupValues[1] }
            .toList()
        return candidates.firstOrNull { it.length == 6 } ?: candidates.firstOrNull { it.length == 4 } ?: candidates.firstOrNull()
    }
}
