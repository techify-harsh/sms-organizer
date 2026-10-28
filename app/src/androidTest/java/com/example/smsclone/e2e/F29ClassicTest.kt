package com.example.smsclone.e2e

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/** S29 Classic layout: the Settings toggle, Messages / Reminders tabs in the coloured bar, categories along the bottom. */
@RunWith(AndroidJUnit4::class)
class F29ClassicTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { runBlocking { Graph.settings.setClassicLayout(false); Graph.settings.setUnreadOnly(false) }; h.cleanup() }

    private fun tabCount(label: String) = rule.onAllNodes(hasText(label) and h.role(Role.Tab)).fetchSemanticsNodes().size
    private fun tabTop(label: String) = rule.onAllNodes(hasText(label) and h.role(Role.Tab)).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top

    /** Both layouts have a Messages tab and a People tab; Classic puts Messages above the categories, the default below. */
    private fun isClassic(): Boolean {
        val m = tabTop("Messages") ?: return false
        val p = tabTop("People") ?: return false
        return m < p
    }

    @Test
    fun s29_h1_classicToggleSwapsTheChrome() {
        val number = h.number("2901")
        h.receive(number, "Classic check")
        h.waitFor(5_000, "default layout") { tabTop("Messages") != null && tabTop("People") != null && !isClassic() }

        h.openSettings()
        h.waitForText("Classic layout")
        rule.onNodeWithText("Classic layout").performScrollTo().performClick()
        h.waitFor(5_000, "classic on") { h.prefs().classicLayout }
        h.back()

        // Messages and Reminders are tabs in the top bar; the categories are tabs in the bottom bar.
        h.waitFor(10_000, "classic tabs") { tabCount("Messages") == 1 && tabCount("Reminders") == 1 && isClassic() }
        listOf("People", "Transactions", "Updates", "Offers", "Starred").forEach { assertEquals(it, 1, tabCount(it)) }
        h.selectTab("People")
        h.waitForDescription("${SenderNormalizer.displayPhone(number)},")
        h.assertClickablesLabelled("classic inbox")
        h.screenshot("S29-classic-inbox")

        // The unread banner offers Unread only.
        h.waitForText("unread in People", substring = true)
        rule.onNodeWithText("Unread only").performClick()
        h.waitFor(5_000, "unread only") { h.prefs().unreadOnly }

        h.selectTab("Offers")
        h.tab("Offers").assertIsSelected()

        h.selectTab("Reminders")
        h.waitForText("Upcoming")
        assertEquals("no category bar on Reminders", 0, tabCount("Offers"))
        h.assertClickablesLabelled("classic reminders")
        h.screenshot("S29-classic-reminders")
        h.selectTab("Messages")
        h.waitFor(5_000, "back to messages") { tabCount("Offers") == 1 }

        // Off again: the chips come back and the bar tabs go.
        h.openSettings()
        rule.onNodeWithText("Classic layout").performScrollTo().performClick()
        h.waitFor(5_000, "classic off") { !h.prefs().classicLayout }
        h.back()
        h.waitFor(10_000, "default again") { tabCount("People") == 1 && !isClassic() }
    }
}
