package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.sms.SenderNormalizer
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
