package com.example.smsclone.e2e

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.domain.SenderTrust
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 0.3, the sender ID is the truth (Harsh, 29 Oct 2026): fakes are injected through the receiver's pipeline and checked
 * where they land, what the row, the chat and the notification say, and that Transactions stays shut to them.
 * Uses real bank sender IDs, so it runs on an emulator only.
 */
@RunWith(AndroidJUnit4::class)
class F31SenderIdTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val nm get() = rule.activity.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        assumeTrue("F31 uses real bank sender IDs: emulator only", Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") || Build.PRODUCT.startsWith("sdk"))
        h = Harness(rule)
    }
    @After fun tearDown() { if (::h.isInitialized) h.cleanup() }

    private fun post(address: String, body: String): Pair<Int, Notification> {
        val id = Graph.notifier.notifyIncoming(h.receive(address, body))
        assertNotNull("notification posted", id)
        h.waitFor(5_000, "notification listed") { nm.activeNotifications.any { it.id == id } }
        return id!! to nm.activeNotifications.first { it.id == id }.notification
    }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

    @Test
    fun f31_h1_aSpoofWithoutOperatorCodeStaysApartAndRed() {
        val real = h.receive("JM-HDFCBK-S", "Rs 999 spent on HDFC Bank Card XX9999 at SHOP on 29-10-26")
        val (id, n) = post("HDFCBK-S", "Dear customer, your HDFC Bank KYC is pending. Update now or your account will be blocked.")
        val spoof = h.thread(h.family("HDFCBK-S"))!!
        assertEquals(Category.FINANCE, real.thread.category)
        assertEquals("never Transactions", Category.TRANSACTIONS, spoof.category)
        assertNotEquals("never the bank's chat", real.thread.senderFamily, spoof.senderFamily)
        assertEquals("HDFCBK-S", spoof.displayName)

        assertEquals("title is the exact ID", "HDFCBK-S", n.title())
        assertTrue(n.text(), n.text().startsWith("Not HDFC Bank."))
        assertNull("no bank summary view", n.contentView)
        nm.cancel(id)

        h.selectTab("Updates")
        h.waitForDescription("HDFCBK-S, Imitates HDFC Bank,")
        h.openThread("HDFCBK-S")
        h.waitFor(10_000, "red banner") { rule.onAllNodes(hasTestTag("trust-banner")).fetchSemanticsNodes().isNotEmpty() }
        h.waitForText("Not HDFC Bank.", substring = true)
        h.screenshot("F31-spoof-chat")

        // Move to: Transactions is not offered for an ID without an operator code.
        h.openMenu(); h.menuItem("Move to")
        h.waitForText("Offers")
        assertEquals(0, rule.onAllNodes(hasText("Transactions") and h.role(androidx.compose.ui.semantics.Role.RadioButton)).fetchSemanticsNodes().size)
        h.waitForText("can’t go there", substring = true)
        h.screenshot("F31-move-sheet")
    }

    @Test
    fun f31_h2_theRealBankIsCleanWithItsIdAsTitle() {
        val (id, n) = post("JM-HDFCBK-S", "Rs 999 spent on HDFC Bank Card XX9999 at SHOP on 29-10-26. Avl Lmt Rs 99,999")
        assertEquals("JM-HDFCBK-S", n.title())
        assertNull("no warning", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        nm.cancel(id)
        h.selectTab("Transactions")
        h.waitForDescription("JM-HDFCBK-S,")
        assertEquals(0, rule.onAllNodes(hasContentDescription("JM-HDFCBK-S, Imitates", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun f31_h3_aNumberWritingLikeABankIsRedWithoutCallButtons() {
        val number = h.number("3101")
        val (id, n) = post(number, "Rs 9,999 credited to your a/c XX9999 by mistake, UPI ref 999999. Please return it to this number")
        assertEquals(Category.PERSONAL, h.thread(h.family(number))!!.category)
        assertTrue(n.text(), n.text().startsWith("Banks never send alerts from mobile numbers"))
        assertNull("no Call/Text row for it", n.contentView)
        nm.cancel(id)
    }

    @Test
    fun f31_e1_greyAndOtpFromAnIdWithoutOperatorCode() {
        val (greyId, grey) = post("TSTGRY", "Your parcel is waiting at the counter")
        assertEquals("No operator code", grey.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        nm.cancel(greyId)
        val r = h.receive("TSTOTU", "Your OTP is 551199. Do not share it.")
        assertEquals(SenderTrust.Reason.OTP, r.trust.reason)
        val (otpId, otp) = post("TSTOTU", "Your OTP is 551198. Do not share it.")
        assertTrue(otp.text(), otp.text().contains("Never share it"))
        nm.cancel(otpId)
        h.selectTab("Updates")
        h.waitForDescription("TSTOTU, OTP, unverified sender,")
    }

    @Test
    fun f31_e2_lookAlikeRegisteredIdIsAmberAndOutOfFinance() {
        val r = h.receive("JM-AXLSBK-S", "INR 999 debited from A/c no. XX9999")
        assertEquals(SenderTrust.Level.AMBER, r.trust.level)
        assertEquals(Category.TRANSACTIONS, r.thread.category)
        assertNull("Finance does not read it", r.finance)
    }
}
