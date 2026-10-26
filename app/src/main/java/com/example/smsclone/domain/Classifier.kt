package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.db.SenderRule
import com.example.smsclone.data.sms.SenderNormalizer

/**
 * Rules-based category decision. Precedence: user rule > TRAI header suffix > phone number
 * > keyword rules on alphanumeric headers > transactions by default for headers.
 * Returns the category and why, so Settings can explain it and replica-diff can measure it.
 */
object Classifier {

    data class Decision(val category: String, val source: String)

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

    fun classify(sender: SenderNormalizer.Sender, address: String, body: String, rules: List<SenderRule>): Decision {
        val lower = body.lowercase()
        val addr = address.uppercase()

        rules.filter { it.createdBy == "user" }.firstOrNull { it.matches(sender, addr, lower) }?.let {
            return Decision(it.category, CategorySource.USER)
        }

        when (sender.headerSuffix) {
            'P' -> return Decision(Category.PROMOTIONS, CategorySource.HEADER)
            'S', 'T', 'G' -> return Decision(Category.TRANSACTIONS, CategorySource.HEADER)
        }

        if (sender.isPhone) return Decision(Category.PERSONAL, CategorySource.DEFAULT)

        rules.filter { it.createdBy == "builtin" }.firstOrNull { it.matches(sender, addr, lower) }?.let {
            if (it.category == Category.PROMOTIONS && looksTransactional(body)) {
                return Decision(Category.TRANSACTIONS, CategorySource.KEYWORD)
            }
            return Decision(it.category, CategorySource.KEYWORD)
        }

        val promoHits = promoKeywords.count { lower.contains(it) }
        return if (promoHits >= 1 && !looksTransactional(body)) {
            Decision(Category.PROMOTIONS, CategorySource.KEYWORD)
        } else {
            Decision(Category.TRANSACTIONS, CategorySource.DEFAULT)
        }
    }

    fun looksTransactional(body: String): Boolean =
        transactionalSignals.containsMatchIn(body) && (amount.containsMatchIn(body) || Otp.find(body) != null)

    private fun SenderRule.matches(sender: SenderNormalizer.Sender, addr: String, lowerBody: String): Boolean =
        when (matchType) {
            "family" -> pattern.equals(sender.family, ignoreCase = true)
            "exact" -> pattern.equals(addr, ignoreCase = true)
            "prefix" -> addr.startsWith(pattern.uppercase())
            "contains" -> addr.contains(pattern.uppercase())
            "keyword" -> lowerBody.contains(pattern.lowercase())
            else -> false
        }
}

/** One-time-password detection. Code plus context word within the same message. */
object Otp {
    private val context = Regex("(otp|one[- ]time|verification code|passcode|security code|login code|code is|code:|is your code)", RegexOption.IGNORE_CASE)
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
