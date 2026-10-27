package com.example.smsclone.domain.parse

import com.example.smsclone.data.db.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Real-format fixtures written from memory of how Indian senders phrase bills; none copied from any app.
 * Received on 20 Oct 2026 10:00 IST so missing years resolve deterministically.
 */
class ParsersTest {

    private val ist: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val receivedAt: Long = Calendar.getInstance(ist).apply { clear(); set(2026, Calendar.OCTOBER, 20, 10, 0, 0) }.timeInMillis

    private fun dateOf(ms: Long): String {
        val c = Calendar.getInstance(ist).apply { timeInMillis = ms }
        return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    private fun run(family: String, body: String): Extracted? = ParserRegistry.run(body, family, receivedAt)

    data class Case(val family: String, val body: String, val amountPaise: Long, val due: String, val vendor: String, val parser: String)

    private val telecom = listOf(
        Case("AIRTEL", "Your Airtel postpaid bill of Rs 999 for mobile number 98XXXXXX10 is due on 02-Nov-26. Pay now: https://www.airtel.in/pay/postpaid", 99900, "2026-11-02", "Airtel", "bill_telecom"),
        Case("ARTLBB", "Airtel Black bill for Rs.1,499.00 is generated. Due date: 05 Nov 2026. Avoid late fee, pay at airtel.in/s/black", 149900, "2026-11-05", "Airtel", "bill_telecom"),
        Case("JIOINF", "Jio: Your postpaid bill of Rs 399 for Oct 2026 is due by 12 Nov 2026. Pay via MyJio app.", 39900, "2026-11-12", "Jio", "bill_telecom"),
        Case("JIOFBR", "JioFiber bill of Rs.1,180.82 for account 2345678901234 is ready. Please pay by 28-10-2026 to continue uninterrupted service.", 118082, "2026-10-28", "Jio", "bill_telecom"),
        Case("VICARE", "Dear Customer, your Vi postpaid bill of Rs.1,234.00 for 9876543210 is generated. Due date: 05 Nov 2026. Pay via Vi app", 123400, "2026-11-05", "Vi", "bill_telecom"),
        Case("VFCARE", "Vi: Bill amount Rs 649 for your postpaid number 9898989898 is due on 03/11/2026. Pay now at vi.com/pay", 64900, "2026-11-03", "Vi", "bill_telecom"),
        Case("BSNLIN", "BSNL landline bill for Rs 712 for Sep-26 is due on 25-OCT-26. Pay online at portal.bsnl.in", 71200, "2026-10-25", "BSNL", "bill_telecom"),
        Case("ACTFBR", "ACT Fibernet: Your broadband bill of INR 1,062 is due on 1st Nov. Pay via ACT app to enjoy uninterrupted internet.", 106200, "2026-11-01", "ACT Fibernet", "bill_telecom"),
        Case("TATAPL", "Tata Play DTH: Your monthly bill of Rs. 540 is due on 30 Oct 2026. Recharge now to keep watching.", 54000, "2026-10-30", "Tata Play", "bill_telecom"),
        Case("AIRMTA", "Airtel Xstream Fiber bill Rs.1,299/- due on 4-Nov-2026. Pay now to avoid disconnection: airtel.in/pay", 129900, "2026-11-04", "Airtel", "bill_telecom"),
        Case("HATHWY", "Hathway broadband: outstanding bill amount Rs 850 payable by 31-10-2026. Ignore if paid.", 85000, "2026-10-31", "Hathway", "bill_telecom"),
        Case("JIOCAR", "Your Jio postpaid bill for the period 1 Oct to 31 Oct of Rs 599 is due on 15 Nov 2026.", 59900, "2026-11-15", "Jio", "bill_telecom"),
        // Unknown header: the vendor must come from the body.
        Case("TSTHTW", "Hathway broadband: outstanding bill amount Rs 850 for account 7788990011 payable by 20-12-2026. Pay at hathway.com/pay", 85000, "2026-12-20", "Hathway", "bill_telecom"),
        Case("AX-123456", "ACT Fibernet broadband bill of Rs 1,062 due on 05-11-2026.", 106200, "2026-11-05", "ACT Fibernet", "bill_telecom"),
    )

    private val utility = listOf(
        Case("CESCLT", "CESC: Bill for Consumer No 12345678 for Oct-26 is Rs 2,340. Due date 10-11-2026. Pay online at cesc.co.in", 234000, "2026-11-10", "CESC", "bill_utility"),
        Case("BSESRP", "BSES Rajdhani: Your electricity bill of Rs.1,560 for CA No 123456789 is due on 08 Nov 2026.", 156000, "2026-11-08", "BSES Rajdhani", "bill_utility"),
        Case("BSESYP", "BSES Yamuna Power: Electricity bill amount Rs 2,015.40 for CA No 150012345 due on 06-11-2026. Pay at bsesdelhi.com", 201540, "2026-11-06", "BSES Yamuna", "bill_utility"),
        Case("TPDDL", "Tata Power-DDL: Bill amount INR 3,210.50 for CA 60012345678 due on 15/11/2026", 321050, "2026-11-15", "Tata Power", "bill_utility"),
        Case("BESCOM", "BESCOM: Your electricity bill for RR No ABC12345 is Rs 890. Last date 20-Nov-2026.", 89000, "2026-11-20", "BESCOM", "bill_utility"),
        Case("MSEDCL", "MSEDCL: Bill for consumer no 170012345678 for Oct 2026 is Rs 1,780. Due date 09-11-2026. Pay via Mahavitaran app", 178000, "2026-11-09", "MSEDCL", "bill_utility"),
        Case("TNEBCO", "TNEB: Your electricity bill for service no 04-123-456 is Rs.1,230. Pay by 25-10-2026 to avoid disconnection.", 123000, "2026-10-25", "TNEB", "bill_utility"),
        Case("ADANIG", "Adani Gas: PNG bill of Rs 456 for BP No 1234567890 is due on 11 Nov. Pay at adanigas.com", 45600, "2026-11-11", "Adani Gas", "bill_utility"),
        Case("IGLGAS", "IGL: Your piped gas bill of Rs. 1,120.00 for BP number 4100012345 is generated. Due date 02-11-26.", 112000, "2026-11-02", "IGL", "bill_utility"),
        Case("MGLGAS", "Mahanagar Gas bill amount Rs 678 for CA no 210012345 due on 7th Nov 2026. Pay via MGL Connect app", 67800, "2026-11-07", "MGL", "bill_utility"),
        Case("DJBWTR", "Delhi Jal Board: Water bill of Rs 320 for K No 123456789012 is due on 30-10-2026.", 32000, "2026-10-30", "Delhi Jal Board", "bill_utility"),
        Case("ADANIE", "Adani Electricity Mumbai: Bill amount Rs 2,890.00 for account 100123456789 due by 12 Nov 2026. Pay at adanielectricity.com", 289000, "2026-11-12", "Adani Electricity", "bill_utility"),
        Case("TORRNT", "Torrent Power: electricity bill Rs 1,990 for Service No 1234567 payable by 05-11-2026.", 199000, "2026-11-05", "Torrent Power", "bill_utility"),
    )

    private val cards = listOf(
        Case("HDFCBK", "Your HDFC Bank Credit Card XX1234 statement: Total due Rs 12,340.00, Min due Rs 620, due date 15-Nov-26. Pay via NetBanking.", 1234000, "2026-11-15", "HDFC Bank", "payment_due_card"),
        Case("ICICIB", "ICICI Bank Credit Card ending 5678: Total Amount Due INR 8,450.50 and Minimum Amount Due INR 430 by 05-11-2026.", 845050, "2026-11-05", "ICICI Bank", "payment_due_card"),
        Case("SBICRD", "SBI Card: Statement for card XX9012 generated. Total due Rs.4,999, min due Rs.250, payment due date 10 Nov 2026.", 499900, "2026-11-10", "SBI Card", "payment_due_card"),
        Case("AXISBK", "Axis Bank Credit Card ending 3456: total amount due Rs 22,000.00; minimum due Rs 1,100; due on 02/11/2026. Pay now at axisbank.com/pay", 2200000, "2026-11-02", "Axis Bank", "payment_due_card"),
        Case("KOTAKB", "Kotak Credit Card XX7890: TAD Rs 6,780 MAD Rs 340 due 12-Nov-2026", 678000, "2026-11-12", "Kotak", "payment_due_card"),
        Case("AMEXIN", "American Express: Your statement is ready. Total due Rs 15,600.25 by 20 Nov 2026 for card ending 1001.", 1560025, "2026-11-20", "American Express", "payment_due_card"),
        Case("RBLBNK", "RBL Bank credit card XX2222 statement generated: total due Rs 3,400, min due Rs 200, due date 08-11-26.", 340000, "2026-11-08", "RBL Bank", "payment_due_card"),
        Case("INDUSB", "IndusInd Bank: Credit card ending 4321 Total Amount Due Rs.9,870.00 Min Amount Due Rs.500.00 Due Date 14-11-2026", 987000, "2026-11-14", "IndusInd Bank", "payment_due_card"),
        Case("YESBNK", "Yes Bank Credit Card **8765: Total due INR 2,150 is payable by 01 Nov 2026. Minimum due INR 150.", 215000, "2026-11-01", "Yes Bank", "payment_due_card"),
        Case("ONECRD", "OneCard: Your statement is out. Total due Rs 5,320 and min due Rs 270. Pay by 09-11-2026 to avoid charges.", 532000, "2026-11-09", "OneCard", "payment_due_card"),
    )

    private fun check(cases: List<Case>) {
        for (c in cases) {
            val e = run(c.family, c.body)
            assertNotNull("no card for: ${c.body}", e)
            e!!
            assertEquals("type for: ${c.body}", ReminderType.BILL, e.type)
            assertEquals("amount for: ${c.body}", c.amountPaise, e.amountPaise)
            assertEquals("due for: ${c.body}", c.due, dateOf(e.dueAt!!))
            assertEquals("vendor for: ${c.body}", c.vendor, e.vendor)
            assertTrue("parser for: ${c.body}", e.dedupeKey.startsWith(c.parser + ":"))
        }
    }

    @Test fun telecomBills() = check(telecom)
    @Test fun utilityBills() = check(utility)
    @Test fun cardStatements() = check(cards)

    @Test
    fun paidAndNonBillsProduceNoCard() {
        val none = listOf(
            "AIRTEL" to "Thank you for your payment of Rs 999 towards your Airtel postpaid bill. Your account is up to date.",
            "CESCLT" to "CESC: Payment of Rs 2,340 received for Consumer No 12345678. Thank you.",
            "HDFCBK" to "Rs.2,450.00 debited from a/c **1234 on 20-10-26 to VPA swiggy@ybl. Not you? Call 18002586161.",
            "VM-SBIINB" to "Your OTP for login is 884421. Valid for 5 min. Do not share it.",
            "AMAZON" to "Amazon: Sign in attempt from a new device. If this was not you, reset your password.",
            "AIRTEL" to "Enjoy 2GB/day with the Rs 299 plan. Recharge now. T&C apply. Reply STOP to opt out.",
        )
        for ((family, body) in none) assertNull("unexpected card for: $body", run(family, body))
    }

    @Test
    fun resendUpdatesSameCard() {
        val a = run("AIRTEL", "Your Airtel postpaid bill of Rs 999 for mobile number 9876543210 is due on 02-Nov-26.")!!
        val b = run("AIRTEL", "Reminder: Airtel postpaid bill of Rs 999 for 9876543210 is due on 02-Nov-26. Pay now.")!!
        assertEquals(a.dedupeKey, b.dedupeKey)
    }

    @Test
    fun extractorsHandleIndianFormats() {
        assertEquals(12345678900L, Extractors.amountPaise("Bill amount Rs 12,34,56,789.00 due"))
        assertEquals("₹12,34,56,789", Extractors.rupees(12345678900L))
        assertEquals("₹999", Extractors.rupees(99900))
        assertEquals("₹1,180.82", Extractors.rupees(118082))
        assertEquals("2026-11-02", dateOf(Extractors.dueDate("due on 02 Nov", now = receivedAt)!!))
        // A date already more than a week in the past without a year rolls to next year.
        assertEquals("2027-01-05", dateOf(Extractors.dueDate("due on 05 Jan", now = receivedAt)!!))
        assertEquals("https://www.airtel.in/pay", Extractors.link("Pay at https://www.airtel.in/pay now"))
        assertEquals("https://airtel.in/s/black", Extractors.link("Pay at airtel.in/s/black today"))
        assertEquals("12345678", Extractors.reference("Bill for Consumer No 12345678 for Oct"))
        assertEquals("9876543210", Extractors.reference("bill for 9876543210 is generated"))
        assertEquals("9876543210", Extractors.reference("bill for 9876543210 is due. Pay now to avoid disconnection: airtel.in/pay"))
        assertNull(Extractors.reference("Pay now to avoid disconnection: airtel.in/pay"))
    }

    @Test
    fun cardLastFourIsCaseInsensitive() {
        val e = run("HDFCBK", "Your HDFC Bank Credit Card XX1234 statement: Total due Rs 12,340.00, Min due Rs 620, due date 15-Nov-26.")!!
        assertEquals("Card ending 1234 · Min due ₹620", e.subtitle)
        assertTrue(e.dedupeKey.endsWith(":1234"))
    }
}
