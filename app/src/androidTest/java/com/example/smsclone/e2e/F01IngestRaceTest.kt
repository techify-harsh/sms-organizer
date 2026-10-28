package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The sync that runs when the app opens and the SMS receiver can ingest the same new row together. The receiver's
 * side must still treat it as an arrival (or it posts no notification) and must still get the bill card.
 */
@RunWith(AndroidJUnit4::class)
class F01IngestRaceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun ir_e1_syncFirstThenReceiverStillNotifiesWithTheCard() {
        h.family("VM-TSTRCE-S")
        val body = "Hathway broadband: outstanding bill amount Rs 640 for account 5566778899 payable by 21-12-2026. Pay at hathway.com/pay"
        val id = runBlocking { Graph.store.insertIncoming("VM-TSTRCE-S", body, System.currentTimeMillis(), System.currentTimeMillis(), -1)!! }
        runBlocking { Graph.ingest.fullSync() } // the app-open sync gets there first
        val r = runBlocking { Graph.ingest.ingest(id)!! }
        assertTrue("the receiver still sees an arrival", r.isNew || r.alreadyIngested)
        assertNotNull("and the card", r.reminder)
    }

    @Test
    fun ir_e2_bothAtOnceMakeOneMessageAndOneCard() {
        h.family("VM-TSTRC2-S")
        val body = "Hathway broadband: outstanding bill amount Rs 710 for account 5566778800 payable by 22-12-2026. Pay at hathway.com/pay"
        val id = runBlocking { Graph.store.insertIncoming("VM-TSTRC2-S", body, System.currentTimeMillis(), System.currentTimeMillis(), -1)!! }
        val (a, b) = runBlocking {
            val x = async(kotlinx.coroutines.Dispatchers.IO) { Graph.ingest.ingest(id) }
            val y = async(kotlinx.coroutines.Dispatchers.IO) { Graph.ingest.ingest(id) }
            x.await()!! to y.await()!!
        }
        assertEquals("exactly one of them inserted", 1, listOf(a, b).count { it.isNew })
        assertTrue(listOf(a, b).all { it.reminder != null })
        assertEquals(1, runBlocking { Graph.db.reminders().active().count { it.sourceSmsId == id } })
    }

    @Test
    fun ir_e3_aReusedProviderIdIsANewMessage() {
        h.family("VM-TSTRUS-S")
        val first = runBlocking { Graph.store.insertIncoming("VM-TSTRUS-S", "Old message under this id", 1_000L, 1_000L, -1)!! }
        runBlocking { Graph.ingest.ingest(first) }
        Graph.store.delete(listOf(first)) // removed outside the app: Room keeps its row
        val second = runBlocking { Graph.store.insertIncoming("VM-TSTRUS-S", "Your OTP is 551177. Do not share.", System.currentTimeMillis(), System.currentTimeMillis(), -1)!! }
        org.junit.Assume.assumeTrue("the provider reused the id", second == first)
        val r = runBlocking { Graph.ingest.ingest(second)!! }
        assertTrue("an arrival, not an old message", r.isNew)
        assertEquals("551177", r.message.otpCode)
    }
}
