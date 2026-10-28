package com.example.smsclone.e2e

import android.app.NotificationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fix #2: tapping a notification shows that exact message, even far up a long chat. Fires the real notification's own tap intent. */
@RunWith(AndroidJUnit4::class)
class F01NotificationFocusTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun nf_h1_tapLandsOnThatMessageNotTheLatest() {
        val number = h.number("3101")
        val start = System.currentTimeMillis() - 40 * 60_000L
        val results = (1..40).map { i -> h.receive(number, "Focus line %02d".format(i), at = start + i * 60_000L) }
        val target = results[4] // "Focus line 05", 35 messages above the bottom
        val id = Graph.notifier.notifyIncoming(target)
        assertNotNull("notification posted", id)
        val nm = rule.activity.getSystemService(NotificationManager::class.java)
        h.waitFor(5_000, "notification listed") { nm.activeNotifications.any { it.id == id } }
        nm.activeNotifications.first { it.id == id }.notification.contentIntent.send()
        h.waitForText("Focus line 05")
        rule.onNodeWithTextExact("Focus line 05").assertIsDisplayed()
        h.screenshot("nf_h1_focused")
        h.waitGone("Focus line 40") // the bottom of the chat is not in view
        nm.cancel(id!!)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithTextExact(t: String) =
        onNode(androidx.compose.ui.test.hasText(t))
}
