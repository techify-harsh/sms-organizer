package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F07: move a thread to another category. */
@RunWith(AndroidJUnit4::class)
class F07MoveTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun moveVia(name: String, target: String, moveFuture: Boolean = true) {
        h.waitForDescription("$name,")
        h.longPress(h.row(name))
        h.waitForText("1 selected")
        h.button("Move to").performClick()
        h.waitForText("Move this chat to")
        h.radio(target).performClick()
        if (!moveFuture) h.text("Also move future messages from this sender").performClick()
        h.text("Move").performClick()
    }

    @Test
    fun f07_h1_h2_moveToOffersWithFutureRule() {
        val number = h.number("7001")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "first message")
        moveVia(name, "Offers")
        h.waitFor(10_000, "moved") { h.thread(number)?.category == Category.PROMOTIONS }
        h.waitFor(10_000, "rule") { h.userRule(number) != null }
        assertNotNull("rule for the family", h.userRule(number))
        h.waitGone("$name,")
        h.selectTab("Offers")
        h.waitForDescription("$name,")

        val next = h.receive(number, "second message")
        assertEquals(Category.PROMOTIONS, next.thread.category)
    }

    @Test
    fun f07_e1_moveFutureOffWritesNoRule() {
        val number = h.number("7002")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hello")
        moveVia(name, "Updates", moveFuture = false)
        h.waitFor(10_000, "moved") { h.thread(number)?.category == Category.TRANSACTIONS }
        rule.waitForIdle(); Thread.sleep(500)
        assertNull("no rule when move future is off", h.userRule(number))
    }

    @Test
    fun f07_e2_moveBackToPeople() {
        val number = h.number("7003")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hello again")
        moveVia(name, "Offers")
        h.waitFor(10_000, "moved") { h.thread(number)?.category == Category.PROMOTIONS }
        h.selectTab("Offers")
        moveVia(name, "People")
        h.waitFor(10_000, "moved back") { h.thread(number)?.category == Category.PERSONAL }
        h.waitFor(10_000, "rule back") { h.userRule(number)?.category == Category.PERSONAL }
        assertEquals(Category.PERSONAL, h.userRule(number)?.category)
    }
}
