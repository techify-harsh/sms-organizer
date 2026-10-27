package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F09: star a message. */
@RunWith(AndroidJUnit4::class)
class F09StarTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun f09_h1_e1_starThenUnstar() {
        val number = h.number("9001")
        val name = SenderNormalizer.displayPhone(number)
        val body = "Keep this one: gate code 4471"
        val r = h.receive(number, body)
        h.openThread(name)
        h.waitForText(body)
        h.longPress(rule.onNodeWithText(body))
        h.waitForText("1 selected")
        h.button("Star").performClick()
        h.waitFor(10_000, "starred") { runBlocking { Graph.db.messages().get(r.sms.id)?.starred } == true }
        h.waitGone("1 selected")

        h.back()
        h.selectTab("Starred")
        h.waitForText(body)
        rule.onNodeWithText(body).performClick()
        h.waitForText("Write a message")

        h.longPress(rule.onNodeWithText(body))
        h.waitForText("1 selected")
        h.button("Remove star").performClick()
        h.waitFor(10_000, "unstarred") { runBlocking { Graph.db.messages().get(r.sms.id)?.starred } == false }
        h.back()
        h.selectTab("Starred")
        h.waitGone(body)
        assertEquals(0, rule.onAllNodes(androidx.compose.ui.test.hasText(body)).fetchSemanticsNodes().size)
    }
}
