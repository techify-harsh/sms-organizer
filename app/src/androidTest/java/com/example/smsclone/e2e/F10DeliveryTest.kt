package com.example.smsclone.e2e

import android.app.Activity
import android.provider.Telephony.Sms
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.DeliveryStatus
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.receivers.SmsDeliveredReceiver
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * F10 delivery receipts. The receiver is not exported, so `am broadcast` cannot reach it; the specs call its
 * handling function the way onReceive does, on an outgoing row that never touched the radio (no real report can race).
 */
@RunWith(AndroidJUnit4::class)
class F10DeliveryTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    /** An outgoing row marked sent, ingested like SmsSender does, but never handed to the radio. */
    private fun sentRow(number: String, body: String): Long = runBlocking {
        val id = Graph.store.insertOutgoing(number, body, System.currentTimeMillis()) ?: error("provider refused the insert")
        Graph.store.setType(id, Sms.MESSAGE_TYPE_SENT)
        Graph.ingest.ingest(id) ?: error("ingest returned nothing")
        id
    }

    private fun meta(id: Long) = runBlocking { Graph.db.messages().get(id) }

    @Test
    fun f10_h4_deliveryReportShowsDeliveredUnderTheBubble() {
        val number = h.number("2301")
        h.receive(number, "Ping me when you land")
        val id = sentRow(number, "Landed, all good")
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText("Landed, all good")
        h.waitForText("Ping me when you land")
        assertNull(meta(id)?.delivery)
        val early = rule.onAllNodes(androidx.compose.ui.test.hasText("Delivered ·", substring = true)).fetchSemanticsNodes()
        if (early.isNotEmpty()) h.screenshot("F10-H4-early-delivered")
        assertTrue("no Delivered stamp before the report: ${early.map { it.config }} rows=${h.providerRows(number).map { it.id to it.body }}", early.isEmpty())

        // A part that is not the last one changes nothing; the last part's report marks the message.
        assertNull(runBlocking { SmsDeliveredReceiver.handle(id, Activity.RESULT_OK, null, null, lastPart = false) })
        assertEquals(DeliveryStatus.DELIVERED, runBlocking { SmsDeliveredReceiver.handle(id, Activity.RESULT_OK, null, null) })

        assertEquals(DeliveryStatus.DELIVERED, meta(id)?.delivery)
        assertEquals(Sms.STATUS_COMPLETE, Graph.store.get(id)?.status)
        h.waitForText("Delivered ·", substring = true)
        h.screenshot("F10-H4-delivered")
    }

    @Test
    fun f10_e4_failedReportShowsNotDelivered() {
        val number = h.number("2302")
        h.receive(number, "Send me the address")
        val id = sentRow(number, "12 MG Road, second floor")
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText("12 MG Road, second floor")
        assertEquals(DeliveryStatus.FAILED, runBlocking { SmsDeliveredReceiver.handle(id, Activity.RESULT_CANCELED, null, null) })
        assertEquals(DeliveryStatus.FAILED, meta(id)?.delivery)
        assertEquals(Sms.STATUS_FAILED, Graph.store.get(id)?.status)
        h.waitForText("Not delivered", substring = true)
    }

    /** BUG-009: a late report for a deleted message must not land on the message that reused its provider id. */
    @Test
    fun f10_e5_lateReportForAReusedIdIsIgnored() {
        val number = h.number("2304")
        h.receive(number, "Did it arrive?")
        val id = sentRow(number, "Sent after the old one was deleted")
        val date = Graph.store.get(id)!!.date
        assertNull(runBlocking { SmsDeliveredReceiver.handle(id, Activity.RESULT_OK, null, null, sentAt = date - 60_000) })
        assertNull(meta(id)?.delivery)
        assertEquals(Sms.STATUS_NONE, Graph.store.get(id)?.status)
        assertEquals(DeliveryStatus.DELIVERED, runBlocking { SmsDeliveredReceiver.handle(id, Activity.RESULT_OK, null, null, sentAt = date) })
        assertEquals(DeliveryStatus.DELIVERED, meta(id)?.delivery)
    }

    /** The real wiring: SmsSender passes delivery intents, and the emulator radio answers with a report. */
    @Test
    fun f10_h5_radioSendGetsARealDeliveryReport() {
        val number = h.number("2303")
        val id = runBlocking { Graph.sender.send(number, "Radio delivery check") } ?: error("send refused")
        h.waitFor(30_000, "delivery report from the radio") { meta(id)?.delivery == DeliveryStatus.DELIVERED }
        assertEquals(Sms.STATUS_COMPLETE, Graph.store.get(id)?.status)
    }
}
