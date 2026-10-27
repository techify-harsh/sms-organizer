package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F12: search by word, by number, and the empty states. */
@RunWith(AndroidJUnit4::class)
class F12SearchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun f12_h1_h2_e1_e2_wordNumberNoneAndOneChar() {
        val number = h.number("1201")
        val token = "zebra" + (System.currentTimeMillis() % 100000)
        val body = "The $token is in the garden"
        h.receive(number, body)

        h.button("Search messages").performClick()
        h.waitForText("Type a name, a number or a word from a message.")
        h.assertClickablesLabelled("search")
        h.textField(0).performTextInput(token)
        h.waitForText(body)
        rule.onNodeWithText(body).performClick()
        h.waitForText("Write a message")
        h.back()

        h.textField(0).performTextClearance()
        h.textField(0).performTextInput(number.takeLast(5))
        h.waitForDescription("${SenderNormalizer.displayPhone(number)},")

        h.textField(0).performTextClearance()
        h.textField(0).performTextInput("qqqqzzzz")
        h.waitForText("Nothing matches that yet.")

        h.textField(0).performTextClearance()
        h.textField(0).performTextInput("a")
        h.waitForText("Type a name, a number or a word from a message.")
    }
}
