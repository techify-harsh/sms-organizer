package com.example.smsclone.e2e

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ReminderStatus
import com.example.smsclone.data.db.ReminderType
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F11: a reminder typed in by hand. */
@RunWith(AndroidJUnit4::class)
class F11CustomReminderTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val made = ArrayList<Long>()

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking { made.forEach { Graph.reminders.setStatus(it, ReminderStatus.DISMISSED); Graph.db.reminders().delete(it) } }
        h.cleanup()
    }

    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasContentDescription(label))

    private fun customRows() = runBlocking { Graph.db.reminders().active().filter { it.type == ReminderType.CUSTOM } }

    @Test
    fun f11_h1_formCreatesACardThatFiresAndCloses() {
        val number = h.number("1101")
        val body = "Parcel at the gate, code 7712"
        h.receive(number, body)
        h.openReminders()
        h.button("New reminder").performClick()
        h.waitForText("New reminder")
        h.assertClickablesLabelled("new reminder")
        val title = "Collect the parcel " + (System.currentTimeMillis() % 100000)
        field("Name").performTextInput(title)
        field("Notes").performTextInput("Gate 2, ask for Ramesh")
        rule.onNodeWithText("Date · Time").performClick()
        h.waitForText("Next"); rule.onNodeWithText("Next").performClick()
        h.waitForText("Done"); rule.onNodeWithText("Done").performClick()
        rule.onNodeWithText("Attach a message").performClick()
        h.waitForText("Pick a message")
        h.waitForText(body); rule.onNodeWithText(body).performClick()
        h.waitForDescription("Remove the message")
        rule.onNodeWithText("Set reminder").performClick()

        h.waitFor(10_000, "custom row") { customRows().any { it.title == title } }
        val r = customRows().first { it.title == title }; made += r.id
        assertEquals("Gate 2, ask for Ramesh", r.subtitle)
        assertEquals(SenderNormalizer.normalize(number).family, r.sourceFamily)
        assertNotNull(r.sourceSmsId)
        assertTrue("fires in the future", (r.scheduledAt ?: 0) > System.currentTimeMillis())
        h.waitForText("Upcoming")
        h.scrollRemindersTo(title)
        h.waitForText("Open the message", substring = true)

        // The alarm's work, run directly: the notification is posted with a Done action, Done closes the card.
        runBlocking { Graph.notifier.notifyReminder(r, body) }
        val nm = rule.activity.getSystemService(android.app.NotificationManager::class.java)
        h.waitFor(5_000, "notification") { nm.activeNotifications.any { it.notification.extras.getCharSequence("android.title")?.toString()?.contains(title) == true } }
        val n = nm.activeNotifications.first { it.notification.extras.getCharSequence("android.title")?.toString()?.contains(title) == true }
        assertTrue(n.notification.actions.any { it.title.toString() == "Done" })
        runBlocking { Graph.reminders.setStatus(r.id, ReminderStatus.DONE); Graph.notifier.cancelReminder(r.id) }
        h.selectTab("History")
        h.waitForText(title)
    }

    @Test
    fun f11_n1_emptyNameAndMissingTimeAreRefused() {
        h.openReminders()
        h.button("New reminder").performClick()
        h.waitForText("New reminder")
        rule.onNodeWithText("Set reminder").performClick()
        h.waitForText("Give the reminder a name.")
        field("Name").performTextInput("No time yet")
        rule.onNodeWithText("Set reminder").performClick()
        h.waitForText("Pick a date and time that is still ahead.")
        assertTrue(customRows().none { it.title == "No time yet" })
        rule.onNodeWithText("Discard").performClick()
        h.waitForText("Upcoming")
    }

    @Test
    fun f11_h2_remindMeFromASelectedMessage() {
        val number = h.number("1102")
        val name = SenderNormalizer.displayPhone(number)
        val body = "Dentist moved to Friday"
        h.receive(number, body)
        h.openThread(name)
        h.waitForText(body)
        h.longPress(rule.onNodeWithText(body))
        h.waitForText("1 selected")
        h.button("Remind me").performClick()
        h.waitForText("New reminder")
        h.waitForDescription("Remove the message")
        h.waitForText(body)
        rule.onNodeWithText("Discard").performClick()
    }
}
