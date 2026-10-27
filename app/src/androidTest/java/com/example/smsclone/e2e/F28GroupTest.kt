package com.example.smsclone.e2e

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.settings.GroupMode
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

/** S28 group messaging: the Settings dialog, Chat (one group thread keyed by the sorted member set) and Bulk (one thread each). */
@RunWith(AndroidJUnit4::class)
class F28GroupTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { runBlocking { Graph.settings.setGroupMode(GroupMode.BULK) }; h.cleanup() }

    private fun pickMode(label: String, mode: String) {
        h.openSettings()
        h.menuItem("Group messaging")
        h.waitForText("Plain SMS has no group replies", substring = true)
        h.assertClickablesLabelled("group messaging dialog")
        h.screenshot("S28-group-dialog")
        rule.onNodeWithText(label).performClick()
        h.waitFor(5_000, "mode $mode") { h.prefs().groupMode == mode }
        h.back()
        h.waitForText("People")
    }

    private fun composeTo(numbers: List<String>, body: String, hint: String) {
        h.button("New message").performClick()
        h.waitForText("New message")
        numbers.forEach { n ->
            h.textField(0).performTextInput(n.removePrefix("+91"))
            h.textField(0).performImeAction()
            h.waitForDescription("Remove ${SenderNormalizer.displayPhone(n)}")
        }
        h.waitForText(hint, substring = true)
        h.screenshot("S22-compose-group-${h.prefs().groupMode}")
        h.textField(1).performTextInput(body)
        rule.onNode(hasContentDescription("Send") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun s28_h1_chatModeMakesOneGroupThread() {
        val a = h.number("2801"); val b = h.number("2802")
        val group = h.family("$b,$a")
        assertEquals(SenderNormalizer.groupFamily(listOf(a, b)), group)
        pickMode("Chat: one conversation for the group", GroupMode.CHAT)

        composeTo(listOf(b, a), "Dinner at 8?", "Group chat: one conversation")
        h.waitFor(15_000, "group row") { h.providerRows(group).any { it.body == "Dinner at 8?" && !it.incoming } }
        val rows = h.providerRows(group)
        assertEquals(1, rows.size)
        assertEquals("one provider row, addressed to both", listOf(a, b).sorted().joinToString(","), rows.first().address)
        val t = h.thread(group)!!
        assertEquals(group, t.senderFamily)
        // No per-person threads for a Chat send.
        assertTrue(h.threads(SenderNormalizer.normalize(a).family).isEmpty())
        // The conversation opens straight away, titled with both people.
        val title = "${SenderNormalizer.displayPhone(a)}, ${SenderNormalizer.displayPhone(b)}"
        h.waitForText(title)
        h.waitForText("Dinner at 8?")
        h.screenshot("S28-group-conversation")

        // A reply typed in the group conversation goes to the group again.
        h.textField(0).performTextInput("Or 9")
        // A semantics click: the soft keyboard is up after typing, and a touch can miss the window it is injected into.
        rule.onNode(hasContentDescription("Send $title") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        h.waitFor(15_000, "second group row") { h.providerRows(group).size == 2 }
        assertTrue(h.providerRows(group).all { it.address.contains(',') })
    }

    @Test
    fun s28_h2_bulkModeSendsOneThreadEach() {
        val a = h.number("2803"); val b = h.number("2804")
        h.family("$a,$b")
        assertEquals(GroupMode.BULK, h.prefs().groupMode)
        composeTo(listOf(a, b), "Office is shut today", "Each person gets their own message")
        h.waitFor(15_000, "both rows") {
            h.providerRows(SenderNormalizer.normalize(a).family).any { it.body == "Office is shut today" } &&
                h.providerRows(SenderNormalizer.normalize(b).family).any { it.body == "Office is shut today" }
        }
        assertTrue(h.threads(SenderNormalizer.groupFamily(listOf(a, b))).isEmpty())
        h.waitForText("People")
    }
}
