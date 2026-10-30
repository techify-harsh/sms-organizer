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
import net.smsdesk.ui.AppIcon
import net.smsdesk.ui.HomeActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsSelected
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
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking {
            Graph.settings.setSignature(""); Graph.settings.setDefaultFolder(DefaultFolder.LAST); Graph.settings.setLastFolder("personal")
            Graph.settings.setFontSize(FontSize.NORMAL); Graph.settings.setGroupMode(GroupMode.BULK); Graph.settings.setUse24h(false); Graph.settings.setUseSystemTheme(true); Graph.settings.setTheme(ThemeName.CLASSIC)
            Graph.settings.setDayTheme(ThemeName.CLASSIC); Graph.settings.setNightTheme(ThemeName.MIDNIGHT)
            Graph.settings.setFirstRunDone(true)
        }
        AppIcon.set(rule.activity, AppIcon.TEAL)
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

    /** Teal plus three light colours, five dark themes; the old names keep their meaning ("Midnight" is Dark teal). */
    @Test
    fun th_h2_pickerListsLightAndDarkThemes() {
        runBlocking { Graph.settings.setUseSystemTheme(false); Graph.settings.setTheme(ThemeName.MIDNIGHT) }
        h.openSettings()
        rule.onNodeWithText("Theme").performScrollTo()
        h.waitForText("Dark teal")
        rule.onNodeWithText("Theme").performClick()
        h.waitForText("Apply")
        listOf("Light", "Dark").forEach { h.text(it).assertExists() }
        listOf("Teal", "Plum", "Rose", "Apricot", "Dark teal", "Graphite", "Dark indigo", "Dark purple", "Black").forEach { rule.onNode(hasText(it) and h.role(Role.RadioButton)).performScrollTo().assertExists() }
        rule.onNode(hasText("Dark teal") and h.role(Role.RadioButton)).assertIsSelected()
        h.assertClickablesLabelled("theme sheet, two lists")
    }

    /**
     * Complete black: black everywhere with white outlines, and the chosen tab and bottom section shown by a white
     * fill (not a hairline): the chosen one's pixels are mostly white, the others' mostly black.
     */
    @Test
    fun th_h3_blackShowsTheChosenTabAndSectionFilledWhite() {
        h.openSettings()
        rule.onNodeWithText("Follow the system light or dark mode").performScrollTo().performClick()
        h.waitFor(5_000, "system off") { !h.prefs().useSystemTheme }
        rule.onNodeWithText("Theme").performScrollTo().performClick()
        h.waitForText("Apply")
        rule.onNode(hasText("Black") and h.role(Role.RadioButton)).performScrollTo().performClick()
        rule.onNodeWithText("Apply").performClick()
        h.waitFor(5_000, "black") { h.prefs().theme == ThemeName.BLACK }
        h.back()
        h.waitFor(10_000, "inbox") { rule.onAllNodes(hasText("People") and h.role(Role.Tab)).fetchSemanticsNodes().isNotEmpty() }
        h.tab("People").performClick()
        rule.waitForIdle()
        h.screenshot("TH3-black-inbox")
        fun whiteShare(node: androidx.compose.ui.test.SemanticsNodeInteraction): Float {
            val img = node.captureToImage().asAndroidBitmap()
            var white = 0
            for (x in 0 until img.width) for (y in 0 until img.height) { val p = img.getPixel(x, y); if (android.graphics.Color.red(p) > 200 && android.graphics.Color.green(p) > 200 && android.graphics.Color.blue(p) > 200) white++ }
            return white.toFloat() / (img.width * img.height)
        }
        assertTrue("chosen tab filled white", whiteShare(h.tab("People")) > 0.5f)
        assertTrue("other tab black with an outline", whiteShare(h.tab("Updates")) < 0.35f)
        val messages = rule.onNode(hasText("Messages") and androidx.compose.ui.test.isSelectable(), useUnmergedTree = false)
        val reminders = rule.onNode(hasText("Reminders") and androidx.compose.ui.test.isSelectable(), useUnmergedTree = false)
        messages.assertIsSelected()
        assertTrue("chosen section has a white pill: ${whiteShare(messages)} vs ${whiteShare(reminders)}", whiteShare(messages) > whiteShare(reminders) + 0.1f)
        h.assertClickablesLabelled("black inbox")
    }

    /** Following the system: one light theme for the day and one dark theme for the night. */
    @Test
    fun th_h4_followingTheSystemPicksDayAndNight() {
        h.openSettings()
        rule.onNodeWithText("Theme").performScrollTo()
        h.waitForText("Teal · Dark teal")
        rule.onNodeWithText("Theme").performClick()
        h.waitForText("Light, by day")
        h.text("Dark, at night").assertExists()
        rule.onNode(hasText("Rose") and h.role(Role.RadioButton)).performScrollTo().performClick()
        rule.onNode(hasText("Dark purple") and h.role(Role.RadioButton)).performScrollTo().performClick()
        // One of each: picking a dark theme leaves the light pick alone.
        rule.onNode(hasText("Rose") and h.role(Role.RadioButton)).performScrollTo().assertIsSelected()
        rule.onNodeWithText("Apply").performScrollTo().performClick()
        h.waitFor(5_000, "saved") { h.prefs().dayTheme == ThemeName.ROSE && h.prefs().nightTheme == ThemeName.PURPLE }
        h.waitForText("Rose · Dark purple")
        assertTrue("the fixed theme is untouched", h.prefs().theme == ThemeName.CLASSIC)
    }

    /** Settings › Logo: the warning is shown before the switch; the chosen launcher entry is on and the other off. */
    @Test
    fun lg_h1_logoSwitchesTheLauncherEntry() {
        val pm = rule.activity.packageManager
        fun state(cls: String) = pm.getComponentEnabledSetting(android.content.ComponentName(rule.activity.packageName, cls))
        h.openSettings()
        rule.onNodeWithText("Logo").performScrollTo()
        h.waitForText("Teal")
        rule.onNodeWithText("Logo").performClick()
        h.waitForText("may be removed", substring = true)
        h.assertClickablesLabelled("logo dialog")
        h.radio("Black and white").performClick()
        rule.onNodeWithText("Apply").performClick()
        h.waitFor(5_000, "mono") { AppIcon.current(rule.activity) == AppIcon.MONO }
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state("net.smsdesk.ui.LauncherMono"))
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state("net.smsdesk.ui.MainActivity"))
        h.waitForText("Black and white")
        // The app kept running through the switch.
        rule.onNodeWithText("Logo").performClick()
        h.waitForText("may be removed", substring = true)
        h.radio("Teal").performClick()
        rule.onNodeWithText("Apply").performClick()
        h.waitFor(5_000, "teal") { AppIcon.current(rule.activity) == AppIcon.TEAL }
        assertTrue(state("net.smsdesk.ui.MainActivity") != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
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
        runBlocking { Graph.settings.setFontSize(FontSize.LARGE); Graph.settings.setGroupMode(GroupMode.CHAT); Graph.settings.setUseSystemTheme(false); Graph.settings.setTheme(ThemeName.GRAPHITE) }
        h.openSettings()
        rule.onNodeWithText("Group messaging").performScrollTo()
        h.waitForText("Chat")
        assertValueFits("Group messaging", "Chat")
        assertTrue("value narrower than title", width("Chat") < width("Group messaging"))
        rule.onNodeWithText("Theme").performScrollTo()
        assertValueFits("Theme", "Graphite")
        rule.onNodeWithText("Logo").performScrollTo()
        assertValueFits("Logo", "Teal")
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
