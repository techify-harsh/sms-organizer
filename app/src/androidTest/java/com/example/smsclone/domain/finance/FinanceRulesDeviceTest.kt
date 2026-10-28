package com.example.smsclone.domain.finance

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every rules.json example again, on the phone's own regex engine (ICU), which is not the JVM's: a pattern can pass
 * FinanceRulesTest and still miss on a device.
 */
@RunWith(AndroidJUnit4::class)
class FinanceRulesDeviceTest {
    @Test fun everyRuleReadsItsOwnExamplesOnTheDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rules = FinanceRules.parse(context.assets.open(FinanceRules.ASSET).bufferedReader().use { it.readText() })
        val parser = FinanceParser(rules)
        val failures = mutableListOf<String>()
        for (rule in rules.rules) for (ex in rule.examples) {
            val out = try { parser.parse(1, rule.senders.first(), ex.sms, System.currentTimeMillis()) } catch (e: Exception) { failures += "${rule.id}: threw $e"; continue }
            if (out.layer != FinanceParser.Layer.RULE || out.ruleId != rule.id) failures += "${rule.id}: read as ${out.layer} ${out.ruleId}"
            else if (ex.expect["amount"] != null && out.event?.amountPaise == null) failures += "${rule.id}: no amount"
        }
        for (n in rules.noise) for (sms in n.examples) {
            val out = parser.parse(1, "HDFCBK", sms, System.currentTimeMillis())
            if (out.layer != FinanceParser.Layer.NOISE) failures += "noise ${n.id}: read as ${out.layer} ${out.ruleId}"
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }
}
