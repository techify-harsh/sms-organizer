package net.smsdesk.e2e

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.smsdesk.Graph
import net.smsdesk.data.settings.FontSize
import net.smsdesk.data.settings.ThemeName
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.HomeActivity
import net.smsdesk.ui.TimeText
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * The line under each message in a chat (Harsh, 30 Oct): a sender ID is not repeated there, since the chat is that one
 * exact ID and the title shows it; a number still is. The line starts where the bubble's text starts, not at its edge.
 * A bank sender ID, a contact with a photo and a stranger, in black and classic, at normal and large text.
 */
@RunWith(AndroidJUnit4::class)
class F32ChatStampTest {
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()
    private lateinit var h: Harness
    private val contacts = mutableListOf<Long>()
    private val at = System.currentTimeMillis()
    private val clock = TimeText.clock(at)

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking { Graph.settings.setUseSystemTheme(true); Graph.settings.setTheme(ThemeName.CLASSIC); Graph.settings.setFontSize(FontSize.NORMAL) }
        h.cleanup(); contacts.forEach { TestContacts.delete(it) }
    }

    private fun look(theme: String, size: String) = runBlocking {
        Graph.settings.setUseSystemTheme(false); Graph.settings.setTheme(theme); Graph.settings.setFontSize(size)
    }

    /** Opens the chat in each look and checks the stamp under [body]: its exact words, and its left edge on the text's. */
    private fun check(name: String, label: String, body: String, stamp: String, tab: String = "People") {
        for ((theme, size) in listOf(ThemeName.BLACK to FontSize.NORMAL, ThemeName.CLASSIC to FontSize.NORMAL, ThemeName.BLACK to FontSize.LARGE, ThemeName.CLASSIC to FontSize.LARGE)) {
            look(theme, size)
            h.selectTab(tab)
            h.openThread(name)
            h.waitForText(body)
            h.screenshot("F32-$label-$theme-$size")
            val stamps = rule.onAllNodesWithText(stamp, useUnmergedTree = true)
            assertEquals("$label $theme $size: one stamp per message reads \"$stamp\"", 2, stamps.fetchSemanticsNodes().size)
            val text = rule.onAllNodesWithText(body, useUnmergedTree = true)[0].getBoundsInRoot().left
            val line = stamps[1].getBoundsInRoot().left
            assertTrue("$label $theme $size: stamp starts at $line, the text at $text", (line - text).value in -1f..1f)
            assertTrue("$label $theme $size: inside the bubble's edge", line > 20.dp)
            h.back()
        }
    }

    @Test
    fun st_h1_aSenderIdIsNotRepeatedUnderEachMessage() {
        h.receive("JM-HDFCBK-S", "Rs 120.00 spent on HDFC Bank Card XX4321 at CAFE on 30-10-26. Not you? Call 18002586161", at)
        h.receive("JM-HDFCBK-S", "Second: Rs 80.00 spent on HDFC Bank Card XX4321 at BOOKS on 30-10-26.", at)
        check("JM-HDFCBK-S", "bank", "Second: Rs 80.00 spent on HDFC Bank Card XX4321 at BOOKS on 30-10-26.", clock, tab = "Transactions")
        // The ID is still the title.
        h.openThread("JM-HDFCBK-S")
        h.waitForText("JM-HDFCBK-S")
        assertEquals("only the title names the ID", 1, rule.onAllNodesWithText("JM-HDFCBK-S", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun st_h2_aContactKeepsTheNumber() {
        val number = h.number("3201")
        val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 30, 160)) }
        val bytes = ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        contacts += TestContacts.add("Meera Stamp", number.removePrefix("+91"), bytes)
        h.receive(number, "Reached the station, see you soon", at)
        h.receive(number, "Second train is late by ten minutes", at)
        check("Meera Stamp", "contact", "Second train is late by ten minutes", "$clock   ${SenderNormalizer.normalize(number).family}")
    }

    @Test
    fun st_h3_aStrangerKeepsTheNumber() {
        val number = h.number("3202")
        h.receive(number, "Hello, is this the right number?", at)
        h.receive(number, "Second try, please reply", at)
        check(SenderNormalizer.displayPhone(number), "stranger", "Second try, please reply", "$clock   ${SenderNormalizer.normalize(number).family}")
    }
}
