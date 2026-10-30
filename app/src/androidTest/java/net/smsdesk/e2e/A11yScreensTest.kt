package net.smsdesk.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.smsdesk.ui.HomeActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A11-H1: every clickable on every screen is labelled; chips are tabs. */
@RunWith(AndroidJUnit4::class)
class A11yScreensTest {
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()

    @Test
    fun everyScreenHasLabelledClickables() {
        val h = Harness(rule)
        h.waitForText("Messages")
        h.assertClickablesLabelled("inbox")
        h.tab("People").assertExists()
        h.tab("Starred").assertExists()

        h.openMenu(); h.menuItem("Settings")
        h.waitForText("SMS app"); h.assertClickablesLabelled("settings")
        rule.onNodeWithText("Notifications").performClick()
        h.waitForText("Messages from people"); h.assertClickablesLabelled("notifications")
        h.back(); h.waitForText("About")
        rule.onNodeWithText("About").performScrollTo().performClick()
        h.waitForText("Your messages stay on this phone.", substring = true); h.assertClickablesLabelled("about")
        // 0.4.3: the policy link Play asks for, and a changelog that starts at the running version.
        rule.onNodeWithText("Privacy policy").performScrollTo().assertExists()
        rule.onNodeWithText("${net.smsdesk.BuildConfig.VERSION_NAME} ·", substring = true).performScrollTo().assertExists()
        h.back(); h.back()

        h.waitForText("Messages")
        rule.onNodeWithText("Reminders").performClick()
        h.waitForText("Upcoming"); h.assertClickablesLabelled("reminders")
        h.tab("History").assertExists()
    }
}
