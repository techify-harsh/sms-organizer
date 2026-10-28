package com.example.smsclone.e2e

import kotlinx.coroutines.runBlocking
import com.example.smsclone.Graph
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F03 bank alerts and F04 promotions land where the header says. */
@RunWith(AndroidJUnit4::class)
class F03F04ClassifyTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun f03_h1_bankAlertGoesToFinanceUnderTheBrand() {
        val r = h.receive("VM-TSTBNK-S", "Rs.2,450.00 debited from a/c **1234 on 27-10-26 to VPA shop@ybl. Not you? Call 1800.")
        assertEquals(Category.FINANCE, r.thread.category)
        assertEquals(CategorySource.KEYWORD, r.thread.categorySource)
        assertEquals("sender:TSTBNK", r.thread.categoryReason)
        assertEquals("TSTBNK", r.thread.displayName)
        assertNull("a debit alert is not a reminder", r.reminder)
        h.selectTab("Transactions")
        h.waitForDescription("TSTBNK,")
        assertEquals(1, h.rows("TSTBNK").fetchSemanticsNodes().size)
    }

    @Test
    fun f03_e1_twoHeadersOneBrandOneRow() {
        h.receive("VM-TSTBNK-S", "Rs.100 debited from a/c **1234.")
        h.receive("AD-TSTBNK-S", "Rs.200 credited to a/c **1234.")
        val threads = h.threads("TSTBNK")
        assertEquals(setOf("TSTBNK"), threads.map { it.senderFamily }.toSet())
        h.selectTab("Transactions")
        h.waitForDescription("TSTBNK,")
        assertEquals(1, h.rows("TSTBNK").fetchSemanticsNodes().size)
    }

    @Test
    fun f04_h1_promoHeaderGoesToOffers() {
        val r = h.receive("AD-TSTOFR-P", "Flat 60% off this weekend. Use code SAVE60. T&C apply. Reply STOP to opt out")
        assertEquals(Category.PROMOTIONS, r.thread.category)
        h.selectTab("Offers")
        h.waitForDescription("TSTOFR,")
        h.selectTab("People")
        h.waitGone("TSTOFR,")
    }

    @Test
    fun f04_h2_promoWordsWithoutSuffixGoToOffers() {
        val r = h.receive("VM-TSTSAL", "Big sale is live. Up to 70% off. Shop now. Reply STOP to unsubscribe")
        assertEquals(Category.PROMOTIONS, r.thread.category)
        assertEquals(CategorySource.KEYWORD, r.thread.categorySource)
    }

    @Test
    fun f04_e1_promoFromARawNumberStaysInPeople() {
        val number = h.number("4001")
        val r = h.receive(number, "Earn Rs 50000 per month working from home. Call now.")
        assertEquals(Category.PERSONAL, r.thread.category)
        h.waitForDescription("${SenderNormalizer.displayPhone(number)},")
    }

    /** Chats sorted into Updates before the Finance tab existed move once; the user's own choice stays. */
    @Test
    fun f03_h2_oldUpdatesChatsMoveToFinanceOnce() {
        val bank = h.receive("VM-TSTOLB-S", "Rs.300 credited to a/c **9876.")
        val moved = h.receive("VM-TSTOLU-S", "Rs.120 spent on card ending 4455 at CAFE.")
        val now = System.currentTimeMillis()
        runBlocking {
            Graph.db.threads().setCategory(listOf(bank.thread.senderFamily), Category.TRANSACTIONS, CategorySource.HEADER, "S", now)
            Graph.db.threads().setCategory(listOf(moved.thread.senderFamily), Category.TRANSACTIONS, CategorySource.USER, now.toString(), now)
        }
        rule.activity.getSharedPreferences("migrations", android.content.Context.MODE_PRIVATE).edit().remove("finance_backfill_v2_done").commit()
        runBlocking { Graph.ingest.fullSync() }
        assertEquals(Category.FINANCE, h.thread(bank.thread.senderFamily)!!.category)
        assertEquals("the user's move stays", Category.TRANSACTIONS, h.thread(moved.thread.senderFamily)!!.category)
    }

    /** A shop that mostly sends order updates stays in Updates when one message mentions a refund; an exchange is Finance. */
    @Test
    fun f03_h3_shopsStayInUpdatesExchangesGoToFinance() {
        h.receive("VM-TSTSHP-S", "Your order 1101 is confirmed.")
        h.receive("VM-TSTSHP-S", "Your order 1101 is out for delivery.")
        val refund = h.receive("VM-TSTSHP-S", "Refund of Rs 249 credited to your card for order 1101.")
        assertEquals(Category.TRANSACTIONS, refund.thread.category)
        assertEquals(Category.FINANCE, h.receive("VM-NSETST-S", "Trade confirmed: bought 10 shares of INFY.").thread.category)
    }
}
