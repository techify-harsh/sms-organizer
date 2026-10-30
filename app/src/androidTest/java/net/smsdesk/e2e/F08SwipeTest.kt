package net.smsdesk.e2e

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.smsdesk.Graph
import net.smsdesk.data.settings.SwipeAction
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.HomeActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S11: tab swipe by default with hold-to-swipe on rows, row actions straight away when tab swipe is off. */
@RunWith(AndroidJUnit4::class)
class F08SwipeTest {
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking { Graph.settings.setChangeTabsOnSwipe(true); Graph.settings.setSwipeLeft(SwipeAction.MARK_READ); Graph.settings.setSwipeRight(SwipeAction.MOVE_TO); Graph.settings.setConfirmSwipeDelete(true) }
        h.cleanup()
    }

    @Test
    fun sw_h1_listSwipeChangesTheTab() {
        val number = h.number("8101")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "swipe the list")
        h.waitForDescription("$name,")
        h.row(name).performTouchInput { swipeLeft() }
        h.waitFor(5_000, "Transactions selected") { runCatching { h.tab("Transactions").assertIsSelected() }.isSuccess }
        h.rows(name).fetchSemanticsNodes().isEmpty()
        h.selectTab("People")
    }

    @Test
    fun sw_h2_rowSwipesRunTheConfiguredActions() {
        runBlocking { Graph.settings.setChangeTabsOnSwipe(false); Graph.settings.setSwipeLeft(SwipeAction.MARK_READ); Graph.settings.setSwipeRight(SwipeAction.ARCHIVE) }
        val number = h.number("8102")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "swipe the row")
        h.waitForDescription("$name, swipe the row", substring = true)
        h.waitFor(5_000, "unread") { h.thread(number)?.unreadCount == 1 }
        h.row(name).performTouchInput { swipeLeft() }
        h.waitFor(10_000, "marked read by swipe") { h.thread(number)?.unreadCount == 0 }
        h.waitForDescription("$name,")
        h.row(name).performTouchInput { swipeRight() }
        h.waitFor(10_000, "archived by swipe") { h.thread(number)?.archived == true }
        h.waitGone("$name,")
    }

    /** Tab swipe on (the default): a row held for 2 s slides right to archive, and Undo brings it back. */
    @Test
    fun sw_h3_holdThenSlideArchivesWithUndo() {
        runBlocking { Graph.settings.setSwipeRight(SwipeAction.ARCHIVE) }
        assertTrue(h.prefs().changeTabsOnSwipe)
        val number = h.number("8103")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hold and slide")
        h.waitForDescription("$name, hold and slide", substring = true)
        holdAndSlide(h.row(name), right = true)
        h.waitFor(10_000, "archived by hold-swipe") { h.thread(h.family(number))?.archived == true }
        h.waitGone("$name,")
        h.tab("People").assertIsSelected()
        h.waitForText("Chat archived")
        undo()
        h.waitFor(10_000, "back from Archived") { h.thread(h.family(number))?.archived == false }
        h.waitForDescription("$name,")
    }

    /** Swipe left to Delete asks first by default; with the dialog turned off it goes straight to the bin. Undo restores both. */
    @Test
    fun sw_h4_holdThenSlideDeletesToTheBinWithUndo() {
        runBlocking { Graph.settings.setSwipeLeft(SwipeAction.DELETE) }
        assertTrue(h.prefs().confirmSwipeDelete)
        val number = h.number("8104")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "delete me")
        h.waitForDescription("$name, delete me", substring = true)

        holdAndSlide(h.row(name), right = false)
        h.waitForText("Delete 1 chat(s)?", substring = true)
        rule.onNode(hasText("Delete") and hasClickAction()).performClick()
        h.waitFor(10_000, "deleted after the dialog") { h.thread(h.family(number)) == null && h.providerRows(h.family(number)).isEmpty() }
        h.waitForText("Chat moved to the Recycle bin")
        undo()
        h.waitFor(10_000, "restored from the bin") { h.providerRows(h.family(number)).any { it.body == "delete me" } }
        h.waitForDescription("$name, delete me", substring = true)

        runBlocking { Graph.settings.setConfirmSwipeDelete(false) }
        h.waitFor(5_000, "dialog off") { !h.prefs().confirmSwipeDelete }
        holdAndSlide(h.row(name), right = false)
        h.waitFor(10_000, "deleted with no dialog") { h.thread(h.family(number)) == null && h.providerRows(h.family(number)).isEmpty() }
        assertEquals(0, rule.onAllNodesWithText("Delete 1 chat(s)?", substring = true).fetchSemanticsNodes().size)
        h.waitForText("Chat moved to the Recycle bin")
        undo()
        h.waitFor(10_000, "restored again") { h.providerRows(h.family(number)).any { it.body == "delete me" } }
    }

    /** A hold shorter than the swipe hold still selects, on release; a quick tap still opens the chat. */
    @Test
    fun sw_h5_shortHoldSelectsOnRelease() {
        val number = h.number("8105")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "select me")
        h.waitForDescription("$name, select me", substring = true)
        h.longPress(h.row(name))
        h.waitForText("1 selected", substring = true)
        h.back()
        h.openThread(name)
        h.waitForText("select me")
    }

    /** Held still past 2 s, the row shows both actions at its sides (the phone may have touch vibration off); let go there, nothing runs. */
    @Test
    fun sw_h6_armedRowShowsBothActions() {
        runBlocking { Graph.settings.setSwipeRight(SwipeAction.ARCHIVE) }
        val number = h.number("8106")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "show the actions")
        h.waitForDescription("$name, show the actions", substring = true)
        assertEquals(0, rule.onAllNodesWithTag("armed-hint", useUnmergedTree = true).fetchSemanticsNodes().size)
        h.row(name).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(2_200)
        h.waitFor(5_000, "armed hint shown") { rule.onAllNodesWithTag("armed-hint", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        h.row(name).performTouchInput { up() }
        h.waitFor(5_000, "armed hint gone") { rule.onAllNodesWithTag("armed-hint", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
        assertEquals(false, h.thread(h.family(number))?.archived)
        assertEquals(0, rule.onAllNodesWithText("1 selected", substring = true).fetchSemanticsNodes().size)
    }

    /** A real finger drifts a little during the hold: a small diagonal drift (under the slop on each axis) still arms the row. */
    @Test
    fun sw_h7_holdWithSmallDriftStillArms() {
        runBlocking { Graph.settings.setSwipeRight(SwipeAction.ARCHIVE) }
        val number = h.number("8107")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "drift a little")
        h.waitForDescription("$name, drift a little", substring = true)
        h.row(name).performTouchInput {
            val slop = viewConfiguration.touchSlop
            down(center)
            advanceEventTime(700)
            repeat(3) { moveBy(Offset(slop * 0.3f, slop * 0.3f)); advanceEventTime(100) }
            advanceEventTime(1_200)
            val step = width * 0.6f / 12
            repeat(12) { moveBy(Offset(step, 0f)) }
            up()
        }
        h.waitFor(10_000, "archived after a drifting hold") { h.thread(h.family(number))?.archived == true }
        h.tab("People").assertIsSelected()
        undo()
        h.waitFor(10_000, "back from Archived") { h.thread(h.family(number))?.archived == false }
    }

    /** Down, held still past the 2 s hold, then slid 60% of the row's width and let go. */
    private fun holdAndSlide(row: SemanticsNodeInteraction, right: Boolean) {
        row.performTouchInput {
            down(center)
            advanceEventTime(2_100)
            val step = (if (right) width else -width) * 0.6f / 12
            repeat(12) { moveBy(Offset(step, 0f)) }
            up()
        }
    }

    private fun undo() = rule.onNodeWithText("Undo").performClick()
}
