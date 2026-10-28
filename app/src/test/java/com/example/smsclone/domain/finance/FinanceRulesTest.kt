package com.example.smsclone.domain.finance

import com.example.smsclone.data.db.FinanceEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Runs every example in rules.json through the parser: each must be read by its own rule (an earlier, looser rule
 * stealing it fails here) with the fields it lists. Noise examples must come out as noise. This is the test to run
 * after adding a bank wording.
 */
class FinanceRulesTest {

    @Test fun everyRuleHasAUniqueIdAndAnExample() {
        val ids = rules.rules.map { it.id }
        assertEquals("duplicate rule ids", ids.size, ids.toSet().size)
        rules.rules.forEach { assertTrue("${it.id} has no example SMS", it.examples.isNotEmpty()) }
        rules.noise.forEach { assertTrue("noise ${it.id} has no example", it.examples.isNotEmpty()) }
    }

    @Test fun everyRuleReadsItsOwnExamples() {
        val failures = mutableListOf<String>()
        for (rule in rules.rules) for (ex in rule.examples) {
            val out = parser.parse(1, rule.senders.first(), ex.sms, SMS_DATE)
            if (out.layer != FinanceParser.Layer.RULE || out.ruleId != rule.id) {
                failures += "${rule.id}: read as ${out.layer} ${out.ruleId}: ${ex.sms}"
                continue
            }
            val e = out.event!!
            for ((field, want) in ex.expect) {
                val got = actual(e, field)
                // Money compares by value, so an example may write "999" or "999.00".
                val same = if (field in money) got != null && FinanceParser.paise(got) == FinanceParser.paise(want) else got == want
                if (!same) failures += "${rule.id}.$field: want '$want', got '$got'"
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test fun noiseExamplesAreNoise() {
        val failures = rules.noise.flatMap { n ->
            n.examples.mapNotNull { sms ->
                val out = parser.parse(1, "HDFCBK", sms, SMS_DATE)
                if (out.layer == FinanceParser.Layer.NOISE) null else "${n.id}: read as ${out.layer} ${out.ruleId}: $sms"
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test fun everyRuleNamesAKnownIssuerAndKind() {
        val kinds = setOf("txn", "balance", "bill-payment", "statement", "reversal")
        for (r in rules.rules) {
            assertNotNull("${r.id}: issuer ${r.issuer}", rules.issuer(r.issuer))
            assertTrue("${r.id}: kind ${r.kind}", r.kind in kinds)
            assertTrue("${r.id}: needs an account kind", r.account != null)
            if (r.kind == "txn" || r.kind == "reversal" || r.kind == "bill-payment") {
                assertTrue("${r.id}: a money movement needs a direction or a dir group", r.direction != null || r.regex.pattern.contains("?<dir>"))
            }
        }
    }

    private fun actual(e: FinanceEvent, field: String): String? = when (field) {
        "kind" -> e.kind
        "direction" -> e.direction
        "amount" -> e.amountPaise?.let(::rupees)
        "account" -> e.accountKind
        "last4" -> e.last4
        "label" -> e.label
        "merchant" -> e.merchant
        "balance" -> e.balancePaise?.let(::rupees)
        "balanceKind" -> e.balanceKind
        "outstanding" -> e.outstandingPaise?.let(::rupees)
        "total" -> e.totalDuePaise?.let(::rupees)
        "min" -> e.minDuePaise?.let(::rupees)
        "due" -> e.dueDate?.let(::day)
        "date" -> day(e.eventDate)
        "confirmation" -> e.confirmation.toString()
        else -> "unknown field $field"
    }

    companion object {
        private val money = setOf("amount", "balance", "outstanding", "total", "min")
        val rules: FinanceRules by lazy { FinanceRules.parse(File("src/main/assets/finance/rules.json").readText()) }
        val parser by lazy { FinanceParser(rules) }

        /** 28 Oct 2026, noon in India: the examples are dated around it. */
        val SMS_DATE: Long = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { timeZone = FinanceDates.zone }.parse("2026-10-28 12:00")!!.time

        /** Paise back to rupees: 99999 -> "999.99". */
        fun rupees(paise: Long): String = "%d.%02d".format(paise / 100, paise % 100)

        fun day(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = FinanceDates.zone }.format(ms)
    }
}
