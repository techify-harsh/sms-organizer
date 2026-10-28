package com.example.smsclone.e2e

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.settings.SwipeAction
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S11: tab swipe by default, row actions when turned off. */
@RunWith(AndroidJUnit4::class)
class F08SwipeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking { Graph.settings.setChangeTabsOnSwipe(true); Graph.settings.setSwipeLeft(SwipeAction.MARK_READ); Graph.settings.setSwipeRight(SwipeAction.MOVE_TO) }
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
}
