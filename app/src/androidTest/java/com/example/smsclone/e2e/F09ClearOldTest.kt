package com.example.smsclone.e2e

import android.os.Build
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.ui.MainActivity
import com.example.smsclone.work.OldSms
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Message rules › Clear old messages. The rule clears every chat in a tab, not only this test's, so it refuses to run
 * anywhere but an emulator.
 */
@RunWith(AndroidJUnit4::class)
class F09ClearOldTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private lateinit var before: com.example.smsclone.data.settings.Settings.Prefs
    private val start = System.currentTimeMillis()

    private fun isEmulator() = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") || Build.PRODUCT.startsWith("sdk")

    @Before fun setUp() {
        assumeTrue("clears old messages by tab: emulator only", isEmulator())
        before = runBlocking { Graph.settings.prefsNow() }
        h = Harness(rule)
    }

    @After fun tearDown() {
        if (!::h.isInitialized) return
        runBlocking { Graph.settings.setClearOld(before.clearOldOn, before.clearOldTabs, before.clearOldMonths) }
        h.cleanup()
    }

    private fun binFor(family: String) = runBlocking { Graph.db.bin().observeAll().first().filter { it.senderFamily == family && it.deletedAt >= start } }

    @Test
    fun co_h1_onlyTheTickedTabsOldUnstarredGoToTheBin() {
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        // Updates (ticked): two old, one of them starred, and one new.
        val upd = h.family("VM-TSTOLD-S")
        val updOld = h.receive("VM-TSTOLD-S", "Your parcel was delivered. Ref 1001.", at = now - 400 * day)
        val updOldStarred = h.receive("VM-TSTOLD-S", "Your parcel was delivered. Ref 1002.", at = now - 399 * day)
        val updNew = h.receive("VM-TSTOLD-S", "Your parcel was delivered. Ref 1003.", at = now - 10 * day)
        // People (not ticked): one old, one new.
        val person = h.number("424242")
        val pOld = h.receive(person, "See you at the station", at = now - 400 * day)
        val pNew = h.receive(person, "Running late", at = now - 1 * day)
        val pFamily = h.family(person)
        runBlocking {
            // Put each chat in its tab by hand, so the test does not depend on how senders are sorted.
            Graph.threadActions.move(listOf(upd), Category.TRANSACTIONS, moveFuture = false)
            Graph.threadActions.move(listOf(pFamily), Category.PERSONAL, moveFuture = false)
            Graph.messageActions.star(listOf(updOldStarred.sms.id), true)
            Graph.settings.setClearOld(true, setOf(Category.TRANSACTIONS), 12)
        }
        val moved = runBlocking { OldSms.run() }
        assertTrue("at least this test's old update went", moved >= 1)

        val updLeft = h.providerRows(upd).map { it.id }.toSet()
        assertFalse(updOld.sms.id in updLeft)
        assertTrue("starred stays", updOldStarred.sms.id in updLeft)
        assertTrue("new stays", updNew.sms.id in updLeft)
        val pLeft = h.providerRows(pFamily).map { it.id }.toSet()
        assertTrue("People was not ticked", pOld.sms.id in pLeft && pNew.sms.id in pLeft)

        // The one that went is in the Recycle bin and comes back from it.
        val binned = binFor(upd)
        assertEquals(listOf("Your parcel was delivered. Ref 1001."), binned.map { it.body })
        assertTrue(binFor(pFamily).isEmpty())
        val restored = runBlocking { Graph.recycleBin.restore(binned.map { it.id }) }
        assertEquals(1, restored)
        assertTrue(h.providerRows(upd).any { it.body == "Your parcel was delivered. Ref 1001." })
    }

    @Test
    fun co_h2_offUntilConfirmed_widerChoiceAsksAgain() {
        runBlocking { Graph.settings.setClearOld(false, setOf(Category.FINANCE, Category.TRANSACTIONS), 12) }
        h.openSettings()
        rule.onNodeWithText("Message rules").performScrollTo().performClick()
        h.waitForText("Clear old messages")
        val toggle = rule.onNode(hasText("Clear old messages") and h.role(Role.Switch))
        toggle.performScrollTo()
        h.waitForText("Off")

        // Off: age and tabs save straight away.
        rule.onNodeWithText("Older than").performScrollTo().performClick()
        h.waitForText("6 months"); h.radio("6 months").performClick()
        h.waitFor(5_000, "age saved") { h.prefs().clearOldMonths == 6 }
        rule.onNode(hasText("Offers") and h.role(Role.Checkbox)).performScrollTo().performClick()
        h.waitFor(5_000, "tab saved") { Category.PROMOTIONS in h.prefs().clearOldTabs }
        h.assertClickablesLabelled("clear old messages")

        // Turning on says what it does first; Cancel leaves it off.
        toggle.performScrollTo().performClick()
        h.waitForText("Clear old messages?")
        h.waitForText("Messages older than 6 months in Transactions, Updates, Offers", substring = true)
        h.screenshot("clear-old-confirm")
        rule.onNodeWithText("Cancel").performClick()
        h.waitGone("Clear old messages?")
        assertFalse(h.prefs().clearOldOn)

        toggle.performClick()
        h.waitForText("Clear old messages?")
        rule.onNodeWithText("Turn on").performClick()
        h.waitFor(5_000, "turned on") { h.prefs().clearOldOn }
        h.waitForText("Older than 6 months, from Transactions, Updates, Offers")
        h.screenshot("clear-old-on")

        // On: ticking another tab clears more, so it asks again.
        rule.onNode(hasText("People") and h.role(Role.Checkbox)).performScrollTo().performClick()
        h.waitForText("Clear old messages?")
        rule.onNodeWithText("Cancel").performClick()
        h.waitGone("Clear old messages?")
        assertFalse(Category.PERSONAL in h.prefs().clearOldTabs)

        // Unticking clears less: no question.
        rule.onNode(hasText("Offers") and h.role(Role.Checkbox)).performScrollTo().performClick()
        h.waitFor(5_000, "tab removed") { Category.PROMOTIONS !in h.prefs().clearOldTabs }
        assertTrue(h.prefs().clearOldOn)
    }
}
