package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.domain.RecycleBin
import com.example.smsclone.ui.MainActivity
import com.example.smsclone.work.Retention
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fix #5: deleted messages wait 30 days in the Recycle bin and come back on Restore; rule cleanups skip the bin. */
@RunWith(AndroidJUnit4::class)
class F09BinTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule); runBlocking { Graph.recycleBin.empty() } }
    @After fun tearDown() {
        runBlocking { Graph.recycleBin.empty(); Graph.settings.setDeleteOtpAfterDays(0) }
        h.cleanup()
    }

    private fun bin() = runBlocking { Graph.db.bin().observeAll().first() }

    @Test
    fun rb_h1_deleteThenRestoreFromTheBin() {
        val number = h.number("6601")
        val family = h.family(number)
        val keep = h.receive(number, "Bin keeper line")
        val gone = h.receive(number, "Bin restore me please")
        runBlocking { Graph.db.messages().setStarred(listOf(gone.sms.id), true) }
        runBlocking { Graph.messageActions.delete(listOf(gone.sms.id)) }
        assertTrue("left the provider", h.providerRows(family).none { it.body == "Bin restore me please" })
        assertEquals(1, bin().count { it.body == "Bin restore me please" && it.starred })

        h.openMenu(); h.menuItem("Recycle bin")
        h.waitForText("Bin restore me please")
        h.waitForText("30 days left")
        h.screenshot("rb_h1_bin")
        h.text("Bin restore me please").performClick()
        h.text("Restore").performClick()
        h.waitGone("Bin restore me please")
        h.waitFor(5_000, "back in the provider") { h.providerRows(family).any { it.body == "Bin restore me please" } }
        val back = h.providerRows(family).first { it.body == "Bin restore me please" }
        assertEquals("same date", gone.sms.date, back.date)
        assertTrue("star comes back", runBlocking { Graph.db.messages().get(back.id)!!.starred })
        assertTrue(bin().none { it.body == "Bin restore me please" })
        assertTrue(h.providerRows(family).any { it.id == keep.sms.id })
    }

    @Test
    fun rb_h2_deletingAChatBinsEveryMessage() {
        val number = h.number("6602")
        h.receive(number, "Chat bin one"); h.receive(number, "Chat bin two")
        runBlocking { Graph.threadActions.delete(listOf(h.family(number))) }
        assertEquals(2, bin().count { it.body.startsWith("Chat bin") })
    }

    @Test
    fun rb_h3_ruleCleanupsSkipTheBinAndOldEntriesExpire() {
        val number = "VM-BINOTP-S"
        h.family(number)
        h.receive(number, "Your OTP is 445566. Do not share.", at = System.currentTimeMillis() - 10 * RecycleBin.DAY_MS)
        runBlocking { Graph.settings.setDeleteOtpAfterDays(1); Retention.run() }
        assertTrue("rule cleanup is not binned", bin().none { it.body.contains("445566") })

        val n2 = h.number("6603")
        val m = h.receive(n2, "Expires from the bin")
        runBlocking { Graph.messageActions.delete(listOf(m.sms.id)) }
        assertEquals(1, bin().count { it.body == "Expires from the bin" })
        runBlocking { Graph.recycleBin.purge(System.currentTimeMillis() + 31 * RecycleBin.DAY_MS) }
        assertTrue("gone after 30 days", bin().none { it.body == "Expires from the bin" })
    }
}
