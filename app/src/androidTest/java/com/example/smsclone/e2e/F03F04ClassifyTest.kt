package com.example.smsclone.e2e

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
    fun f03_h1_bankAlertGoesToUpdatesUnderTheBrand() {
        val r = h.receive("VM-TSTBNK-S", "Rs.2,450.00 debited from a/c **1234 on 27-10-26 to VPA shop@ybl. Not you? Call 1800.")
        assertEquals(Category.TRANSACTIONS, r.thread.category)
        assertEquals(CategorySource.HEADER, r.thread.categorySource)
        assertEquals("TSTBNK", r.thread.displayName)
        assertNull("a debit alert is not a reminder", r.reminder)
        h.selectTab("Updates")
        h.waitForDescription("TSTBNK,")
        assertEquals(1, h.rows("TSTBNK").fetchSemanticsNodes().size)
    }

    @Test
    fun f03_e1_twoHeadersOneBrandOneRow() {
        h.receive("VM-TSTBNK-S", "Rs.100 debited from a/c **1234.")
        h.receive("AD-TSTBNK-S", "Rs.200 credited to a/c **1234.")
        val threads = h.threads("TSTBNK")
        assertEquals(setOf("TSTBNK"), threads.map { it.senderFamily }.toSet())
        h.selectTab("Updates")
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
}
