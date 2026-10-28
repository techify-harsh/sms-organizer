package com.example.smsclone.e2e

import android.os.Build
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * F30 Finance: bank SMS become accounts, cards and wallets with a dated balance; a card shows its limit and due date;
 * a row opens the SMS. Uses real bank sender IDs (the rules are keyed by them) and deletes those chats afterwards, so
 * it refuses to run anywhere but an emulator.
 */
@RunWith(AndroidJUnit4::class)
class F30FinanceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val day = 24 * 60 * 60 * 1000L

    @Before fun setUp() {
        assumeTrue("F30 uses real bank sender IDs: emulator only", isEmulator())
        h = Harness(rule)
    }
    @After fun tearDown() { if (::h.isInitialized) { runBlocking { Graph.settings.setFinanceShowBalance(true) }; h.cleanup() } }

    private fun isEmulator() = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") || Build.PRODUCT.startsWith("sdk")

    private fun openFinance() {
        rule.onNodeWithText("Finance").performClick()
        h.waitForText("Show balance")
    }

    private fun scrollTo(description: String) {
        h.waitFor(10_000, description) { rule.onAllNodes(hasTestTag("finance-list")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasTestTag("finance-list")).performScrollToNode(hasContentDescription(description, substring = true))
    }

    @Test
    fun f30_h1_accountCardAndWalletWithBalances() {
        val now = System.currentTimeMillis()
        val dd = SimpleDateFormat("dd-MM-yy", Locale.ENGLISH).format(now)
        h.receive("VM-HDFCBK-S", "Money Received - INR 2,500.00 in your HDFC Bank A/c XX7310 on $dd by A/c linked to mobile no XX1111 (IMPS Ref No. 123456789012) Avl bal: INR 12,345.67")
        h.receive("VM-ICICIT-S", "INR 1,200.00 spent using ICICI Bank Card XX8642 on ${SimpleDateFormat("dd-MMM-yy", Locale.ENGLISH).format(now)} on AMAZON PAY IN E. Avl Limit: INR 98,800.00. If not you, call 1800 2662/SMS BLOCK 8642 to 9215676766.")
        h.receive("VM-ICICIT-S", "ICICI Bank Credit Card XX8642 Statement is sent to someone@example.com. Total of Rs 5,400.00 or minimum of Rs 270.00 is due by ${SimpleDateFormat("dd-MMM-yy", Locale.ENGLISH).format(now + 10 * day).uppercase()}.", at = now + 1000)
        h.receive("VM-SWIGGY-S", "Your Swiggy Money is credited with a Gift card of ₹150.00 for Swiggy Money Voucher. Total balance is ₹175.50.")

        openFinance()
        scrollTo("HDFC XX7310,")
        h.waitForDescription("HDFC XX7310, ₹12,345.67, Available balance as of")
        scrollTo("ICICI XX8642,")
        h.waitForDescription("ICICI XX8642, ₹98,800, Available limit as of")
        h.waitForDescription("Due ")
        scrollTo("Swiggy Money,")
        h.waitForDescription("Swiggy Money, ₹175.50")
        h.assertClickablesLabelled("finance")
        h.screenshot("F30-finance-list")

        // Show balance off masks every amount.
        h.button("Show balance").performClick()
        h.waitForDescription("Swiggy Money, ₹ ••••")
        h.button("Show balance").performClick()
        h.waitForDescription("Swiggy Money, ₹175.50")
    }

    @Test
    fun f30_h2_detailTabsAndRowOpensTheSms() {
        val now = System.currentTimeMillis()
        val dd = SimpleDateFormat("dd-MM-yy", Locale.ENGLISH).format(now)
        h.receive("VM-HDFCBK-S", "Credit Alert! Rs.3,423.00 credited to HDFC Bank A/c XX7311 on $dd from VPA friend@okaxis (UPI 512345678901)")
        openFinance()
        scrollTo("HDFC XX7311,")
        h.row("HDFC XX7311").performClick()
        h.waitForText("friend@okaxis")
        h.waitForDescription("₹3,423, credit")
        h.selectTab("Debit")
        h.waitForText("No transactions")
        h.screenshot("F30-account-debit-empty")
        h.selectTab("All")
        rule.onNode(hasContentDescription("friend@okaxis", substring = true)).performClick()
        // The bank's chat, at that SMS.
        h.waitForText("Credit Alert! Rs.3,423.00", substring = true)
    }

    @Test
    fun f30_h3_cardDueBannerHasNoPayButton() {
        val now = System.currentTimeMillis()
        h.receive("VM-YESBNK-S", "YES BANK Credit Card XX5521 OCT-2026 statement: Total due INR 7,777.70 Min due INR 390.00 Due by ${SimpleDateFormat("dd-MMM-yy", Locale.ENGLISH).format(now + 9 * day).uppercase()}. Pay full outstanding including decimal value")
        openFinance()
        scrollTo("YES XX5521,")
        h.row("YES XX5521").performClick()
        h.waitForText("Total due")
        h.waitForText("₹7,777.70")
        h.waitForText("₹390")
        assertEquals(0, rule.onAllNodes(hasText("Pay", substring = false)).fetchSemanticsNodes().size)
        h.screenshot("F30-card-due-banner")
    }

    @Test
    fun f30_e1_oldBalanceShowsItsYearAndOld() {
        val then = System.currentTimeMillis() - 400 * day
        val dd = SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH).format(then)
        h.receive("VM-SBMIND-S", "Your account XX6655 is credited with INR 1.00 on $dd. Info:Int.Pd.The Curr bal is 0.00. SBM BANK (INDIA).", at = then)
        openFinance()
        scrollTo("SBM XX6655,")
        val year = SimpleDateFormat("yyyy", Locale.ENGLISH).format(then)
        h.waitForDescription("SBM XX6655, ₹0, Available balance as of")
        h.waitForDescription(year)
        h.waitForDescription("Old")
    }

    @Test
    fun f30_e2_otpAndReminderAreNotRows() {
        val otp = h.receive("VM-HDFCBK-S", "OTP is 123456 for txn of INR 2,000.00 at SHOP on HDFC Bank card ending 7312. Valid till 10:15. Do not share OTP for security reasons")
        val due = h.receive("VM-ICICIT-S", "Payment of INR 999.00 towards Merchant Amazon to be debited from ICICI Bank Credit Card 7313, as per Standing Instruction X1Y2Z3, is due by 05/11/2026.")
        runBlocking {
            assertNull(Graph.db.finance().all().firstOrNull { it.smsId == otp.message.smsId })
            assertNull(Graph.db.finance().all().firstOrNull { it.smsId == due.message.smsId })
        }
    }
}
