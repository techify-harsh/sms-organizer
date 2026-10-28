package com.example.smsclone.domain.finance

import com.example.smsclone.data.db.FinanceEvent
import com.example.smsclone.data.db.FinanceKind
import com.example.smsclone.domain.finance.FinanceRulesTest.Companion.SMS_DATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The original's Finance bugs (finance-recon.md section 7), each as a case over real-shaped, masked SMS. */
class FinanceLedgerTest {
    private val parser = FinanceRulesTest.parser
    private val min = 60 * 1000L
    private var nextId = 1L

    private fun sms(family: String, body: String, at: Long = SMS_DATE): FinanceEvent =
        parser.parse(nextId++, family, body, at).event ?: error("not read: $body")

    private fun book(vararg e: FinanceEvent) = FinanceLedger.build(e.toList()) { parser.rules.issuer(it)?.name ?: it }

    private val iciciSpend = "INR 999.00 spent using ICICI Bank Card XX4321 on 19-Oct-26 on IND*Amazon. Avl Limit: INR 99,000.00. If not you, call 1800 2662/SMS BLOCK 4321 to 9999999999."
    private val iciciSi = "We have successfully processed payment of INR 999.00 to Merchant Amazon, as per Standing Instruction X9XXXXXXXX on 19/10/2026 for ICICI Bank Credit Card 4321. To manage your Standing Instructions, visit the bank website"

    @Test fun standingInstructionIsNotASecondSpendNorABillPayment() {
        val card = book(sms("ICICIT", iciciSpend), sms("ICICIT", iciciSi, SMS_DATE + 5 * min)).cards.single()
        assertEquals("one debit, not a debit and a fake 'Bill paid' credit", 1, card.rows.size)
        assertEquals("debit", card.rows.single().direction)
        assertTrue(card.rows.none { it.kind == FinanceKind.BILL_PAYMENT })
    }

    @Test fun aStandingInstructionWithNoSpendSmsStillCounts() {
        val card = book(sms("ICICIT", iciciSi)).cards.single()
        assertEquals(1, card.rows.size)
        assertEquals("debit", card.rows.single().direction)
    }

    @Test fun autopaySuccessMergesWithTheSpendWithoutOtp() {
        val spend = sms("HDFCBK", "Alert!Rs.649 spent without OTP/PIN.On HDFC Bank CREDIT Card xx4321 At NETFLIX On 2026-10-05:03:10:44.Not you? Call 99999999")
        val auto = sms("HDFCBK", "AutoPay (E-mandate) Success! For NETFLIX Txn Amt:INR649.00 Dt:05/10/2026 Via:HDFC Bank CC 4321 SI Hub ID: X9XXXXXXXX TnC")
        assertEquals(1, book(spend, auto).cards.single().rows.size)
    }

    @Test fun iobPayeeConfirmationMergesWithTheAccountDebit() {
        val debit = sms("IOBCHN", "Rs.2500.00 Debited to SB-xxx7777 AcBal:50000.00 CLRBal: 40000.00 [UPI/999999999999 ] SOME BRANCH on 28-10-2026 11:00:00.IOB.")
        val payee = sms("IOBCHN", "Your a/c XXXXXXXXXX7777 debited for payee CRED for Rs. 2500.00 on 28-10-2026, ref 999999999999.If not you, report to your bank immediately-IOB.", SMS_DATE + min)
        val acct = book(debit, payee).accounts.single()
        assertEquals(1, acct.rows.size)
        assertEquals(5000000L, acct.balance!!.balancePaise)
    }

    @Test fun cardBillPaymentIsItsOwnKindAndMarksTheStatementPaid() {
        val st = sms("ICICIT", "ICICI Bank Credit Card XX4321 Statement is sent to someone@example.com. Total of Rs 5,000.00 or minimum of Rs 250.00 is due by 05-NOV-26.")
        val pay = sms("ICICIT", "Dear Customer, Payment of INR 5,000.00 has been received towards your ICICI Bank Credit Card XX4321 on 30-OCT-26 through NEFT. Thank you.", SMS_DATE + 2 * 24 * 60 * min)
        val card = book(st, pay).cards.single()
        assertEquals(FinanceKind.BILL_PAYMENT, card.rows.single().kind)
        assertEquals("credit", card.rows.single().direction)
        assertTrue(card.statementPaid)
        assertEquals("the statement is a banner, not a row", 1, card.rows.size)
    }

