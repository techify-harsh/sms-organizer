package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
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
        h.waitForText("Google Drive")
    }
}
