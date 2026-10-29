package net.smsdesk.e2e

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.smsdesk.Graph
import net.smsdesk.data.settings.DefaultFolder
import net.smsdesk.data.settings.FontSize
import net.smsdesk.data.settings.GroupMode
import net.smsdesk.data.settings.ThemeName
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.MainActivity
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.inbox.InboxViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S26 General, S12 themes, S02b first run. */
@RunWith(AndroidJUnit4::class)
class F26SettingsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking {
            Graph.settings.setSignature(""); Graph.settings.setDefaultFolder(DefaultFolder.LAST); Graph.settings.setLastFolder("personal")
            Graph.settings.setFontSize(FontSize.NORMAL); Graph.settings.setGroupMode(GroupMode.BULK); Graph.settings.setUse24h(false); Graph.settings.setUseSystemTheme(true); Graph.settings.setTheme(ThemeName.CLASSIC)
            Graph.settings.setFirstRunDone(true)
        }
        h.cleanup()
    }

    @Test
    fun gn_h1_signatureIsAppendedToTypedMessages() {
        runBlocking { Graph.settings.setSignature("- sent from the clone") }
        val number = h.number("2601")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "hi")
        h.openThread(name)
        h.textField(0).performTextInput("With a signature")
        h.button("Send $name").performClick()
        h.waitFor(15_000, "signed") { h.providerRows(number).any { !it.incoming && it.body == "With a signature\n- sent from the clone" } }
    }

    @Test
    fun gn_h2_openOnPicksTheStartTab() {
        runBlocking { Graph.settings.setDefaultFolder("promotions") }
        val vm = InboxViewModel()
        h.waitFor(5_000, "start tab") { vm.category.value == "promotions" }
        runBlocking { Graph.settings.setDefaultFolder(DefaultFolder.LAST); Graph.settings.setLastFolder("transactions") }
        val vm2 = InboxViewModel()
        h.waitFor(5_000, "last tab") { vm2.category.value == "transactions" }
    }

    @Test
    fun gn_h3_twentyFourHourClockChangesStamps() {
        runBlocking { Graph.settings.setUse24h(true) }
        h.waitFor(5_000, "flag") { TimeText.use24h }
        val number = h.number("2603")
        val name = SenderNormalizer.displayPhone(number)
        h.receive(number, "what time is it")
        h.openThread(name)
        h.waitForText("what time is it")
        val stamps = rule.onAllNodes(androidx.compose.ui.test.hasText(":", substring = true)).fetchSemanticsNodes()
        assertTrue(stamps.isNotEmpty())
        assertTrue(TimeText.clock(System.currentTimeMillis()).matches(Regex("\\d{2}:\\d{2}")))
    }

    @Test
    fun gn_h4_generalScreenDialogs() {
        h.openSettings()
        rule.onNodeWithText("General").performScrollTo().performClick()
        h.waitForText("Signature")
        h.assertClickablesLabelled("general")
        rule.onNodeWithText("Text size").performClick()
        h.waitForText("Large"); h.radio("Large").performClick()
        h.waitFor(5_000, "font saved") { h.prefs().fontSize == FontSize.LARGE }
        rule.onNodeWithText("Signature").performClick()
        h.waitForText("Save")
        rule.onNode(hasSetTextAction()).performTextInput("- e2e")
        rule.onNodeWithText("Save").performClick()
        h.waitFor(5_000, "signature saved") { h.prefs().signature == "- e2e" }
        h.waitForText("- e2e")
    }

    @Test
    fun th_h1_themeSheetAppliesAndSystemToggleDisables() {
        h.openSettings()
        rule.onNodeWithText("Follow the system light or dark mode").performScrollTo().performClick()
        h.waitFor(5_000, "system off") { !h.prefs().useSystemTheme }
        rule.onNodeWithText("Theme").performScrollTo().performClick()
        h.waitForText("Apply")
        h.assertClickablesLabelled("theme sheet")
        h.radio("Plum").performClick()
        rule.onNodeWithText("Apply").performClick()
        h.waitFor(5_000, "plum") { h.prefs().theme == ThemeName.PLUM }
        h.waitForText("Plum")
        rule.onNodeWithText("Follow the system light or dark mode").performScrollTo().performClick()
        h.waitFor(5_000, "system on") { h.prefs().useSystemTheme }
    }

    @Test
    fun fr_h1_firstRunPageShowsOnceAndSkips() {
        runBlocking { Graph.settings.setFirstRunDone(false) }
        rule.activityRule.scenario.recreate()
        // S02: three pitch pages (trust, privacy, money) with Next and Back, then the backup check.
        h.waitForText("Know who really sent it")
        h.assertClickablesLabelled("first-run pitch page 1")
        h.screenshot("S02-pitch-1")
        rule.onNodeWithText("Next").performClick()
        h.waitForText("Stays on this phone")
        h.screenshot("S02-pitch-2")
        rule.onNodeWithText("Back").performClick()
        h.waitForText("Know who really sent it")
        rule.onNodeWithText("Next").performClick()
        h.waitForText("Stays on this phone")
        rule.onNodeWithText("Next").performClick()
        h.waitForText("Your money, from your SMS")
        h.screenshot("S02-pitch-3")
        rule.onNodeWithText("Next").performClick()
        h.waitForText("Got a backup?")
        rule.onNodeWithText("Skip").performClick()
        h.waitFor(5_000, "flag") { h.prefs().firstRunDone }
        h.waitForText("Messages")
        rule.activityRule.scenario.recreate()
        h.waitForText("Messages")
        assertEquals(0, rule.onAllNodesWithText("Got a backup?").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithText("Know who really sent it").fetchSemanticsNodes().size)
    }

    @Test
    fun fr_e1_skipOnThePitchGoesStraightToTheBackupCheck() {
        runBlocking { Graph.settings.setFirstRunDone(false) }
        rule.activityRule.scenario.recreate()
        h.waitForText("Know who really sent it")
        h.waitForDescription("Page 1 of 3")
        rule.onNodeWithText("Skip").performClick()
        h.waitForText("Got a backup?")
        assertEquals(false, h.prefs().firstRunDone)
        rule.onNodeWithText("Skip").performClick()
        h.waitFor(5_000, "flag") { h.prefs().firstRunDone }
    }

    @Test
    fun s10_wakeScreenToggleIsOffByDefaultAndSticks() {
        h.openSettings()
        h.menuItem("Notifications")
        h.waitForText("Wake the screen")
        assertEquals(false, runBlocking { Graph.settings.notifyNow().wakeScreen })
        rule.onNodeWithText("Wake the screen").performClick()
        h.waitFor(5_000, "wake on") { runBlocking { Graph.settings.notifyNow().wakeScreen } }
        h.screenshot("S10-notifications-wake")
        rule.onNodeWithText("Wake the screen").performClick()
        h.waitFor(5_000, "wake off") { !runBlocking { Graph.settings.notifyNow().wakeScreen } }
    }

    /** S07: at Large text a row's value stays short and capped, so the title keeps one line (was a word per line). */
    @Test
    fun s07_settingsValuesNeverSqueezeTheTitle() {
        runBlocking { Graph.settings.setFontSize(FontSize.LARGE); Graph.settings.setGroupMode(GroupMode.CHAT); Graph.settings.setUseSystemTheme(false) }
        h.openSettings()
        rule.onNodeWithText("Group messaging").performScrollTo()
        h.waitForText("Chat")
        assertValueFits("Group messaging", "Chat")
        assertTrue("value narrower than title", width("Chat") < width("Group messaging"))
        rule.onNodeWithText("Theme").performScrollTo()
        assertValueFits("Theme", "Classic")
        h.screenshot("S07-settings-large")
        rule.onNodeWithText("Backup & restore").performScrollTo().performClick()
        h.waitForText("Auto backup")
        assertValueFits("Auto backup", "Off")
    }

    private fun assertValueFits(title: String, value: String) {
        val node = rule.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertEquals("$title on one line", 1, layouts.first().lineCount)
        val rowWidth = rule.onRoot().fetchSemanticsNode().size.width
        assertTrue("$value capped at 40%", width(value) <= rowWidth * 0.4f + 1)
    }

    private fun width(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().size.width
}
