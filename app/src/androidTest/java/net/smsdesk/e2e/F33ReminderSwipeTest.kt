package net.smsdesk.e2e

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.smsdesk.Graph
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.ReminderStatus
import net.smsdesk.data.db.ReminderType
import net.smsdesk.data.settings.FontSize
import net.smsdesk.data.settings.ThemeName
import net.smsdesk.ui.HomeActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/**
 * 0.4.4 (Harsh, 30 Oct): compact reminder cards, one line per button label even at Large text, and a swipe on each:
 * right = Done, left = Remind again (a menu of times), both with Undo.
 */
@RunWith(AndroidJUnit4::class)
class F33ReminderSwipeTest {
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()
    private lateinit var h: Harness
    private val made = ArrayList<Long>()
    private val tag = (System.currentTimeMillis() % 100000).toString()

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking {
            made.forEach { Graph.reminders.setStatus(it, ReminderStatus.DISMISSED); Graph.db.reminders().delete(it) }
            Graph.settings.setFontSize(FontSize.NORMAL); Graph.settings.setUseSystemTheme(true); Graph.settings.setTheme(ThemeName.CLASSIC)
        }
        h.cleanup()
    }

    /** A bill card as the parser makes one: its own due date, an amount, a link button. */
    private fun bill(title: String, action: String = "Pay"): Reminder = runBlocking {
        val now = System.currentTimeMillis()
        val id = Graph.db.reminders().upsert(
            Reminder(
                type = ReminderType.BILL, title = title, subtitle = "Account ending 4471", amountPaise = 1_234_500L,
                dueAt = now + 5 * 86_400_000L, actionLabel = action, actionUrl = "https://example.com/pay",
                dedupeKey = "test:$title", createdAt = now, updatedAt = now,
            ),
        )
        made += id
        Graph.db.reminders().get(id)!!.also { Graph.scheduler.schedule(it) }
    }

    private fun custom(title: String): Reminder = runBlocking {
        Graph.reminders.createCustom(title, "Gate 2", System.currentTimeMillis() + 2 * 3_600_000L, null, null).also { made += it.id }
    }

    private fun get(id: Long) = runBlocking { Graph.db.reminders().get(id)!! }
    private fun card(title: String) = rule.onNode(hasTestTag("reminder-card") and hasText(title, substring = true))

    private fun show(title: String) {
        // Right after a theme or text-size change the window redraws; a tap then can fail to land, so try again.
        rule.waitForIdle()
        if (rule.onAllNodesWithText("Upcoming").fetchSemanticsNodes().isEmpty()) {
            for (attempt in 1..3) {
                if (runCatching { h.openReminders() }.isSuccess) break
                if (attempt == 3) { h.screenshot("RS-open-failed"); h.openReminders() }
                Thread.sleep(500)
            }
        }
        h.waitFor(10_000, "card $title") { runCatching { h.scrollRemindersTo(title) }.isSuccess }
        h.waitForText(title, substring = true)
    }

    /** How many lines a label inside the card is laid out on. */
    private fun lines(title: String, label: String): Int {
        val box = card(title).fetchSemanticsNode().boundsInRoot
        val node = rule.onAllNodes(hasText(label), useUnmergedTree = true).fetchSemanticsNodes()
            .first { box.contains(it.boundsInRoot.center) && it.config.contains(SemanticsActions.GetTextLayoutResult) }
        val out = ArrayList<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out.first().lineCount
    }

    @Test
    fun rs_h1_swipeRightMarksDoneWithUndo() {
        val title = "Water the plants $tag"
        val r = custom(title)
        show(title)
        card(title).performTouchInput { swipeRight() }
        h.waitFor(5_000, "done") { get(r.id).status == ReminderStatus.DONE }
        h.waitForText("Marked as done")
        rule.onNodeWithText("Undo").performClick()
        h.waitFor(5_000, "back to active") { get(r.id).status == ReminderStatus.ACTIVE }
        h.scrollRemindersTo(title)
        card(title).assertIsDisplayed()
        // Back in place, not left slid out.
        h.waitFor(5_000, "card in place") { card(title).fetchSemanticsNode().boundsInRoot.left < 4f }
    }

    @Test
    fun rs_h2_swipeLeftRemindsABillAgainWithUndo() {
        val title = "Broadband bill $tag"
        val r = bill(title)
        show(title)
        card(title).performTouchInput { swipeLeft() }
        h.waitForText("In 1 hour")
        h.waitForText("Tomorrow morning", substring = true)
        h.waitForText("Pick a date and time")
        h.assertClickablesLabelled("remind again sheet")
        val before = System.currentTimeMillis()
        rule.onNodeWithText("In 1 hour").performClick()
        h.waitFor(5_000, "remind again saved") { get(r.id).scheduledAt != null }
        val saved = get(r.id)
        assertTrue("about an hour from now", saved.scheduledAt!! in before + 3_590_000L..System.currentTimeMillis() + 3_610_000L)
        assertEquals("a bill keeps its due date", r.dueAt, saved.dueAt)
        assertEquals("the alarm is armed for it", saved.scheduledAt, Graph.scheduler.againAt(saved))
        assertEquals(ReminderStatus.ACTIVE, saved.status)
        h.waitForText("Will remind you again", substring = true)
        h.waitFor(5_000, "line on the card") { rule.onAllNodes(hasTestTag("reminder-card") and hasText(title, substring = true) and hasText("Remind again", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_000); h.screenshot("RS2-remind-again-line")
        rule.onNodeWithText("Undo").performClick()
        h.waitFor(5_000, "undone") { get(r.id).scheduledAt == null }
    }

    @Test
    fun rs_h3_swipeLeftMovesATypedInReminder() {
        val title = "Call the plumber $tag"
        val r = custom(title)
        show(title)
        card(title).performTouchInput { swipeLeft() }
        h.waitForText("Tomorrow morning", substring = true)
        rule.onNodeWithText("Tomorrow morning", substring = true).performClick()
        val nine = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        h.waitFor(5_000, "moved") { get(r.id).scheduledAt == nine }
        assertEquals("its date moves with it", nine, get(r.id).dueAt)
        rule.onNodeWithText("Undo").performClick()
        h.waitFor(5_000, "undone") { get(r.id).scheduledAt == r.scheduledAt }
        assertEquals(r.dueAt, get(r.id).dueAt)
    }

    /** Swiping left and closing the menu changes nothing. */
    @Test
    fun rs_e1_closingTheMenuKeepsTheCard() {
        val title = "Renew the pass $tag"
        val r = bill(title)
        show(title)
        card(title).performTouchInput { swipeLeft() }
        h.waitForText("In 1 hour")
        // The system back, which the sheet's own window takes (the activity's back would close the screen).
        rule.waitForIdle()
        androidx.test.espresso.Espresso.pressBack()
        h.waitGone("In 1 hour")
        assertNull(get(r.id).scheduledAt)
        assertEquals(ReminderStatus.ACTIVE, get(r.id).status)
        h.waitFor(5_000, "card in place") { card(title).fetchSemanticsNode().boundsInRoot.left < 4f }
    }

    /** Large text, every label on one line, the card about half its old height; Teal and Black. */
    @Test
    fun rs_h4_compactCardAtLargeText() {
        val title = "Electricity bill $tag"
        bill(title, action = "Pay now")
        val mine = "Pick up the parcel $tag"
        custom(mine)
        for (theme in listOf(ThemeName.CLASSIC, ThemeName.BLACK)) {
            for (size in listOf(FontSize.NORMAL, FontSize.LARGE)) {
                runBlocking { Graph.settings.setUseSystemTheme(false); Graph.settings.setTheme(theme); Graph.settings.setFontSize(size) }
                show(title)
                rule.waitForIdle()
                assertEquals("Pay now on one line ($theme, $size)", 1, lines(title, "Pay now"))
                assertEquals("Done on one line ($theme, $size)", 1, lines(title, "Done"))
                h.scrollRemindersTo(mine)
                assertEquals("Done on one line, custom ($theme, $size)", 1, lines(mine, "Done"))
                h.scrollRemindersTo(title)
                val height = card(title).fetchSemanticsNode().boundsInRoot.height / rule.activity.resources.displayMetrics.density
                assertTrue("compact: ${height}dp ($theme, $size)", height < 140f)
                h.screenshot("RS4-compact-$theme-$size")
            }
        }
    }
}
