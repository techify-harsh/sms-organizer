package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.sms.SenderNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F08: pin, mute, archive, block. */
@RunWith(AndroidJUnit4::class)
class F08SenderFlagsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun select(name: String) { h.waitForDescription("$name,"); h.longPress(h.row(name)); h.waitForText("1 selected") }

    @Test
    fun f08_h1_pinMovesTheRowFirst() {
        val number = h.number("8001")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "pin me")
        select(name)
        h.button("Pin").performClick()
        h.waitFor(10_000, "pinned") { h.thread(number)?.pinned == true }
        h.waitGone("1 selected")
        h.waitForDescription("$name,")
        assertTrue(h.row(name).fetchSemanticsNode().config.toString().contains("pinned"))
    }

    @Test
    fun f08_h2_muteSetsTheFlag() {
        val number = h.number("8002")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "mute me")
        select(name)
        h.openMenu()
        h.menuItem("Mute sender")
        h.waitFor(10_000, "muted") { h.thread(number)?.muted == true }
        h.waitForDescription("$name, mute me", substring = true)
        assertTrue(h.row(name).fetchSemanticsNode().config.toString().contains("muted"))
    }

    @Test
    fun f08_h3_e1_archiveRestoreAndArrivalUnarchives() {
        val number = h.number("8003")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "archive me")
        select(name)
        h.openMenu()
        h.menuItem("Archive")
        h.waitFor(10_000, "archived") { h.thread(number)?.archived == true }
        h.waitGone("$name,")

        h.openMenu()
        h.menuItem("Archived")
        h.waitForDescription("$name,")
        select(name)
        h.button("Move to inbox").performClick()
        h.waitFor(10_000, "restored") { h.thread(number)?.archived == false }
        h.waitGone("$name,")
        h.back()
        h.waitForDescription("$name,")

        // Archive again, then a new message brings it back.
        select(name)
        h.openMenu()
        h.menuItem("Archive")
        h.waitFor(10_000, "archived again") { h.thread(number)?.archived == true }
        h.receive(number, "I am back")
        assertFalse(h.thread(number)!!.archived)
        h.waitForDescription("$name, I am back", substring = true)
    }

    /** The row is composed, on screen, and its top is the list's top: the first row, not one above the fold. */
    private fun waitOnTop(name: String, what: String) = h.waitFor(5_000, what) {
        val list = rule.onAllNodes(hasTestTag("inbox-list")).fetchSemanticsNodes().firstOrNull() ?: return@waitFor false
        val row = h.rows(name).fetchSemanticsNodes().firstOrNull() ?: return@waitFor false
        abs(row.boundsInRoot.top - list.boundsInRoot.top) < 2f
    }

    /** BUG-008: archive the newest chat, bring it back from Archived (and by a new message), ten times over a list longer than the screen. */
    @Test
    fun f08_e2_restoredChatIsTheFirstRowTenTimes() {
        val now = System.currentTimeMillis()
        for (i in 1..12) h.receive(h.number("81${i.toString().padStart(2, '0')}"), "filler $i", at = now - 60_000L * (i + 1))
        val number = h.number("8100")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "loop start")
        waitOnTop(name, "on top before the loop")

        repeat(10) { i ->
            select(name)
            h.openMenu()
            h.menuItem("Archive")
            h.waitFor(10_000, "archived $i") { h.thread(number)?.archived == true }
            h.waitGone("$name,")

            h.openMenu()
            h.menuItem("Archived")
            h.waitForDescription("$name,")
            select(name)
            h.button("Move to inbox").performClick()
            h.waitFor(10_000, "restored $i") { h.thread(number)?.archived == false }
            h.back()
            assertEquals("the restored chat is the first People row in Room", h.family(number), runBlocking { Graph.db.threads().observeByCategory(Category.PERSONAL).first().first().senderFamily })
            waitOnTop(name, "on top after restore $i")

            // The original report: archived, then a new message brings it back while the list sits at the top.
            select(name)
            h.openMenu()
            h.menuItem("Archive")
            h.waitFor(10_000, "archived for arrival $i") { h.thread(number)?.archived == true }
            h.waitGone("$name,")
            h.receive(number, "back again $i")
            waitOnTop(name, "on top after arrival $i")
        }

        // A user who scrolled down is left where they are: no follow without being at the top.
        rule.onNode(hasTestTag("inbox-list")).performTouchInput { swipeUp() }
        rule.waitForIdle()
        h.waitGone("$name,")
        h.receive(number, "while scrolled down")
        rule.waitForIdle()
        Thread.sleep(1_000)
        assertEquals("no jump to the top while scrolled down", 0, h.rows(name).fetchSemanticsNodes().size)
    }

    @Test
    fun f08_h4_blockHidesSilencesAndUnblockRestores() {
        val number = h.number("8004")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "block me")
        select(name)
        h.openMenu()
        h.menuItem("Block sender")
        h.waitForText("Block this sender?", substring = true)
        rule.onNodeWithText("Block sender").performClick()
        h.waitFor(10_000, "blocked") { h.thread(number)?.blocked == true }
        h.waitGone("$name,")

        val arrived = h.receive(number, "still blocked")
        assertTrue(arrived.thread.blocked)
        rule.onNodeWithText("People").assertIsDisplayed()
        assertEquals(0, h.rows(name).fetchSemanticsNodes().size)

        h.openMenu()
        h.menuItem("Blocked senders")
        h.waitForDescription("$name,")
        select(name)
        h.button("Unblock").performClick()
        h.waitFor(10_000, "unblocked") { h.thread(number)?.blocked == false }
        h.back()
        h.waitForDescription("$name,")
    }
}
