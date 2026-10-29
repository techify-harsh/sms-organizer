package com.example.smsclone.data.sms

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.SenderRule

/**
 * The 0.2 chat key, one chat per header ("VM-HDFCBK", "AD-HDFCBK-S" and "HDFCBK-S" all "HDFCBK"). Kept only to carry
 * 0.2 data across: the Room v7 -> v8 migration and version-1 backups.
 */
object LegacyFamily {
    private val traiHeader = Regex("^([A-Z]{2})-([A-Z0-9]{3,11})(?:-([PSTG]))?$", RegexOption.IGNORE_CASE)
    private val suffixOnly = Regex("^([A-Z0-9]{3,11})-([PSTG])$", RegexOption.IGNORE_CASE)
    private val phoneChars = Regex("^[+]?[0-9 ()\\-]{5,20}$")
    private val headerShape = Regex("^([A-Z]{3,6}|[0-9]{3,8})$")

    fun of(raw: String): String {
        val address = raw.trim()
        if (',' in address) return SenderNormalizer.groupFamily(address.split(','))
        traiHeader.matchEntire(address)?.let { return it.groupValues[2].uppercase() }
        suffixOnly.matchEntire(address)?.let { return it.groupValues[1].uppercase() }
        if (phoneChars.matches(address)) return SenderNormalizer.e164(address)
        return address.uppercase()
    }

    /**
     * A 0.2 "move this sender" rule on a header family becomes a "header" rule (registered IDs with that header,
     * whatever their operator prefix, as before) plus a "family" rule for each chat of it that has no operator code,
     * unless the move was to Transactions, which those may not enter. [newKeys]: the chat keys the family split into.
     * Rules on numbers, groups and keywords are unchanged.
     */
    fun upgradeRule(rule: SenderRule, newKeys: Collection<String>): List<SenderRule> {
        if (rule.matchType != "family" || rule.createdBy != "user") return listOf(rule)
        val p = rule.pattern
        if (p.startsWith("+") || p.all { it.isDigit() } || SenderNormalizer.isGroup(p)) return listOf(rule)
        val out = mutableListOf<SenderRule>()
        if (headerShape.matches(p)) out += rule.copy(id = 0, matchType = "header")
        for (key in newKeys.distinct()) {
            val s = SenderNormalizer.normalize(key)
            if (s.registered || s.isPhone || (rule.category == Category.FINANCE)) continue
            out += rule.copy(id = 0, pattern = key, matchType = "family")
        }
        return out
    }
}