    @Test fun exactDuplicatesDrop() {
        val body = "Your account XX6655 is debited with INR 450.00 on 14-10-2026. Info:POS/SHOP.The Curr bal is 1,000.00. SBM BANK (INDIA)."
        val a = book(sms("SBMIND", body), sms("SBMIND", body, SMS_DATE + 10 * min)).accounts.single()
        assertEquals(1, a.rows.size)
    }

    @Test fun twoRealSpendsOfTheSameAmountStay() {
        val a = sms("HDFCBK", "Rs.250 spent on HDFC Bank Card x4321 at UBER on 2026-10-28:09:00:00.Not U? To Block & Reissue Call 99999999")
        val b = sms("HDFCBK", "Rs.250 spent on HDFC Bank Card x4321 at UBER on 2026-10-28:18:00:00.Not U? To Block & Reissue Call 99999999", SMS_DATE + 9 * 60 * min)
        assertEquals(2, book(a, b).cards.single().rows.size)
    }

    @Test fun latestBalanceIsByWhenTheMoneyMovedNotWhenTheSmsLanded() {
        val newer = sms("HDFCBK", "Money Received - INR 100.00 in your HDFC Bank A/c XX7310 on 28-10-26 by A/c linked to mobile no XX1111 (IMPS Ref No. 1) Avl bal: INR 2,000.00")
        // An older alert delivered late must not overwrite the newer balance.
        val late = sms("HDFCBK", "Money Received - INR 100.00 in your HDFC Bank A/c XX7310 on 26-10-26 by A/c linked to mobile no XX1111 (IMPS Ref No. 2) Avl bal: INR 1,900.00", SMS_DATE + 30 * min)
        assertEquals(200000L, book(newer, late).accounts.single().balance!!.balancePaise)
    }

    @Test fun shortCardDigitsJoinTheOneCardTheyFit() {
        val full = sms("HDFCBK", "Rs.250 spent on HDFC Bank Card x4321 at UBER on 2026-10-28:09:00:00.Not U? Call 99999999")
        val short = sms("HDFCBK", "Rs 99.00 spent from HDFC Bank Credit Card no ****21 on 28-10-26 to VPA shop@ybl (UPI Ref No. 1). Not you? Call on 99999999999 to report")
        val b = book(full, short)
        assertEquals(1, b.cards.size)
        assertEquals("HDFC XX4321", b.cards.single().title)
        assertEquals(2, b.cards.single().rows.size)
    }

    @Test fun aPaymentNamingNoCardJoinsTheBanksOnlyCard() {
        val spend = sms("SBICRD", "Rs.1,000.00 spent on your SBI Credit Card ending 5555 at FUEL on 19/10/26. Trxn. not done by you? Report at https://sbicard.com/Dispute")
        val pay = sms("SBICRD", "We have received payment of Rs.1,000.00 via BBPS & the same has been credited to your SBI Credit Card. Your available limit is Rs.50,000.00.")
        val card = book(spend, pay).cards.single()
        assertEquals(2, card.rows.size)
        assertEquals(5000000L, card.balance!!.balancePaise)
    }

    @Test fun unparsedMoneyIsKeptUnderTheBank() {
        val e = parser.parse(nextId++, "KOTAKB", "Transaction of Rs 2,000 processed for your request 99", SMS_DATE).event!!
        val b = book(e)
        assertTrue(b.accounts.isEmpty())
        val other = b.other.single()
        assertEquals("Kotak", other.title)
        assertEquals(1, other.rows.size)
    }

    @Test fun cardRowCarriesLimitAndDue() {
        val st = sms("YESBNK", "YES BANK Credit Card XX5521 OCT-2026 statement: Total due INR 7,777.70 Min due INR 390.00 Due by 06-NOV-26. Pay full outstanding")
        val spend = sms("YESBNK", "INR 100.00 spent on YES BANK Card X5521 @UPI_SHOP 28-10-2026 08:45:10 pm. Avl Lmt INR 90,000.00. SMS BLKCC 5521 to 9999999999 if not you")
        val card = book(st, spend).cards.single()
        assertEquals("limit", card.balance!!.balanceKind)
        assertNotNull(card.statement!!.dueDate)
        assertFalse(card.statementPaid)
    }
}
