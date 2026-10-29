package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.Graph
import com.example.smsclone.ui.MainActivity
import com.example.smsclone.work.Retention
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** S09: auto-delete rules. */
@RunWith(AndroidJUnit4::class)
class F09RetentionTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { runBlocking { Graph.settings.setDeleteOtpAfterDays(0); Graph.settings.setDeletePromoAfterDays(0) }; h.cleanup() }

    @Test
    fun rt_h1_oldCodesGoStarredOnesStay() {
        val tenDaysAgo = System.currentTimeMillis() - 10L * 86_400_000L
        val old = h.receive("VM-TSTRTN-S", "Your OTP for login is 111222. Valid for 5 min.", at = tenDaysAgo)
        val oldStarred = h.receive("VM-TSTRTN-S", "Your OTP for login is 333444. Valid for 5 min.", at = tenDaysAgo + 1000)
        val fresh = h.receive("VM-TSTRTN-S", "Your OTP for login is 555666. Valid for 5 min.")
        runBlocking { Graph.messageActions.star(listOf(oldStarred.sms.id), true) }
        runBlocking { Graph.settings.setDeleteOtpAfterDays(7) }
        val deleted = runBlocking { Retention.run() }
        assertEquals(1, deleted)
        val left = h.providerRows("VM-TSTRTN-S").map { it.id }.toSet()
        assertTrue(old.sms.id !in left)
        assertTrue(oldStarred.sms.id in left)
        assertTrue(fresh.sms.id in left)
    }

    @Test
    fun rt_h2_rulesScreenShowsTheChoice() {
        h.openSettings()
        rule.onNodeWithText("Message rules").performScrollTo().performClick()
        h.waitForText("Delete one-time codes after")
        h.assertClickablesLabelled("message rules")
        rule.onNodeWithText("Delete one-time codes after").performClick()
        h.waitForText("30 days"); h.radio("30 days").performClick()
        h.waitFor(5_000, "saved") { h.prefs().deleteOtpAfterDays == 30 }
        h.waitForText("30 days")
        rule.onNodeWithText("Clean up now").performClick()
        h.waitForText("Delete offers after")
    }
}
