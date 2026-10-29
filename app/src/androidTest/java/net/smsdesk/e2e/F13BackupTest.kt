package net.smsdesk.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.smsdesk.Graph
import net.smsdesk.data.db.ReminderStatus
import net.smsdesk.domain.backup.Backup
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** F13: the backup file round-trips messages, flags, rules and quick replies. The system file picker is a manual case. */
@RunWith(AndroidJUnit4::class)
class F13BackupTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { runBlocking { Graph.quickReplies.resetToDefaults() }; h.cleanup() }

    @Test
    fun bk_h1_exportDeleteRestore() {
        val number = h.number("1301")
        val family = SenderNormalizer.normalize(number).family
        h.receive(number, "Keep this safe ☕")
        h.receive(number, "And this one")
        runBlocking {
            Graph.threadActions.pin(listOf(family), true)
            Graph.threadActions.move(listOf(family), "promotions", true)
            Graph.quickReplies.add("From the backup")
        }
        val out = ByteArrayOutputStream()
        val summary = runBlocking { Graph.backup.export(out) }
        assertTrue(summary.messages >= 2)
        val bytes = out.toByteArray()
        assertTrue(bytes.size > 100)

        runBlocking { Graph.threadActions.delete(listOf(family)); Graph.db.rules().deleteUserRule(family, "family"); Graph.quickReplies.resetToDefaults() }
        assertEquals(0, h.providerRows(number).size)

        val restored = runBlocking { Graph.backup.restore(ByteArrayInputStream(bytes)) }
        assertTrue("added ${restored.added}", restored.added >= 2)
        h.waitFor(10_000, "rows back") { h.providerRows(number).size == 2 }
        val t = h.thread(number)!!
        assertTrue(t.pinned)
        assertEquals("promotions", t.category)
        assertEquals("promotions", h.userRule(number)?.category)
        assertTrue(runBlocking { Graph.db.quickReplies().all() }.any { it.text == "From the backup" })
        // Restoring the same file again adds nothing.
        val again = runBlocking { Graph.backup.restore(ByteArrayInputStream(bytes)) }
        assertEquals(0, again.added)
        assertEquals(2, h.providerRows(number).size)
    }

    /**
     * Version 3 carries what a reinstall or a new package id would lose: a star, a binned message, settings, a scheduled
     * message, a dismissed reminder. Export, wipe each one, restore, and every one is back.
     */
    @Test
    fun bk_h4_v3CarriesStarsBinSettingsScheduledAndReminders() {
        val number = h.number("1304")
        val family = SenderNormalizer.normalize(number).family
        val keep = h.receive(number, "Star me before the move")
        val gone = h.receive(number, "Bin me before the move")
        val before = h.prefs()
        val now = System.currentTimeMillis()
        val sendAt = now + 2 * 86_400_000L
        val dismissedKey = runBlocking {
            Graph.db.messages().setStarred(listOf(keep.message.smsId), true)
            Graph.messageActions.delete(listOf(gone.message.smsId), keepInBin = true)
            Graph.settings.setTheme("rose"); Graph.settings.setSwipeLeft("archive")
            Graph.scheduledSender.schedule(number, family, "Send me after the move", sendAt)
            val r = Graph.reminders.createCustom("Dismissed before the move", null, now + 3 * 86_400_000L, null, null)
            Graph.reminders.setStatus(r.id, ReminderStatus.DISMISSED)
            r.dedupeKey
        }
        fun binRows() = runBlocking { Graph.db.bin().all().filter { it.address == number } }
        fun pendingHere() = runBlocking { Graph.db.scheduled().pending().filter { it.address == number } }
        try {
            val out = ByteArrayOutputStream()
            runBlocking { Graph.backup.export(out) }
            val json = JSONObject(out.toString())
            assertEquals(3, json.getInt("version"))
            assertEquals("rose", json.getJSONObject("settings").getString("theme"))
            assertTrue(json.getJSONObject("settings").has("swipe_left"))
            assertTrue("no device-bound keys", !json.getJSONObject("settings").has("backup_folder_uri"))

            runBlocking {
                Graph.db.messages().setStarred(listOf(keep.message.smsId), false)
                Graph.db.bin().delete(binRows().map { it.id })
                Graph.settings.setTheme(before.theme); Graph.settings.setSwipeLeft(before.swipeLeft)
                pendingHere().forEach { Graph.db.scheduled().delete(it.id) }
                Graph.db.reminders().byDedupeKey(dismissedKey)?.let { Graph.db.reminders().delete(it.id) }
            }
            assertTrue(binRows().isEmpty()); assertTrue(pendingHere().isEmpty())

            runBlocking { Graph.backup.restore(ByteArrayInputStream(out.toByteArray())) }

            assertTrue("star back", runBlocking { Graph.db.messages().get(keep.message.smsId) }!!.starred)
            assertEquals(listOf("Bin me before the move"), binRows().map { it.body })
            assertEquals("rose", h.prefs().theme)
            assertEquals("archive", h.prefs().swipeLeft)
            assertEquals(listOf(sendAt), pendingHere().map { it.sendAt })
            assertEquals(ReminderStatus.DISMISSED, runBlocking { Graph.db.reminders().byDedupeKey(dismissedKey) }?.status)

            // A second restore adds no second bin row, scheduled message or reminder.
            runBlocking { Graph.backup.restore(ByteArrayInputStream(out.toByteArray())) }
            assertEquals(1, binRows().size)
            assertEquals(1, pendingHere().size)
        } finally {
            runBlocking {
                Graph.settings.setTheme(before.theme); Graph.settings.setSwipeLeft(before.swipeLeft)
                pendingHere().forEach { Graph.scheduledSender.cancel(it.id); Graph.db.scheduled().delete(it.id) }
                Graph.db.bin().delete(binRows().map { it.id })
                Graph.db.reminders().byDedupeKey(dismissedKey)?.let { Graph.db.reminders().delete(it.id) }
            }
        }
    }

    /** A file the app wrote under its old package id restores in SMS Desk: that is how a user's data moves over. */
    @Test
    fun bk_h5_aFileFromBeforeTheRenameRestores() {
        val number = h.number("1305")
        val file = JSONObject().put("format", Backup.FORMAT_BEFORE_RENAME).put("version", 3)
            .put("messages", org.json.JSONArray().put(JSONObject().put("address", number).put("body", "Written by the old app").put("date", System.currentTimeMillis()).put("type", 1).put("read", true)))
        val restored = runBlocking { Graph.backup.restore(ByteArrayInputStream(file.toString().toByteArray())) }
        assertEquals(1, restored.added)
        h.waitFor(10_000, "row in") { h.providerRows(number).size == 1 }
    }

    @Test
    fun bk_n1_garbageIsRefused() {
        try { runBlocking { Graph.backup.restore(ByteArrayInputStream("{\"format\":\"something-else\"}".toByteArray())) }; fail("accepted a foreign file") } catch (e: IllegalStateException) { assertTrue(e.message!!.contains("not a backup")) }
        try { runBlocking { Graph.backup.restore(ByteArrayInputStream("not json at all".toByteArray())) }; fail("accepted garbage") } catch (e: Exception) { /* JSON error */ }
    }

    @Test
    fun bk_h2_screenShowsTheLastBackup() {
        runBlocking { Graph.backup.export(ByteArrayOutputStream()) }
        h.openSettings()
        rule.onNodeWithText("Backup & restore").performScrollTo().performClick()
        h.waitForText("Back up to a file")
        h.assertClickablesLabelled("backup")
        h.waitFor(5_000, "last backup shown") { rule.onAllNodesWithText("Last backup: Never").fetchSemanticsNodes().isEmpty() }
        // No Google Drive row until Drive backup exists: the app has no internet permission.
        assertEquals(0, rule.onAllNodesWithText("Google Drive").fetchSemanticsNodes().size)
    }
}
