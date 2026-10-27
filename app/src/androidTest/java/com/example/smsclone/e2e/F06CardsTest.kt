package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ReminderStatus
import com.example.smsclone.data.db.ReminderType
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F05/F06: every card type from an SMS, and an order that closes itself when delivered. */
@RunWith(AndroidJUnit4::class)
class F06CardsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun card(title: String) {
        h.scrollRemindersTo(title)
        h.waitForText(title, substring = true)
    }

    @Test
    fun f06_h1_everyTypeBecomesACard() {
        val order = h.receive("AD-TSTAMZ-S", "Your Amazon order 403-9990001-1112223 has shipped and is arriving by 30 Dec. Track: amzn.in/track/e2e").reminder
        val appt = h.receive("VM-TSTAPL-S", "Your appointment with Dr. Tester at Apollo Hospitals is confirmed for 28 Dec 2026, 11:30 AM.").reminder
        val event = h.receive("VM-TSTBMS-S", "BookMyShow: Your tickets for 'E2E The Movie' at PVR Test are confirmed. Sat 26 Dec 2026, 7:00 PM. Seats G1, G2. Booking ID E2E12345.").reminder
        val rail = h.receive("VM-TSTIRC-S", "PNR:7000000001,TRN:12951,DOJ:29-12-26,SL,HWH-NDLS,Dep:16:55,S4 23,Fare:1250. IRCTC").reminder
        val air = h.receive("VM-TSTIND-S", "IndiGo: PNR E2E999 confirmed. Flight 6E 2345, BLR to DEL, departs 27 Dec 2026 at 07:15. Web check-in at goindigo.in/checkin").reminder
        val bus = h.receive("VM-TSTRDB-S", "redBus: Ticket TIN RB7000000001 confirmed. Bangalore to Hyderabad on 31 Dec 2026, departure 10:30 PM. Seat 12A. Boarding point Silk Board at 10:15 PM.").reminder
        listOf(order to ReminderType.ORDER, appt to ReminderType.APPOINTMENT, event to ReminderType.EVENT, rail to ReminderType.TRAVEL, air to ReminderType.TRAVEL, bus to ReminderType.TRAVEL).forEach { (r, type) ->
            assertNotNull("card missing for $type", r); assertEquals(type, r!!.type)
        }
        h.openReminders()
        h.assertClickablesLabelled("reminders")
        card("Amazon order"); rule.onNode(hasText("Track") and hasAnyAncestor(hasText("Amazon order", substring = true))).performScrollTo().assertIsDisplayed()
        card("Dr. Tester")
        card("E2E The Movie"); rule.onNode(hasText("Directions") and hasAnyAncestor(hasText("E2E The Movie", substring = true))).performScrollTo().assertIsDisplayed()
        card("HWH → NDLS")
        card("BLR → DEL"); rule.onNode(hasText("Check in") and hasAnyAncestor(hasText("BLR → DEL", substring = true))).performScrollTo().assertIsDisplayed()
        card("Bangalore → Hyderabad")
    }

    @Test
    fun f06_h2_deliveredOrderMovesToHistory() {
        val shipped = h.receive("AD-TSTAMZ-S", "Your Amazon order 403-9990002-5556667 has shipped and is arriving by 30 Dec.").reminder!!
        assertEquals(ReminderStatus.ACTIVE, shipped.status)
        val delivered = h.receive("AD-TSTAMZ-S", "Amazon: Your package with order 403-9990002-5556667 has been delivered. Rate your experience.", at = System.currentTimeMillis() + 1000).reminder!!
        assertEquals(shipped.id, delivered.id)
        assertEquals(ReminderStatus.DONE, runBlocking { Graph.db.reminders().get(shipped.id)?.status })
        h.openReminders()
        h.selectTab("History")
        h.waitForText("Amazon order", substring = true)
    }

    @Test
    fun f06_e1_resentBookingUpdatesNotDuplicates() {
        val a = h.receive("VM-TSTIND-S", "IndiGo: PNR E2E777 confirmed. Flight 6E 100, BLR to DEL, departs 27 Dec 2026 at 07:15.").reminder!!
        val b = h.receive("VM-TSTIND-S", "IndiGo reminder: PNR E2E777, flight 6E 100 BLR to DEL departs 27 Dec 2026 at 07:15. Web check-in open.", at = System.currentTimeMillis() + 1000).reminder!!
        assertEquals(a.id, b.id)
    }

    @Test
    fun f06_n1_cancellationMakesNoCard() {
        val r = h.receive("VM-TSTRDB-S", "redBus: Your ticket RB7000000009 has been cancelled and refund of Rs 850 initiated.")
        assertEquals(null, r.reminder)
    }
}
