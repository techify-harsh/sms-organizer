package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.SenderRule
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.data.sms.SenderNormalizer.Kind
import com.example.smsclone.domain.SenderTrust.Level
import com.example.smsclone.domain.SenderTrust.Reason
import com.example.smsclone.domain.finance.Finance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The masked fraud sample set (research §5 item 9 and §6.4). Every fake must stay out of Transactions, out of Finance,
 * out of a real bank's chat, and get the colour §6.3d gives it. Real bank messages must stay clean. Digits are masked.
 */
class SenderFraudTest {

    private val now = MoneySenders.SUFFIX_CUTOFF + 365L * 86_400_000L

    data class Case(val address: String, val body: String, val level: Level, val reason: Reason? = null, val imitates: String? = null)

    private val fakes = listOf(
        // L1: a listed header in the wrong form
        Case("HDFCBK", "Dear customer, your KYC is pending. Update at hdfc-kyc.example", Level.RED, Reason.IMITATES, "HDFCBK"),
        Case("HDFCBK-S", "Rs 9,999 debited from A/c XX9999", Level.RED, Reason.IMITATES, "HDFCBK"),
        Case("hdfcbk", "Your account will be blocked today", Level.RED, Reason.IMITATES, "HDFCBK"),
        Case("HDFCВK", "Your account will be blocked today", Level.RED, Reason.IMITATES, "HDFCBK"), // Cyrillic В
        Case("HDFC​BK", "Your account will be blocked today", Level.RED, Reason.IMITATES, "HDFCBK"), // zero-width space
        Case("ＨＤＦＣＢＫ", "Your account will be blocked today", Level.RED, Reason.IMITATES, "HDFCBK"), // full-width
        Case("jm-hdfcbk-s", "Rs 9,999 debited from A/c XX9999", Level.RED, Reason.IMITATES, "HDFCBK"),
        Case("KOTAKB", "Rs 9,999 credited", Level.RED, Reason.IMITATES, "KOTAKB"), // a known bank, not on the list
        // L2: digit or letter swaps
        Case("SB1INB", "Your YONO account is blocked", Level.RED, Reason.IMITATES, "SBIINB"),
        Case("HDFC8K", "Your account is blocked", Level.RED, Reason.IMITATES, "HDFCBK"),
        Case("AX-SB1INB-S", "Your YONO account is blocked", Level.RED, Reason.IMITATES, "SBIINB"),
        Case("JM-AXLSBK-S", "Your account is blocked", Level.AMBER, Reason.LOOKS_LIKE, "AXISBK"),
        // L3: brand plus a bank word
        Case("AX-ICICIBNK", "Your ICICI account is suspended. Verify now", Level.RED, Reason.IMITATES),
        // Research cites "VK-SBIBNK" as a fake, but SBI's own 2022 PDF lists SBIBNK: registered with -S it is clean, without a suffix after May 2025 amber.
        Case("VK-SBIBNK-S", "PAN not updated, account blocked", Level.NONE),
        Case("VK-SBIBNK", "PAN not updated, account blocked", Level.AMBER, Reason.UNUSUAL_SUFFIX),
        Case("HDFCBANK", "Your HDFC netbanking is blocked", Level.RED, Reason.IMITATES),
        Case("VM-HDFC-BANK", "Your account is blocked", Level.RED, Reason.IMITATES),
        Case("AX-AXISKYC", "Update KYC", Level.RED, Reason.IMITATES),
        Case("JM-HDFCIN-S", "Statement ready", Level.AMBER, Reason.LOOKS_LIKE),
        // unprefixed without a look-alike: grey alone, red with an OTP, bank wording or a link
        Case("ALERTS", "Your parcel is waiting", Level.GREY, Reason.NO_OPERATOR_CODE),
        Case("ALERTS", "Your OTP is 999999. Do not share", Level.RED, Reason.OTP),
        Case("ALERTS", "Your PAN card is blocked, update via ICICI", Level.RED, Reason.BANK_WORDING),
        Case("ALERTS", "Electricity will be cut tonight. Pay at bit.ly/xyz", Level.RED, Reason.LINK),
        Case("TX-ECHALN", "Your vehicle e-challan is pending", Level.NONE), // a registered ID that is not a bank: no flag
        Case("ECHALAN", "Pay your e-challan at echallan-pay.example/app.apk", Level.RED, Reason.LINK),
        // phone numbers posing as banks
        Case("+919999999999", "HDFC Bank: Rs 5,000 credited to your a/c by mistake. Please return it", Level.RED, Reason.BANK_WORDING),
        Case("9999999999", "Rs 9,999 credited to your account XX9999 via UPI ref 999999. Sent by mistake, please return", Level.RED, Reason.BANK_WORDING),
        Case("9999999999", "Your SBI KYC has expired, your account will be blocked. Call 9999999999", Level.RED, Reason.BANK_WORDING),
        Case("9999999999", "Your OTP is 999999. Share it with our agent to get your refund", Level.RED, Reason.OTP),
        // international numbers with bank text
        Case("+449999999999", "ICICI Bank: your card is blocked, call now", Level.RED, Reason.BANK_WORDING),
        Case("+929999999999", "Dear customer, Rs 9,999 debited from your a/c XX9999", Level.RED, Reason.BANK_WORDING),
    )

