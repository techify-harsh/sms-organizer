package com.example.smsclone.e2e

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S15 quick replies: the strip, hiding it, the toggle, and the editor. */
@RunWith(AndroidJUnit4::class)
class F15QuickRepliesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { runBlocking { Graph.settings.setQuickRepliesOn(true); Graph.quickReplies.resetToDefaults() }; h.cleanup() }

    @Test
    fun qr_h1_tapSendsTheChipTextAsIs() {
        runBlocking { Graph.settings.setSignature("sig should not apply") }
        val number = h.number("1501")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hi")
        h.openThread(name)
        h.waitForText("Quick replies")
        rule.onNodeWithText("On my way").performClick()
        h.waitFor(15_000, "sent chip") { h.providerRows(number).any { !it.incoming && it.body == "On my way" } }
        runBlocking { Graph.settings.setSignature("") }
    }

    @Test
    fun qr_h2_hideForTheSessionAndToggleOff() {
        val number = h.number("1502")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hi")
        h.openThread(name)
        h.waitForText("Quick replies")
        h.button("Hide quick replies").performClick()
        h.waitGone("Quick replies")
        h.back()
        runBlocking { Graph.settings.setQuickRepliesOn(false) }
        h.openThread(name)
        h.waitForText("Write a message")
        assertEquals(0, rule.onAllNodesWithText("Quick replies").fetchSemanticsNodes().size)
    }

    @Test
    fun qr_h3_brandThreadsHaveNoStrip() {
        h.receive("VM-TSTQRB-S", "Rs.10 debited from a/c **1234.")
        h.selectTab("Updates") // not on the bank list, so not Transactions
        h.openThread("VM-TSTQRB-S")
        h.waitForText("Write a message")
        assertEquals(0, rule.onAllNodesWithText("Quick replies").fetchSemanticsNodes().size)
    }

    @Test
    fun qr_h4_editorAddsAndRemoves() {
        h.openSettings()
        h.waitForText("Edit quick replies"); rule.onNodeWithText("Edit quick replies").performScrollToAndClick()
        h.waitForText("On my way")
        h.assertClickablesLabelled("quick replies editor")
        rule.onNode(hasSetTextAction()).performTextInput("Back in five")
        rule.onNodeWithText("Add").performClick()
        h.waitForText("Back in five")
        h.button("Delete Back in five").performClick()
        h.waitGone("Back in five")
        assertTrue(runBlocking { Graph.db.quickReplies().all() }.none { it.text == "Back in five" })
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performScrollToAndClick() {
        performScrollTo(); performClick()
    }
}
