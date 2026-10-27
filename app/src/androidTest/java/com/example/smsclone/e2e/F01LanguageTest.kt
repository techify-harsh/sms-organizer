package com.example.smsclone.e2e

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.smsclone.ui.AppLocale
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S01 app language: Settings > General > App language, per-app locale on Android 13+, back to the phone's language. */
@RunWith(AndroidJUnit4::class)
class F01LanguageTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            target.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.getEmptyLocaleList()
        }
        h.cleanup()
    }

    @Test
    fun s01_h1_pickHindiThenThePhonesLanguage() {
        h.openSettings()
        h.menuItem("General")
        h.waitForText("App language")
        rule.onNodeWithText("App language").performClick()
        listOf("Phone's language", "English", "हिन्दी", "ગુજરાતી", "मराठी", "தமிழ்", "తెలుగు").forEach { h.waitForText(it) }
        h.assertClickablesLabelled("language dialog")
        h.screenshot("S01-language-dialog")
        rule.onNodeWithText("हिन्दी").performClick()

        // The activity comes back in Hindi on the same screen.
        h.waitFor(15_000, "hindi") { rule.onAllNodesWithText("ऐप की भाषा").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("hi", AppLocale.current(target))
        h.back(); h.back()
        h.waitFor(10_000, "hindi inbox") { rule.onAllNodes(hasText("लोग") and h.role(Role.Tab)).fetchSemanticsNodes().isNotEmpty() }
        h.waitForText("संदेश")
        h.screenshot("S01-inbox-hindi")

        h.openMenuIn("और")
        h.menuItem("सेटिंग")
        h.menuItem("सामान्य")
        rule.onNodeWithText("ऐप की भाषा").performClick()
        rule.onNodeWithText("फ़ोन की भाषा").performClick()
        h.waitFor(15_000, "english again") { rule.onAllNodesWithText("App language").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("", AppLocale.current(target))
    }

    private fun Harness.openMenuIn(moreLabel: String) = button(moreLabel).performClick()
    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithText(t: String) = onAllNodes(hasText(t))
}
