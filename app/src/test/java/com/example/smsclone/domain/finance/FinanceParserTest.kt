package com.example.smsclone.domain.finance

import com.example.smsclone.domain.finance.FinanceParser.Layer
import com.example.smsclone.domain.finance.FinanceRulesTest.Companion.SMS_DATE
import com.example.smsclone.domain.finance.FinanceRulesTest.Companion.day
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The layers around the named rules: noise, the generic reading, "unparsed money", and the guards on amounts and merchants. */
class FinanceParserTest {
    private val parser = FinanceRulesTest.parser
    private fun parse(family: String, body: String) = parser.parse(7, family, body, SMS_DATE)

    @Test fun nonMoneySendersAreIgnored() {
        assertEquals(Layer.NONE, parse("AMAZON", "Rs 999 debited from your a/c XX9999").layer)
        assertEquals(Layer.NONE, parse("+919800000041", "sent you Rs 500, a/c 1234").layer)
    }

    @Test fun noiseIsNotMoney() {
        listOf(
            "999999 is your OTP for txn of INR 9,999.00 at SOME SHOP on card ending 9999",
            "Rs.9999 will be debited from your a/c XX9999 on 05-11-2026 towards SIP",
            "A Fund has requested money on Paytm. On approving, Rs.999 will be debited from your account.",
            "Dear customer, the statement of your account XX9999 is available. Rs 0 charges.",
            "999 reward points credited to your card ending 9999 for Rs 9999 spent",
            "Your FASTag has low balance of Rs 99. Recharge now.",
            "UPI mandate of Rs 999 registered successfully on a/c XX9999",
            "Pre-approved personal loan of Rs 9,99,999 credited instantly to your a/c XX9999. Apply now",
        ).forEach { assertEquals(it, Layer.NOISE, parse("KOTAKB", it).layer) }
    }

    @Test fun genericReadsAnUnknownBankWording() {
        val out = parse("KOTAKB", "Rs.1,250.50 debited from Kotak a/c XX4321 on 27-10-26 to someone@upi. Avl Bal Rs 9,876.00")
        assertEquals(Layer.GENERIC, out.layer)
        val e = out.event!!
        assertEquals("debit", e.direction)
        assertEquals(125050L, e.amountPaise)
        assertEquals("KOTAK|account|4321", e.accountKey)
        assertEquals(987600L, e.balancePaise)
        assertEquals("available", e.balanceKind)
    }

    @Test fun genericOnACardCallsTheBalanceALimit() {
        val e = parse("SOMEBK", "INR 500 spent on credit card ending 1111 at SHOP. Available balance INR 49,500")!!.event!!
        assertEquals("SOMEBK|card|1111", e.accountKey)
        assertEquals("limit", e.balanceKind)
    }

    @Test fun anUnknownMoneySmsIsKeptAsUnparsed() {
        val out = parse("KOTAKB", "Your payment of Rs 2,000 towards the loan EMI was processed")
        assertEquals(Layer.NOISE, out.layer) // "loan" reads as an offer
        val kept = parse("KOTAKB", "Transaction of Rs 2,000 processed for your request 99")
        assertEquals(Layer.UNPARSED, kept.layer)
        assertEquals("unparsed", kept.event!!.kind)
        assertEquals(200000L, kept.event!!.amountPaise)
        assertNull(kept.event!!.accountKey)
    }

    @Test fun aShopWalletOnlyReadsItsNamedRules() {
        // Swiggy is in the issuer table for Swiggy Money, but its promos quote amounts too.
        assertEquals(Layer.NONE, parse("SWIGGY", "Get Rs 100 credited on your next order! Use code TRY").layer.takeIf { it != Layer.NOISE } ?: Layer.NONE)
        assertEquals(Layer.RULE, parse("SWIGGY", "Rs. 99.00 debited from your Swiggy Money.").layer)
    }

    @Test fun anAmountNeedsACurrencyMarker() {
        // A toll-free number is not an amount (a review of the original, 2024).
        assertEquals(Layer.NONE, parse("KOTAKB", "Your card 1234 transaction is pending. Call 18002586161").layer)
    }

    @Test fun merchantIsNeverAPhoneNumberOrACallLine() {
        assertNull(FinanceParser.cleanMerchant("18002586161"))
        assertNull(FinanceParser.cleanMerchant("call 1800 258 6161"))
        assertNull(FinanceParser.cleanMerchant("999999"))
        assertEquals("AMAZON PAY IN E", FinanceParser.cleanMerchant(" AMAZON PAY IN E. "))
        // The ICICI SMS behind the original's phone-number merchant: the rule stops at "Avl Limit", far from "To dispute, call".
        val e = parse("ICICIT", "INR 9,999.00 spent on ICICI Bank Card XX9999 on 09-Oct-26 at AMAZON PAY IN E. Avl Lmt: INR 9,99,999.99. To dispute,call 18002662/SMS BLOCK 9999 to 9999999999")!!.event!!
        assertEquals("AMAZON PAY IN E", e.merchant)
    }

    @Test fun sbmQuestionMarkRupeeAndNegativeBalances() {
        assertEquals(1234567L, FinanceParser.paise("12,345.67"))
        assertEquals(-50000L, FinanceParser.paise("-500"))
        val e = parse("SBMIND", "You have paid Rs.999.00 at SHOP on 14-10-2026 your SBM Niyo Global credit card 9999XXXXXXXX1234. Available limit ?5000.50. Report")!!.event!!
        assertEquals(500050L, e.balancePaise)
        assertEquals("1234", e.last4)
    }

    @Test fun dates() {
        assertEquals("2026-10-27", day(FinanceDates.parse("27-10-26:14:30:05", SMS_DATE)!!.epochMs))
        assertEquals("2026-05-10", day(FinanceDates.parse("10-May-26", SMS_DATE)!!.epochMs))
        assertEquals("2025-09-10", day(FinanceDates.parse("10 SEP 25", SMS_DATE)!!.epochMs))
        assertEquals("2026-10-27", day(FinanceDates.parse("27/OCT/2026", SMS_DATE)!!.epochMs))
        assertEquals("2026-09-05", day(FinanceDates.parse("5 September, 2026", SMS_DATE)!!.epochMs))
        assertEquals("2026-10-27", day(FinanceDates.parse("2026-10-27:09:00:00", SMS_DATE)!!.epochMs))
        // No year: the nearest one before the SMS, so a "28-12" read on 2 Jan is last December.
        assertEquals("2026-12-28", day(FinanceDates.parse("28-12", SMS_DATE + 66L * 24 * 3600 * 1000)!!.epochMs))
        assertEquals(true, FinanceDates.parse("27-10-26 02:30 PM", SMS_DATE)!!.hasTime)
        // A garbled date never wins over the SMS date.
        assertEquals(SMS_DATE, FinanceDates.eventDate("31-12-99", SMS_DATE))
    }
}
