package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A long chat spread over many days opens at the latest message, not in the middle (one day separator per message). */
@RunWith(AndroidJUnit4::class)
class F01OpenAtLatestTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun ol_h1_manyDaysOpensAtTheLatest() {
        val number = h.number("3201")
        val day = 24 * 60 * 60_000L
        val start = System.currentTimeMillis() - 60 * day
        (1..60).forEach { i -> h.receive(number, "Daily line %02d".format(i), at = start + i * day - 60_000L) }
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText("Daily line 60")
        rule.onNodeWithText("Daily line 60").assertIsDisplayed()
        h.screenshot("ol_h1_latest")
        h.waitGone("Daily line 30") // the middle of the chat is not in view
    }
}
