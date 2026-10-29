package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S15m "Why is this message here?": the dialog explains categorySource and categoryReason in plain words. */
@RunWith(AndroidJUnit4::class)
class F15WhyHereTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    // Letters only: a TRAI header is 3–6 letters, so "WHY1234" would read as a malformed ID (0.3).
    private val tag = (System.currentTimeMillis() / 1000 % 1_000).toString().padStart(3, '0').map { 'A' + (it - '0') }.joinToString("")

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun openWhy() {
        h.openMenu()
        h.menuItem("Why is this message here?")
    }

    @Test
    fun f15_h1_promoHeaderNamesTheSuffix() {
        val r = h.receive("AD-WHY$tag-P", "Weekend bonanza on shoes, visit the store")
        assertEquals(Category.PROMOTIONS, r.thread.category)
        assertEquals("P", r.thread.categoryReason)
        h.selectTab("Offers")
        h.openThread(r.thread.displayName)
        h.waitForText("Weekend bonanza", substring = true)
        openWhy()
        h.waitForText("Why it’s in Offers")
        h.waitForText("ends in -P, which TRAI reserves for promotions", substring = true)
        h.assertClickablesLabelled("why dialog")
        h.screenshot("F15-why-header")
        h.text("Got it").performClick()
        h.waitGone("Why it’s in Offers")
    }

    @Test
    fun f15_h2_keywordAndUserMoveAreExplained() {
        val r = h.receive("VM-WHK$tag", "Flat 40% off this weekend only")
        assertEquals(CategorySource.KEYWORD, r.thread.categorySource)
        h.selectTab("Offers")
        h.openThread(r.thread.displayName)
        h.waitForText("Flat 40% off", substring = true)
        openWhy()
        h.waitForText("The message says “% off”", substring = true)
        h.text("Got it").performClick()

        runBlocking { Graph.threadActions.move(listOf(r.thread.senderFamily), Category.TRANSACTIONS, true) }
        h.waitFor(5_000, "moved") { h.thread(r.thread.senderFamily)?.categorySource == CategorySource.USER }
        openWhy()
        h.waitForText("Why it’s in Updates")
        h.waitForText("You moved this chat here on", substring = true)
    }
}
