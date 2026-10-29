package com.example.smsclone.domain.finance

import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * How much of a real inbox the rules read. Runs only when FINANCE_SMS_DUMP points at a local dump (one JSON object per
 * line: address, date, body), so no SMS ever lives in the repo:
 *
 *   adb shell content query --uri content://sms/inbox --projection _id:address:date:body > raw.txt  (then to JSON lines)
 *   FINANCE_SMS_DUMP=/path/inbox.jsonl ./gradlew :app:testDebugUnitTest --tests '*FinanceCoverageTest*' -i
 *
 * Prints, per money sender: rule (layer 1), generic (layer 2), unparsed (layer 3), noise and none. A bank whose rule
 * share drops between runs changed its wording. With FINANCE_COVERAGE_OUT set, also writes the layer 2 and 3 messages
 * (digits masked) there, grouped by sender, to write the next rules from.
 */
class FinanceCoverageTest {

    @Test fun coverage() {
        val path = System.getenv("FINANCE_SMS_DUMP")
        assumeTrue("FINANCE_SMS_DUMP not set", !path.isNullOrBlank() && File(path).exists())
        val parser = FinanceRulesTest.parser
        val counts = sortedMapOf<String, IntArray>()
        val samples = sortedMapOf<String, MutableList<String>>()
        val byRule = sortedMapOf<String, MutableList<String>>()
        val events = mutableListOf<com.example.smsclone.data.db.FinanceEvent>()
        File(path!!).forEachLine { line ->
            if (line.isBlank()) return@forEachLine
            val o = JSONObject(line)
            // What the app reads it under: the header of a registered ID, or nothing (0.3).
            val family = Finance.headerFor(o.getString("address"), o.getLong("date")) ?: return@forEachLine
            val out = parser.parse(o.optLong("id"), family, o.getString("body"), o.getLong("date"))
            if (!parser.isMoneySender(family)) return@forEachLine
            out.event?.let { events += it }
            val c = counts.getOrPut(family) { IntArray(5) }
            c[out.layer.ordinal]++
            if (out.layer == FinanceParser.Layer.RULE) {
                val e = out.event!!
                byRule.getOrPut(out.ruleId!!) { mutableListOf() } +=
                    "${e.direction} ${e.amountPaise} ${e.accountKey} m=${e.merchant} bal=${e.balancePaise}/${e.balanceKind} os=${e.outstandingPaise} " +
                    "due=${e.totalDuePaise}/${e.minDuePaise}/${e.dueDate?.let(FinanceRulesTest::day)} on=${FinanceRulesTest.day(e.eventDate)}\t${mask(o.getString("body"))}"
            }
            if (out.layer == FinanceParser.Layer.GENERIC || out.layer == FinanceParser.Layer.UNPARSED) {
                samples.getOrPut(family) { mutableListOf() } += "${out.layer}\t${mask(o.getString("body"))}"
            }
        }
        val header = "%-8s %6s %6s %6s %6s %6s %6s".format("sender", "total", "rule", "gener", "unpars", "noise", "none")
        println(header)
        val total = IntArray(5)
        for ((family, c) in counts) {
            if (c.sum() == 0) continue
            println("%-8s %6d %6d %6d %6d %6d %6d".format(family, c.sum(), c[0], c[2], c[3], c[1], c[4]))
            c.forEachIndexed { i, n -> total[i] += n }
        }
        println("%-8s %6d %6d %6d %6d %6d %6d".format("ALL", total.sum(), total[0], total[2], total[3], total[1], total[4]))
        // What the Finance tab would show for this inbox (last digits masked).
        val keyed = FinanceLedger.resolveAccounts(events)
        val hidden = FinanceLedger.hiddenRows(events, keyed)
        val book = FinanceLedger.build(events) { parser.rules.issuer(it)?.name ?: it }
        println("ledger: ${book.accounts.size} accounts, ${book.cards.size} cards, ${book.wallets.size} wallets, ${book.other.size} banks with unmatched SMS; " +
            "${hidden.size} rows hidden as repeats (${events.count { it.confirmation && it.smsId in hidden }} confirmations, " +
            "${events.count { !it.confirmation && it.smsId in hidden }} duplicates)")
        for (a in book.all) {
            val title = a.title.replace(Regex("\\d"), "•")
            println("  %-10s %-22s rows %4d  balance %-9s as of %s%s".format(a.kind, title, a.rows.size, a.balance?.balanceKind ?: "-",
                FinanceRulesTest.day(a.asOf), if (a.statement != null) "  statement due ${a.statement.dueDate?.let(FinanceRulesTest::day)}" else ""))
        }
        System.getenv("FINANCE_COVERAGE_OUT")?.takeIf { it.isNotBlank() }?.let { out ->
            File(out).printWriter().use { w -> samples.forEach { (f, list) -> list.sorted().forEach { w.println("$f\t$it") } } }
            File("$out.rules").printWriter().use { w ->
                byRule.forEach { (id, list) -> w.println("== $id ${list.size}"); list.shuffled(java.util.Random(7)).take(6).forEach { w.println("  $it") } }
            }
        }
    }

    private fun mask(s: String) = s.replace(Regex("\\d"), "9").replace(Regex("\\s+"), " ")
}
