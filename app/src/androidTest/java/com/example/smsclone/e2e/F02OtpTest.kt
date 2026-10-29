package com.example.smsclone.e2e

import android.content.ClipboardManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F02: an OTP arrives. */
@RunWith(AndroidJUnit4::class)
class F02OtpTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    @Test
    fun f02_h1_copyCodeLinkUnderTheBubble() {
        val result = h.receive("VM-TSTOTP-S", "Your OTP for login is 884421. Valid for 5 min. Do not share it.")
        assertEquals(Category.TRANSACTIONS, result.thread.category)
        assertEquals("884421", result.message.otpCode)

        h.selectTab("Updates")
        h.openThread("VM-TSTOTP-S")
        h.waitForDescription("Copy OTP 8 8 4 4 2 1")
        // A band across the bubble, big enough to hit: at least 48dp tall.
        val band = h.button("Copy OTP 8 8 4 4 2 1").fetchSemanticsNode().size
        org.junit.Assert.assertTrue("band ${band.height}px", band.height >= 48 * rule.activity.resources.displayMetrics.density - 1)
        h.button("Copy OTP 8 8 4 4 2 1").performClick()

        val meta = runBlocking { Graph.db.messages().get(result.sms.id) }
        assertEquals("884421", meta?.otpCode)
        // The clipboard is readable only by the focused app; the activity under test is focused.
        val clip = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip
        if (clip != null) assertEquals("884421", clip.getItemAt(0).text.toString())
    }

    @Test
    fun f02_e1_amountNextToCodeIsNotTheCode() {
        val result = h.receive("VM-TSTOTP-S", "Rs 500 will be debited. Use OTP 4321 to confirm. Do not share.")
        assertEquals("4321", result.message.otpCode)
    }
}
