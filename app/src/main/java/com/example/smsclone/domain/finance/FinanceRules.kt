package com.example.smsclone.domain.finance

import org.json.JSONArray
import org.json.JSONObject

/**
 * The bank SMS rules, loaded from `assets/finance/rules.json`. Rules are data so a new bank wording is one added rule
 * plus its example SMS, which FinanceRulesTest runs. Bump [version] whenever the file changes: the app re-parses every
 * bank SMS once per version, so old messages get the better reading too.
 *
 * Patterns are Java regexes, matched case-insensitively anywhere in the body (whitespace collapsed to single spaces),
 * with named groups: amount, last4, merchant, date, bal, os, total, min, due, dir. Macros keep them readable:
 * {CUR} a currency marker, {NUM} a number, {AMT} a marked amount into `amount`, {X} a run of mask characters,
 * {DATE} one of the date shapes banks use.
 */
class FinanceRules(
    val version: Int,
    val issuers: List<Issuer>,
    val rules: List<Rule>,
    val noise: List<Noise>,
    val balanceLabels: List<BalanceLabel>,
    val accountHints: List<AccountHint>,
    val debitWords: Regex,
    val creditWords: Regex,
    val moneyWords: Regex,
) {
    /** [generic] false: only named rules read this sender (a shop's wallet, whose promos also quote amounts). */
    data class Issuer(val id: String, val name: String, val senders: Set<String>, val generic: Boolean = true)

    data class Rule(
        val id: String,
        val version: Int,
        val issuer: String,
        val senders: Set<String>,
        val kind: String,
        val direction: String?,
        val account: String?,
        val label: String?,
        val balanceKind: String?,
        val merchant: String?,
        val confirmation: Boolean,
        val regex: Regex,
        val examples: List<Example>,
    )

    data class Example(val sms: String, val expect: Map<String, String>)
    data class Noise(val id: String, val regex: Regex, val examples: List<String>)
    data class BalanceLabel(val kind: String, val regex: Regex)
    data class AccountHint(val account: String, val regex: Regex)

    private val issuerBySender: Map<String, Issuer> = issuers.flatMap { i -> i.senders.map { it to i } }.toMap()
    private val issuerById: Map<String, Issuer> = issuers.associateBy { it.id }
    private val rulesBySender: Map<String, List<Rule>> =
        rules.flatMap { r -> r.senders.map { it to r } }.groupBy({ it.first }, { it.second })

    fun issuerFor(family: String): Issuer? = issuerBySender[family.uppercase()]
    fun issuer(id: String): Issuer? = issuerById[id]
    fun rulesFor(family: String): List<Rule> = rulesBySender[family.uppercase()].orEmpty()

    companion object {
        const val ASSET = "finance/rules.json"

        private val macros = linkedMapOf(
            "{AMT}" to "{CUR}(?<amount>{NUM})",
            // SBM writes "?" where the ₹ should be; only straight before a digit, so "Not you? 1800..." is no amount.
            "{CUR}" to "(?:(?:Rs\\.?|INR|₹)\\s*|\\?(?=\\d))",
            "{NUM}" to "-?[0-9][0-9,]*(?:\\.[0-9]+)?",
            "{X}" to "[Xx*•]*",
            "{DATE}" to "(?:\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[-/ ](?:\\d{1,2}|[A-Za-z]{3,9})(?:[-/ ,]+\\d{2,4})?)(?:[: ]\\d{1,2}:\\d{2}(?::\\d{2})?(?: ?[AaPp][Mm])?)?",
        )

        fun expand(pattern: String): String {
            var p = pattern
            for ((k, v) in macros) p = p.replace(k, v)
            return p
        }

        private fun regex(pattern: String) = Regex(expand(pattern), RegexOption.IGNORE_CASE)

        fun parse(json: String): FinanceRules {
            val root = JSONObject(json)
            val issuers = root.getJSONArray("issuers").objects().map {
                Issuer(it.getString("id"), it.getString("name"), it.getJSONArray("senders").strings().map(String::uppercase).toSet(), it.optBoolean("generic", true))
            }
            val byId = issuers.associateBy { it.id }
            val rules = root.getJSONArray("rules").objects().map { r ->
                val issuer = r.getString("issuer")
                val senders = r.optJSONArray("senders")?.strings()?.map(String::uppercase)?.toSet()
                    ?: byId[issuer]?.senders ?: error("rule ${r.getString("id")}: unknown issuer $issuer")
                Rule(
                    id = r.getString("id"),
                    version = r.optInt("version", 1),
                    issuer = issuer,
                    senders = senders,
                    kind = r.getString("kind"),
                    direction = r.optStringOrNull("direction"),
                    account = r.optStringOrNull("account"),
                    label = r.optStringOrNull("label"),
                    balanceKind = r.optStringOrNull("balanceKind"),
                    merchant = r.optStringOrNull("merchant"),
                    confirmation = r.optBoolean("confirmation", false),
                    regex = regex(r.getString("pattern")),
                    examples = r.optJSONArray("examples")?.objects()?.map { e ->
                        val expect = e.optJSONObject("expect")
                        Example(e.getString("sms"), expect?.keys()?.asSequence()?.associateWith { expect.get(it).toString() }.orEmpty())
                    }.orEmpty(),
                )
            }
            val generic = root.getJSONObject("generic")
            return FinanceRules(
                version = root.getInt("version"),
                issuers = issuers,
                rules = rules,
                noise = root.getJSONArray("noise").objects().map { n ->
                    Noise(n.getString("id"), regex(n.getString("pattern")), n.optJSONArray("examples")?.strings().orEmpty())
                },
                balanceLabels = generic.getJSONArray("balanceLabels").objects().map { BalanceLabel(it.getString("kind"), regex(it.getString("pattern"))) },
                accountHints = generic.getJSONArray("accountHints").objects().map { AccountHint(it.getString("account"), regex(it.getString("pattern"))) },
                debitWords = regex(generic.getString("debitWords")),
                creditWords = regex(generic.getString("creditWords")),
                moneyWords = regex(generic.getString("moneyWords")),
            )
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
        private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
        private fun JSONObject.optStringOrNull(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
    }
}