    @Test
    fun everyFakeGetsItsColour() {
        for (c in fakes) {
            val v = SenderTrust.assess(c.address, c.body, now)
            assertEquals("${c.address}: level", c.level, v.level)
            if (c.reason != null) assertEquals("${c.address}: reason", c.reason, v.reason)
            if (c.imitates != null) assertEquals("${c.address}: imitates", c.imitates, v.imitates)
        }
    }

    @Test
    fun noFakeEntersTransactionsOrFinanceOrABanksChat() {
        val realKeys = MoneySenders.entries.flatMap { e -> listOf("JM-${e.header}-S", "VM-${e.header}-T", "AD-${e.header}") }.toSet()
        for (c in fakes) {
            if (c.level == Level.NONE) continue
            val sender = SenderNormalizer.normalize(c.address)
            val d = Classifier.classify(sender, c.address, c.body, emptyList(), now)
            assertNotEquals("${c.address} must not enter Transactions", Category.FINANCE, d.category)
            assertNull("${c.address} must not feed Finance", Finance.headerFor(c.address, now))
            assertFalse("${c.address} must not join a bank's chat", sender.family in realKeys)
        }
    }

    @Test
    fun aUserRuleOnTheRealBankNeverPullsAFakeIntoTransactions() {
        val rules = listOf(
            SenderRule(pattern = "JM-HDFCBK-S", matchType = "family", category = Category.FINANCE, createdBy = "user", createdAt = 1),
            SenderRule(pattern = "HDFCBK", matchType = "header", category = Category.FINANCE, createdBy = "user", createdAt = 1),
            SenderRule(pattern = "HDFC", matchType = "contains", category = Category.FINANCE, createdBy = "user", createdAt = 1),
            SenderRule(pattern = "debited", matchType = "keyword", category = Category.FINANCE, createdBy = "user", createdAt = 1),
        )
        for (c in fakes) {
            val sender = SenderNormalizer.normalize(c.address)
            if (sender.registered) continue
            val d = Classifier.classify(sender, c.address, c.body, rules, now)
            assertNotEquals(c.address, Category.FINANCE, d.category)
        }
    }

    @Test
    fun realBankMessagesStayClean() {
        val real = listOf(
            "JX-ICICIT-S" to "Your ICICI Bank Credit Card XX9999 statement: total due Rs 9,999.99, due by 05-Nov-26",
            "VM-HDFCBK-T" to "999999 is your OTP for txn of Rs 9,999 at AMAZON. Do not share it with anyone",
            "JM-HDFCBK-S" to "Rs 999 spent on HDFC Bank Card XX9999 at SWIGGY on 29-10-26",
            "AX-AXISBK-S" to "INR 999 debited from A/c no. XX9999. Not you? Call 18001035577",
            "AD-RBLBNK-S" to "Your RBL Bank credit card bill is generated",
            "JM-AXISMF-S" to "Your SIP of Rs 999 is processed", // known sister company: L4 would have flagged it
            "JM-ICICIP-S" to "Your policy premium is due",
            "VM-614032" to "Big sale today",
            "54321" to "G-999999 is your Google verification code",
        )
        for ((address, body) in real) {
            assertEquals(address, Level.NONE, SenderTrust.assess(address, body, now).level)
        }
        assertEquals("a saved contact forwarding a bank SMS", Level.NONE,
            SenderTrust.assess("9999999999", "HDFC Bank: Rs 5,000 credited to your a/c", now, isContact = true).level)
        assertEquals("a friend's link", Level.NONE, SenderTrust.assess("9999999999", "see www.example.com", now).level)
    }

    /** From the real-inbox run (29 Oct): banks and big senders write their headers in mixed case. Each is its own chat. */
    @Test
    fun mixedCaseHeadersAreTheRealThing() {
        val before = MoneySenders.SUFFIX_CUTOFF - 86_400_000L
        for (id in listOf("AD-AxisBk", "JD-AxisBk", "VM-hdfcbk")) {
            assertEquals(id, Category.FINANCE, Classifier.classify(SenderNormalizer.normalize(id), id, "Rs 999 debited from A/c XX9999", emptyList(), before).category)
            assertEquals(id, Level.NONE, SenderTrust.assess(id, "Rs 999 debited from A/c XX9999", before).level)
        }
        assertEquals("AXISBK", Finance.headerFor("AD-AxisBk", before))
        assertNotEquals("its own chat", SenderNormalizer.normalize("AD-AXISBK").family, SenderNormalizer.normalize("AD-AxisBk").family)
        for (id in listOf("JK-JioPay", "VM-IndiGo", "AX-iPaytm-S", "AD-ECIsms-S", "JX-IRCTCi")) {
            assertEquals(id, Level.NONE, SenderTrust.assess(id, "Pay Rs 999 to your account at https://example.in/x", now).level)
        }
        assertEquals("HDFC's last suffix-less SMS on Harsh's phone, 7 May 2025, is still normal", Level.NONE,
            SenderTrust.assess("AD-HDFCBK", null, java.time.LocalDate.of(2025, 5, 7).atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()).level)
    }

