package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F10: compose and send. */
@RunWith(AndroidJUnit4::class)
class F10ComposeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun f10_h1_composeToANumberLandsInTheConversation() {
        val number = h.number("1101")
        val digits = number.removePrefix("+91")
        h.button("New message").performClick()
        h.waitForText("New message")
        h.assertClickablesLabelled("compose")
        h.textField(0).performTextInput(digits)
        h.textField(1).performTextInput("Hi from compose")
        h.button("Send").performClick()
        h.waitForText(SenderNormalizer.displayPhone(number))
        h.waitFor(15_000, "row") { h.providerRows(number).any { !it.incoming && it.body == "Hi from compose" } }
        h.back()
        h.waitForDescription("${SenderNormalizer.displayPhone(number)},")
        assertEquals(1, h.providerRows(number).size)
    }

    @Test
    fun f10_e1_sendDisabledWithoutARecipient() {
        h.button("New message").performClick()
        h.waitForText("New message")
        h.textField(1).performTextInput("no recipient")
        rule.onNode(hasContentDescription("Send") and hasClickAction()).assertIsNotEnabled()
    }
}
