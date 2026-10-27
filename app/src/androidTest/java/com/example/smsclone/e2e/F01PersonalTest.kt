package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F01: receive and read a personal SMS. */
@RunWith(AndroidJUnit4::class)
class F01PersonalTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun f01_h1_personalMessageShowsOpensAndRepliesSent() {
        val number = h.number("1001")
        val name = SenderNormalizer.displayPhone(number)
        val body = "Running late, order the starters"
        val result = h.receive(number, body)
        assertEquals(Category.PERSONAL, result.thread.category)

        h.waitForDescription("$name,")
        h.row(name).assertIsDisplayed()
        rule.onNode(hasContentDescription("$name,", substring = true) and hasContentDescription("1 unread", substring = true) and hasClickAction()).assertIsDisplayed()
        h.assertClickablesLabelled("inbox")

        h.openThread(name)
        h.waitForText(body)
        h.assertClickablesLabelled("conversation")

        h.textField(0).performTextInput("Reply from the test")
        rule.onNode(hasContentDescription("Send", substring = true) and hasClickAction()).performClick()
        h.waitForText("Reply from the test")
        h.waitFor(15_000, "sent") { h.providerRows(number).any { !it.incoming && Harness.typeOf(it) == "sent" } }
        assertEquals(0, h.threads(number).sumOf { it.unreadCount })
    }

    @Test
    fun f01_e1_emojiAndAccentsSurvive() {
        val number = h.number("1002")
        val name = SenderNormalizer.displayPhone(number)
        val body = "Café at 7? ☕🎉 Señor Müller is coming"
        h.receive(number, body)
        h.waitForDescription("$name,")
        h.openThread(name)
        h.waitForText(body)
    }

    @Test
    fun f01_e2_veryLongBodyDoesNotCrash() {
        val number = h.number("1003")
        val name = SenderNormalizer.displayPhone(number)
        val body = ("Long message part " ).repeat(34).trim()
        assertTrue(body.length > 500)
        h.receive(number, body)
        h.waitForDescription("$name,")
        h.openThread(name)
        h.waitForText(body)
    }

    @Test
    fun f01_e3_doubleTapSendSendsOnce() {
        val number = h.number("1004")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "ping")
        h.openThread(name)
        h.waitForText("ping")
        h.textField(0).performTextInput("only once")
        val send = rule.onNode(hasContentDescription("Send", substring = true) and hasClickAction())
        send.performClick()
        // The draft clears on the first tap, so the second tap lands on a disabled button or nothing at all.
        runCatching { send.performClick() }
        h.waitForText("only once")
        h.waitFor(15_000, "one outgoing") { h.providerRows(number).count { !it.incoming } == 1 && h.providerRows(number).none { Harness.typeOf(it) == "outbox" } }
        assertEquals(1, h.providerRows(number).count { !it.incoming && it.body == "only once" })
    }

    @Test
    fun f01_e4_backClosesSelection() {
        val number = h.number("1005")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "select me")
        h.waitForDescription("$name,")
        h.longPress(h.row(name))
        h.waitForText("1 selected")
        h.back()
        h.waitGone("1 selected")
        h.row(name).assertIsDisplayed()
    }

    @Test
    fun f01_n1_deleteChatRemovesEverything() {
        val number = h.number("1006")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "to be deleted")
        h.openThread(name)
        h.waitForText("to be deleted")
        h.openMenu()
        h.menuItem("Delete chat")
        h.waitForText("Delete")
        rule.onNodeWithText("Delete").performClick()
        h.waitFor(10_000, "rows gone") { h.providerRows(number).isEmpty() && h.threads(number).isEmpty() }
        h.waitForText("Messages")
    }
}
