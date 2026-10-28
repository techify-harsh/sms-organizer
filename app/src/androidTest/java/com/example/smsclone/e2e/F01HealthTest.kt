package com.example.smsclone.e2e

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.settings.Settings
import com.example.smsclone.notify.NotificationHealth
import com.example.smsclone.notify.Notifier
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fix #1: the inbox banner for a message that came in without an alert, and the phone guide. The arrival check itself runs over the radio in run.sh. */
@RunWith(AndroidJUnit4::class)
class F01HealthTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { runBlocking { Graph.settings.clearMissedAlert() }; h.cleanup() }

    /** Set after the resume re-check has run, so it does not clear a fake problem the emulator does not have. */
    private fun missed(problem: NotificationHealth.Problem) {
        rule.waitForIdle(); Thread.sleep(800)
        runBlocking { Graph.settings.setMissedAlert(Settings.MissedAlert(problem.name, Notifier.CHANNEL_PERSONAL, "Asha Rao", System.currentTimeMillis())) }
    }

    @Test
    fun nh_h1_bannerNamesTheSenderAndTheSwitchAndDismisses() {
        missed(NotificationHealth.Problem.NOT_SHOWN)
        h.waitForText("A message from Asha Rao at", substring = true)
        h.waitForText("Your phone hid it", substring = true)
        h.text("Dismiss").performClick()
        h.waitGone("A message from Asha Rao at", substring = true)
        assertNull(runBlocking { Graph.settings.missedAlert.first() })
    }

    @Test
    fun nh_h2_hiddenAlertLeadsToThePhoneGuide() {
        missed(NotificationHealth.Problem.NOT_SHOWN)
        h.waitForText("Show me")
        h.text("Show me").performClick()
        h.waitForText("Phone settings that stop alerts")
        h.waitForText("Your phone")
        h.screenshot("nh_h2_phone_guide")
    }

    @Test
    fun nh_h3_settingsLinksToThePhoneGuide() {
        h.openSettings()
        h.text("Notifications").performClick()
        h.waitForText("Phone-specific settings")
        rule.onNode(hasText("Phone-specific settings")).performScrollTo().performClick()
        h.waitForText("Other phones")
    }
}
