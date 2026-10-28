package com.example.smsclone.e2e

import androidx.compose.ui.test.performScrollTo
import android.provider.Telephony.Sms
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ThreadMeta
import com.example.smsclone.data.sms.ProviderSms
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.domain.Ingest
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue

typealias AppRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/**
 * The Android stand-in for the Playwright helpers: seed data through the same pipeline the
 * receiver uses (provider row -> Ingest), find things by role and label, wait on Room flows,
 * and clean up every family a test touched.
 */
class Harness(val rule: AppRule) {
    private val touched = LinkedHashSet<String>()
    private val stamp = (System.currentTimeMillis() / 1000 % 1_000_000).toString().padStart(6, '0')

    init {
        // Land on the inbox's People tab whatever the device remembers: skip the first-run page, then pick the tab.
        rule.waitUntil(timeoutMillis = 15_000) {
            rule.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodes(hasText("People") and role(Role.Tab)).fetchSemanticsNodes().isNotEmpty()
        }
        // A fresh first run has two Skips: the pitch pages (S02), then the backup check (S02b).
        repeat(2) {
            if (rule.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithText("Skip").performClick()
                rule.waitUntil(timeoutMillis = 15_000) {
                    rule.onAllNodesWithText("Skip").fetchSemanticsNodes().isNotEmpty() ||
                        rule.onAllNodes(hasText("People") and role(Role.Tab)).fetchSemanticsNodes().isNotEmpty()
                }
            }
        }
        rule.waitUntil(timeoutMillis = 15_000) { rule.onAllNodes(hasText("People") and role(Role.Tab)).fetchSemanticsNodes().isNotEmpty() }
        tab("People").performClick()
        rule.waitForIdle()
    }

    /** A phone number unique to this run, so leftovers from older runs never collide. */
    fun number(tail: String): String = "+9177${stamp.take(2)}${tail.padStart(6, '0').takeLast(6)}".also { touched += SenderNormalizer.normalize(it).family }

    fun family(address: String): String = SenderNormalizer.normalize(address).family.also { touched += it }

    /** The receiver minus the radio: write the provider row and run Ingest exactly as SmsDeliverReceiver does. */
    fun receive(address: String, body: String, at: Long = System.currentTimeMillis()): Ingest.Result = runBlocking {
        family(address)
        val id = Graph.store.insertIncoming(address, body, at, at, -1) ?: error("provider refused the insert")
        Graph.ingest.ingest(id) ?: error("ingest returned nothing for $id")
    }

    fun thread(family: String): ThreadMeta? = runBlocking { Graph.db.threads().byFamily(family).firstOrNull() }
    fun threads(family: String): List<ThreadMeta> = runBlocking { Graph.db.threads().byFamily(family) }
    fun providerRows(family: String): List<ProviderSms> = runBlocking {
        Graph.store.forThreads(Graph.db.threads().byFamily(family).map { it.threadId })
    }
    fun userRule(family: String) = runBlocking { Graph.db.rules().all().firstOrNull { it.createdBy == "user" && it.pattern == family } }

    fun cleanup() = runBlocking {
        Graph.threadActions.delete(touched.toList())
        for (f in touched) Graph.db.rules().deleteUserRule(f, "family")
        touched.clear()
    }

    // ---------- waiting ----------

