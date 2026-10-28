package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.domain.Sims
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fix #6 with two faked SIMs (the emulator has one): the SIM label on messages, the reply SIM picker, the inbox filter.
 * The emulator's real SIM (subscription 1) plays slot 2 and a made-up one plays slot 1: the provider refuses rows for a
 * subscription that does not exist. Nothing is sent; a real send from either SIM needs a dual-SIM phone.
 */
@RunWith(AndroidJUnit4::class)
class F10DualSimTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule); Sims.fake = listOf(Sims.Sim(FAKE, 0, "Jio"), Sims.Sim(REAL, 1, "Airtel")) }
    @After fun tearDown() { Sims.fake = null; h.cleanup() }

    private fun receiveOn(address: String, body: String, subId: Int) = runBlocking {
        h.family(address)
        val id = Graph.store.insertIncoming(address, body, System.currentTimeMillis(), System.currentTimeMillis(), subId)!!
        Graph.ingest.ingest(id)!!
    }

    @Test
    fun ds_h1_labelPickerAndFilter() {
        val onTwo = h.number("7702")
        val r = receiveOn(onTwo, "Came in on the second SIM", REAL)
        assertEquals("subId kept in Room", REAL, runBlocking { Graph.db.messages().get(r.sms.id)!!.subId })

        h.openThread(SenderNormalizer.displayPhone(onTwo))
        h.waitForText("SIM 2", substring = true) // the bubble stamp
        h.waitForDescription("Sending from SIM 2", substring = true) // the reply goes out the way it came in
        h.screenshot("ds_h1_conversation")
        h.button("Sending from SIM 2. Tap to switch.").performClick()
        h.waitForDescription("Sending from SIM 1", substring = true)
        h.back()

        h.openMenu(); h.menuItem("Filter by SIM")
        h.text("SIM 1 · Jio").performClick()
        h.waitForText("Showing chats on SIM 1 only.")
        h.waitFor(5_000, "SIM 2 chat hidden") {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("${SenderNormalizer.displayPhone(onTwo)},", substring = true)).fetchSemanticsNodes().isEmpty()
        }
        h.text("Show all").performClick()
        h.waitForDescription("${SenderNormalizer.displayPhone(onTwo)},")
    }

    private companion object {
        const val REAL = 1
        const val FAKE = 9001
    }
}
