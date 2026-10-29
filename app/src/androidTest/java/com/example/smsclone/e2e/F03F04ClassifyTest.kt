package com.example.smsclone.e2e

import kotlinx.coroutines.runBlocking
import com.example.smsclone.Graph
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F03 bank alerts land in Transactions only from the money list; F04 promotions land where the header says. */
@RunWith(AndroidJUnit4::class)
class F03F04ClassifyTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun isEmulator() = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") || Build.PRODUCT.startsWith("sdk")

    /** A listed bank's registered ID goes to Transactions, shown by its full ID. Real bank IDs: emulator only. */
    @Test
    fun f03_h1_listedBankGoesToTransactionsUnderItsFullId() {
        assumeTrue("uses a real bank sender ID: emulator only", isEmulator())
        val r = h.receive("VM-HDFCBK-S", "Rs.2,450.00 debited from a/c **1234 on 27-10-26 to VPA shop@ybl. Not you? Call 1800.")
        assertEquals(Category.FINANCE, r.thread.category)
        assertEquals(CategorySource.KEYWORD, r.thread.categorySource)
        assertEquals("sender:VM-HDFCBK-S", r.thread.categoryReason)
        assertEquals("VM-HDFCBK-S", r.thread.displayName)
        assertNull("a debit alert is not a reminder", r.reminder)
        h.selectTab("Transactions")
        h.waitForDescription("VM-HDFCBK-S,")
        assertEquals(1, h.rows("VM-HDFCBK-S").fetchSemanticsNodes().size)
    }

    /** Harsh (29 Oct): one chat per exact sender ID, so two operator prefixes of one bank are two rows. */
    @Test
    fun f03_e1_twoPrefixesTwoChats() {
        assumeTrue("uses a real bank sender ID: emulator only", isEmulator())
        h.receive("VM-HDFCBK-S", "Rs.100 debited from a/c **1234.")
        h.receive("AD-HDFCBK-S", "Rs.200 credited to a/c **1234.")
        assertEquals(setOf("VM-HDFCBK-S"), h.threads("VM-HDFCBK-S").map { it.senderFamily }.toSet())
        assertEquals(setOf("AD-HDFCBK-S"), h.threads("AD-HDFCBK-S").map { it.senderFamily }.toSet())
        h.selectTab("Transactions")
        h.waitForDescription("VM-HDFCBK-S,")
        h.waitForDescription("AD-HDFCBK-S,")
    }

    /** A bank-like name without the list is Updates; money wording alone admits nothing. */
    @Test
    fun f03_e2_unlistedBankLikeIdsStayInUpdates() {
        assertEquals(Category.TRANSACTIONS, h.receive("VM-TSTBNK-S", "Rs.2,450.00 debited from a/c **1234.").thread.category)
        assertEquals(Category.TRANSACTIONS, h.receive("VM-TSTSHP-S", "Refund of Rs 249 credited to your card for order 1101.").thread.category)
    }

    @Test
    fun f04_h1_promoHeaderGoesToOffers() {
        val r = h.receive("AD-TSTOFR-P", "Flat 60% off this weekend. Use code SAVE60. T&C apply. Reply STOP to opt out")
        assertEquals(Category.PROMOTIONS, r.thread.category)
        h.selectTab("Offers")
        h.waitForDescription("AD-TSTOFR-P,")
        h.selectTab("People")
        h.waitGone("AD-TSTOFR-P,")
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

    /** The first sync of 0.3 sorts the app's own chats again under the list; the user's own move to Transactions stays. */
    @Test
    fun f03_h2_oldTransactionsChatsAreSortedAgainOnce() {
        val shop = h.receive("VM-TSTOLB-S", "Rs.300 credited to a/c **9876.")
        val moved = h.receive("VM-TSTOLU-S", "Rs.120 spent on card ending 4455 at CAFE.")
        val now = System.currentTimeMillis()
        runBlocking {
            // As 0.2 left them: the shop in Transactions by its money words, the other moved there by the user.
            Graph.db.threads().setCategory(listOf(shop.thread.senderFamily), Category.FINANCE, CategorySource.KEYWORD, "credited", now)
            Graph.db.threads().setCategory(listOf(moved.thread.senderFamily), Category.FINANCE, CategorySource.USER, now.toString(), now)
        }
        rule.activity.getSharedPreferences("migrations", android.content.Context.MODE_PRIVATE).edit().remove("sender_id_v3_done").commit()
        runBlocking { Graph.ingest.fullSync() }
        assertEquals(Category.TRANSACTIONS, h.thread(shop.thread.senderFamily)!!.category)
        assertEquals("the user's move stays", Category.FINANCE, h.thread(moved.thread.senderFamily)!!.category)
    }
}
