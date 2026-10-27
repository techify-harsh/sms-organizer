package com.example.smsclone.e2e

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S15 attach contact: search, pick, the vCard text lands in the composer, and goes out as an ordinary SMS. */
@RunWith(AndroidJUnit4::class)
class F15AttachContactTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val contacts = ArrayList<Long>()

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup(); contacts.forEach { TestContacts.delete(it) } }

    private fun composerHas(text: String) = SemanticsMatcher("composer contains $text") { n ->
        n.config.getOrElseNullable(SemanticsProperties.EditableText) { null }?.text?.contains(text) == true
    }

    @Test
    fun s15_h6_attachAContactAsVCardText() {
        val friend = h.number("2501")
        val card = h.number("2502")
        contacts += TestContacts.add("Vela Kumarasamy", card.removePrefix("+91"))
        h.receive(friend, "Send me the plumber's number")
        h.openThread(SenderNormalizer.displayPhone(friend))
        h.waitForText("Send me the plumber's number")

        h.button("Attach contact").performClick()
        h.waitForText("Send a contact")
        h.waitForText("does not send MMS", substring = true)
        h.assertClickablesLabelled("attach contact dialog")
        h.textField(1).performTextInput("Vela")
        h.waitForText("Vela Kumarasamy")
        h.screenshot("S15-attach-contact")
        rule.onNodeWithText("Vela Kumarasamy").performClick()
        h.waitGone("Send a contact")

        h.waitFor(5_000, "vcard in composer") { rule.onAllNodes(composerHas("BEGIN:VCARD")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodes(composerHas("FN:Vela Kumarasamy")).fetchSemanticsNodes().isNotEmpty())
        // A semantics click: the soft keyboard is up after typing, and a touch can miss the window it is injected into.
        rule.onNode(hasContentDescription("Send ${SenderNormalizer.displayPhone(friend)}") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        h.waitFor(15_000, "vcard sent") {
            h.providerRows(friend).any { !it.incoming && it.body.startsWith("BEGIN:VCARD") && it.body.contains("TEL;TYPE=CELL:$card") }
        }
    }
}
