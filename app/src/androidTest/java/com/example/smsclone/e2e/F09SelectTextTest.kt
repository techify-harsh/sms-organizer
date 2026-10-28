package com.example.smsclone.e2e

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fix #4: "Select text" on one selected message opens its body in a selectable view. */
@RunWith(AndroidJUnit4::class)
class F09SelectTextTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun st_h1_selectTextShowsTheBodySelectable() {
        val number = h.number("4401")
        val body = "Your account ending 4821 got Rs 500. Ref 99887766."
        h.receive(number, body)
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText(body)
        h.longPress(h.text(body))
        h.button("Select text").performClick()
        h.waitForText("Press and hold a word", substring = true)
        rule.onNode(hasTestTag("select-text")).assertIsDisplayed()
        rule.onNode(hasText(body) and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("select-text"))).assertIsDisplayed()
        h.screenshot("st_h1_select_text")
        h.text("Done").performClick()
        h.waitGone("Press and hold a word", substring = true)
    }

    @Test
    fun st_h2_onlyOfferedForOneMessage() {
        val number = h.number("4402")
        h.receive(number, "First line here")
        h.receive(number, "Second line here")
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText("Second line here")
        h.longPress(h.text("First line here"))
        h.text("Second line here").performClick()
        h.waitFor(3_000, "no Select text with two selected") {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Select text")).fetchSemanticsNodes().isEmpty()
        }
    }
}