    /** Harsh (29 Oct): the rules judge only SMS from 1 July 2025 on; older ones get no warning and keep their tab. */
    @Test
    fun smsFromBeforeJuly2025IsNotJudged() {
        val old = MoneySenders.SUFFIX_CUTOFF - 1
        assertEquals(Level.NONE, SenderTrust.assess("HDFCBK-S", "Your KYC is pending, account blocked", old).level)
        assertEquals(Level.NONE, SenderTrust.assess("9999999999", "Your OTP is 999999", old).level)
        assertEquals(Level.RED, SenderTrust.assess("HDFCBK-S", "Your KYC is pending, account blocked", MoneySenders.SUFFIX_CUTOFF).level)
        assertNotEquals("still never Transactions", Category.FINANCE,
            Classifier.classify(SenderNormalizer.normalize("HDFCBK-S"), "HDFCBK-S", "Rs 999 debited", emptyList(), old).category)
        assertNull("nor Finance", Finance.headerFor("HDFCBK-S", old))
    }

    @Test
    fun aListedBankWithAnOddSuffixIsAmber() {
        assertEquals(Reason.UNUSUAL_SUFFIX, SenderTrust.assess("VK-HDFCBK-G", null, now).reason)
        assertEquals(Reason.UNUSUAL_SUFFIX, SenderTrust.assess("JM-HDFCBK", null, now).reason)
        assertEquals(Level.NONE, SenderTrust.assess("JM-HDFCBK", null, MoneySenders.SUFFIX_CUTOFF - 1).level)
        assertEquals("amber senders do not feed Finance", null, Finance.headerFor("JM-HDFCBK", now))
        assertEquals("HDFCBK", Finance.headerFor("JM-HDFCBK", MoneySenders.SUFFIX_CUTOFF - 1))
    }

    @Test
    fun parseTable() {
        fun kind(a: String) = SenderNormalizer.normalize(a).kind
        assertEquals(Kind.REGISTERED, kind("JM-HDFCBK-S"))
        assertEquals(Kind.REGISTERED, kind("VM-614032"))
        assertEquals(Kind.REGISTERED, kind("AD-HDFCBK"))
        assertEquals(Kind.MALFORMED, kind("AX-ICICIBNK"))
        assertEquals(Kind.MALFORMED, kind("VM-HDFC-BANK"))
        assertEquals(Kind.MALFORMED, kind("jm-hdfcbk-s"))
        assertEquals("a digit in a header is rare but real (INT3EE); L2 still makes this one red", Kind.REGISTERED, kind("AX-SB1INB-S"))
        assertEquals("real banks use lower case", Kind.REGISTERED, kind("AD-AxisBk"))
        assertEquals(Kind.REGISTERED, kind("VM-hdfcbk"))
        assertEquals(Kind.REGISTERED, kind("JM-JioPay-S"))
        assertEquals(Kind.UNPREFIXED, kind("HDFCBK"))
        assertEquals(Kind.UNPREFIXED, kind("HDFCBK-S"))
        assertEquals(Kind.NON_ASCII, kind("HDFCВK"))
        assertEquals(Kind.PHONE, kind("+91 99999 99999"))
        assertEquals(Kind.PHONE, kind("‪+91 99999 99999‬"))
        assertEquals(Kind.PHONE, kind("+449999999999"))
        assertEquals(Kind.SHORT_CODE, kind("54321"))
        assertEquals(Kind.SHORT_CODE, kind("1909"))
        assertEquals(Kind.GROUP, kind("+919999999991,+919999999992"))
    }

    @Test
    fun oneChatPerExactId() {
        val keys = listOf("JM-HDFCBK-S", "VM-HDFCBK-T", "AD-HDFCBK", "JM-HDFCBK-P", "HDFCBK", "HDFCBK-S", "hdfcbk", "jm-hdfcbk-s")
            .map { SenderNormalizer.normalize(it).family }
        assertEquals(keys.size, keys.toSet().size)
        assertEquals("JM-HDFCBK-S", SenderNormalizer.normalize(" JM-HDFCBK-S ").family)
        assertEquals("numbers still merge", SenderNormalizer.normalize("09999999999").family, SenderNormalizer.normalize("+91 99999 99999").family)
        assertTrue("a sender cannot pose as a group key", !SenderNormalizer.isGroup(SenderNormalizer.normalize("grp:+919").family))
    }
}
