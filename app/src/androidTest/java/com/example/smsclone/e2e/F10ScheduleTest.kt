package com.example.smsclone.e2e

import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ScheduledStatus
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F10 (S23): send later. The alarm itself was fired by moving the clock; here the row, the bubble and the dialog. */
@RunWith(AndroidJUnit4::class)
class F10ScheduleTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking { Graph.db.scheduled().pending().forEach { Graph.scheduledSender.cancel(it.id) } }
        h.cleanup()
    }

    private fun pendingFor(family: String) = runBlocking { Graph.db.scheduled().pending().filter { it.senderFamily == family } }

    private fun scheduleIn(name: String, body: String) {
        h.openThread(name)
        h.waitForText("Write a message")
        h.button("Send later").performClick()
        h.waitForText("Next"); rule.onNodeWithText("Next").performClick()
        h.waitForText("Done"); rule.onNodeWithText("Done").performClick()
        h.waitForText("Scheduled for", substring = true)
        h.textField(0).performTextInput(body)
        // The button is disabled until the composer has recomposed with the text; a click before that is lost.
        h.waitFor(5_000, "schedule button enabled") {
            rule.onAllNodes(hasContentDescription("Schedule the message") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        h.button("Schedule the message").performClick()
    }

    @Test
    fun f10_h2_scheduleThenSendNow() {
        val number = h.number("1001")
        val name = SenderNormalizer.displayPhone(number)
        val family = SenderNormalizer.normalize(number).family
        h.receive(number, "hello")
        scheduleIn(name, "Later from the test")
        h.waitFor(10_000, "pending row") { pendingFor(family).size == 1 }
        val row = pendingFor(family).first()
        assertTrue(row.sendAt > System.currentTimeMillis())
        h.waitForText("Later from the test")
        h.assertClickablesLabelled("conversation with a scheduled message")

        rule.onNodeWithText("Later from the test").performClick()
        h.waitForText("Send now"); rule.onNodeWithText("Send now").performClick()
        h.waitFor(15_000, "sent") { runBlocking { Graph.db.scheduled().get(row.id)?.status } == ScheduledStatus.SENT }
        h.waitFor(15_000, "provider row") { h.providerRows(number).any { !it.incoming && it.body == "Later from the test" } }
        assertEquals(0, pendingFor(family).size)
    }

    @Test
    fun f10_h3_scheduleThenCancel() {
        val number = h.number("1002")
        val name = SenderNormalizer.displayPhone(number)
        val family = SenderNormalizer.normalize(number).family
        h.receive(number, "hello")
        scheduleIn(name, "Never mind")
        h.waitFor(10_000, "pending row") { pendingFor(family).size == 1 }
        val row = pendingFor(family).first()
        rule.onNodeWithText("Never mind").performClick()
        h.waitForText("Cancel sending"); rule.onNodeWithText("Cancel sending").performClick()
        h.waitFor(10_000, "cancelled") { runBlocking { Graph.db.scheduled().get(row.id)?.status } == ScheduledStatus.CANCELLED }
        h.waitGone("Never mind")
        assertEquals(0, h.providerRows(number).count { !it.incoming })
    }

    @Test
    fun f10_e3_clearingTheChipSendsNow() {
        val number = h.number("1003")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hello")
        h.openThread(name)
        h.button("Send later").performClick()
        h.waitForText("Next"); rule.onNodeWithText("Next").performClick()
        h.waitForText("Done"); rule.onNodeWithText("Done").performClick()
        h.waitForText("Scheduled for", substring = true)
        h.button("Cancel sending").performClick()
        h.waitGone("Scheduled for", substring = true)
        h.textField(0).performTextInput("Straight away")
        h.button("Send $name").performClick()
        h.waitFor(15_000, "sent now") { h.providerRows(number).any { !it.incoming && it.body == "Straight away" } }
        assertEquals(0, pendingFor(SenderNormalizer.normalize(number).family).size)
    }

    @Test
    fun f10_e4_rearmSendsAnOverduePendingRow() {
        val number = h.number("1004")
        val family = SenderNormalizer.normalize(number).family
        h.receive(number, "hello")
        val row = runBlocking { Graph.scheduledSender.schedule(number, family, "Overdue after reboot", System.currentTimeMillis() - 60_000) }
        runBlocking { Graph.scheduledSender.rearmAll() }
        h.waitFor(15_000, "sent on rearm") { runBlocking { Graph.db.scheduled().get(row.id)?.status } == ScheduledStatus.SENT }
    }
}