    fun waitFor(timeoutMs: Long = 10_000, what: String = "condition", condition: () -> Boolean) {
        try {
            rule.waitUntil(timeoutMillis = timeoutMs) { condition() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            screenshot(what)
            throw AssertionError("timed out waiting for: $what", e)
        }
    }

    /** Saves the current screen to the app's files dir; e2e/run.sh pulls them into e2e/out/shots. */
    fun screenshot(label: String) {
        runCatching {
            // The whole screen, so dialogs, sheets and menus (their own windows) are in the picture too.
            rule.waitForIdle()
            val bmp = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                ?: rule.onAllNodes(androidx.compose.ui.test.isRoot())[0].captureToImage().asAndroidBitmap()
            val dir = java.io.File(rule.activity.filesDir, "e2e-shots").apply { mkdirs() }
            val safe = label.replace(Regex("[^A-Za-z0-9._-]"), "_").take(60)
            java.io.FileOutputStream(java.io.File(dir, "${System.currentTimeMillis()}-$safe.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
        }
    }

    fun waitForText(text: String, substring: Boolean = false, timeoutMs: Long = 10_000) {
        waitFor(timeoutMs, text) { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    fun waitForDescription(text: String, substring: Boolean = true, timeoutMs: Long = 10_000) {
        waitFor(timeoutMs, text) { rule.onAllNodes(hasContentDescription(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
    }

    fun waitGone(text: String, substring: Boolean = false, timeoutMs: Long = 10_000) {
        waitFor(timeoutMs, "gone: $text") { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isEmpty() }
    }

    // ---------- finding by role and label ----------

    fun button(label: String): SemanticsNodeInteraction = rule.onNodeWithContentDescription(label)
    fun text(label: String): SemanticsNodeInteraction = rule.onNodeWithText(label)
    fun tab(label: String): SemanticsNodeInteraction = rule.onNode(hasText(label) and role(Role.Tab))
    fun radio(label: String): SemanticsNodeInteraction = rule.onNode(hasText(label) and role(Role.RadioButton))
    /** The thread row for a sender: one focusable node whose description starts with the display name. */
    fun row(name: String): SemanticsNodeInteraction = rule.onNode(hasContentDescription("$name,", substring = true) and hasClickAction())
    fun rows(name: String) = rule.onAllNodes(hasContentDescription("$name,", substring = true) and hasClickAction())
    fun textField(index: Int = 0): SemanticsNodeInteraction = rule.onAllNodes(hasSetTextAction())[index]

    fun longPress(node: SemanticsNodeInteraction) = node.performTouchInput { longClick() }

    fun openThread(name: String) { waitForDescription("$name,"); row(name).performClick() }
    fun selectTab(label: String) {
        waitFor(10_000, "tab $label") { rule.onAllNodes(hasText(label) and role(Role.Tab)).fetchSemanticsNodes().isNotEmpty() }
        runCatching { tab(label).performScrollTo() } // the chip row scrolls (its last chips start off screen); Classic's bottom bar does not
        tab(label).performClick()
    }
    fun openMenu() = button("More").performClick()
    fun menuItem(label: String) { waitForText(label); text(label).performClick() }
    /** Back after recomposition settles, so a BackHandler that just turned off does not swallow it. */
    fun openSettings() { openMenu(); menuItem("Settings"); waitForText("SMS app") }
    fun openReminders() { rule.onNodeWithText("Reminders").performClick(); waitForText("Upcoming") }
    fun scrollRemindersTo(text: String) { rule.onNode(hasTestTag("reminders-list")).performScrollToNode(hasText(text, substring = true)) }
    fun prefs() = runBlocking { Graph.settings.prefsNow() }

    fun back() {
        rule.waitForIdle()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    fun role(role: Role): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    // ---------- the axe stand-in ----------

    /** Every clickable on screen must carry text or a content description, so TalkBack can name it. */
    fun assertClickablesLabelled(screen: String) {
        // A bottom sheet or dialog is its own window with its own root: walk every root.
        val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes()
        val bad = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val clickable = n.config.getOrNull(SemanticsActions.OnClick) != null
            if (clickable) {
                val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
                val desc = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                val editable = n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
                if (text.isBlank() && desc.isBlank() && editable.isBlank() && !n.config.contains(SemanticsActions.SetText)) bad += "node ${n.id} at ${n.boundsInRoot}"
            }
            n.children.forEach { walk(it) }
        }
        roots.forEach { walk(it) }
        assertTrue("$screen: unlabelled clickables: $bad", bad.isEmpty())
    }

    companion object {
        fun typeOf(row: ProviderSms) = when (row.type) {
            Sms.MESSAGE_TYPE_SENT -> "sent"; Sms.MESSAGE_TYPE_OUTBOX -> "outbox"; Sms.MESSAGE_TYPE_FAILED -> "failed"; Sms.MESSAGE_TYPE_INBOX -> "inbox"; else -> "other"
        }
    }
}
