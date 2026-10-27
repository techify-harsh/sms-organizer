package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ReminderStatus
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F05: a bill SMS becomes a reminder card. */
@RunWith(AndroidJUnit4::class)
class F05BillTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val bill = "Hathway broadband: outstanding bill amount Rs 850 for account 7788990011 payable by 20-12-2026. Pay at hathway.com/pay"

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun cards() = runBlocking { Graph.db.reminders().active().filter { it.vendor == "Hathway" } }

    @Test
    fun f05_h1_billCardWithPayAndDone() {
        val r = h.receive("VM-TSTHTW-S", bill)
        val card = r.reminder
        assertNotNull("parser found no card", card)
        assertEquals(85000L, card!!.amountPaise)
        assertEquals("https://hathway.com/pay", card.actionUrl)

        rule.onNodeWithText("Reminders").performClick()
        h.waitForText("Upcoming")
        rule.onNodeWithTag("reminders-list").performScrollToNode(hasText("Hathway broadband"))
        h.waitForText("Hathway broadband")
        rule.onNodeWithText("₹850").performScrollTo().assertIsDisplayed()
        rule.onNode(hasText("Pay") and hasAnyAncestor(hasText("Hathway broadband", substring = true))).performScrollTo().assertIsDisplayed()
        h.assertClickablesLabelled("reminders")

        rule.onNode(hasText("Done") and hasAnyAncestor(hasText("Hathway broadband", substring = true))).performScrollTo().performClick()
        h.waitFor(10_000, "done") { runBlocking { Graph.db.reminders().get(card.id)?.status } == ReminderStatus.DONE }
        h.waitGone("Hathway broadband")
        h.selectTab("History")
        h.waitForText("Hathway broadband")
    }

    @Test
    fun f05_e1_resentBillUpdatesTheSameCard() {
        val first = h.receive("VM-TSTHTW-S", bill).reminder!!
        val second = h.receive("VM-TSTHTW-S", "Reminder: $bill", at = System.currentTimeMillis() + 1000).reminder!!
        assertEquals(first.id, second.id)
        assertEquals(1, cards().size)
    }
}
