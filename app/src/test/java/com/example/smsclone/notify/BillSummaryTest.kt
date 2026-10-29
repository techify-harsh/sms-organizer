package com.example.smsclone.notify

import org.junit.Assert.assertEquals
import org.junit.Test

/** The card-due notification's text: amount and card, then due date and card ending; no minimum due (Harsh, 29 Oct 2026). */
class BillSummaryTest {
    @Test
    fun fourFieldsAndNoMinDue() = assertEquals(
        listOf("₹2,33,937.67 · ICICI Bank credit card", "Due 5 Nov · Card ending 5000"),
        Notifier.billSummary("₹2,33,937.67", "ICICI Bank credit card", "Due 5 Nov", "Card ending 5000 · Min due ₹12,704.05"),
    )

    @Test
    fun missingPartsLeaveNoDots() = assertEquals(
        listOf("Electricity bill", "Due 5 Nov"),
        Notifier.billSummary(null, "Electricity bill", "Due 5 Nov", null),
    )
}
