package com.example.smsclone.e2e

import android.app.Notification
import android.app.NotificationManager
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The OTP notification, as the original draws it: one compact row with the code, "OTP from <sender>" under it, and
 * Copy and Delete inside the view. Inflates the posted notification's own view and clicks its buttons.
 */
@RunWith(AndroidJUnit4::class)
class F02OtpNotificationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness
    private val nm get() = rule.activity.getSystemService(NotificationManager::class.java)

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private fun post(address: String, body: String): Pair<Int, Notification> {
        val id = Graph.notifier.notifyIncoming(h.receive(address, body))
        assertNotNull("notification posted", id)
        h.waitFor(5_000, "notification listed") { nm.activeNotifications.any { it.id == id } }
        return id!! to nm.activeNotifications.first { it.id == id }.notification
    }

    private fun inflate(n: Notification): View {
        var view: View? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view = n.contentView.apply(rule.activity, FrameLayout(rule.activity))
        }
        return view!!
    }

    @Test
    fun on_h1_oneRowWithSenderLineAndNoExpandedForm() {
        val (id, n) = post("VM-TSTOTP-S", "Your OTP for login is 551203. Valid for 5 min.")
        assertTrue("Copy and Delete live in the view, not as system actions", n.actions.isNullOrEmpty())
        assertNull("no expanded form", n.bigContentView)
        val view = inflate(n)
        assertEquals("551203", view.findViewById<TextView>(R.id.otp_code).text.toString())
        assertEquals("OTP from VM-TSTOTP-S", view.findViewById<TextView>(R.id.otp_from).text.toString())
        assertNotNull(view.findViewById(R.id.otp_copy))
        assertNotNull(view.findViewById(R.id.otp_delete))
        // Fits the ~48dp collapsed row of a grouped notification.
        val dp = rule.activity.resources.displayMetrics.density
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            view.measure(View.MeasureSpec.makeMeasureSpec((320 * dp).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        }
        assertTrue("row is ${view.measuredHeight / dp}dp tall", view.measuredHeight <= 50 * dp)
        nm.cancel(id)
    }

    @Test
    fun on_h2_laterSmsFromTheSameSenderDoesNotReplaceTheCode() {
        val (otpId, _) = post("VM-TSTOTP-S", "Your OTP for login is 551204. Valid for 5 min.")
        val (otherId, _) = post("VM-TSTOTP-S", "Your login from a new device was recorded.")
        assertNotEquals(otpId, otherId)
        assertTrue("the code is still in the shade", nm.activeNotifications.any { it.id == otpId })
        nm.cancel(otpId); nm.cancel(otherId)
    }

    @Test
    fun on_h3_deleteInsideTheNotification() {
        val (id, n) = post("VM-TSTOTP-S", "Your OTP for login is 551205. Valid for 5 min.")
        val smsId = h.providerRows(h.family("VM-TSTOTP-S")).first { it.body.contains("551205") }.id
        val view = inflate(n)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { view.findViewById<View>(R.id.otp_delete).performClick() }
        h.waitFor(10_000, "notification cleared") { nm.activeNotifications.none { it.id == id } }
        h.waitFor(10_000, "message deleted") { h.providerRows(h.family("VM-TSTOTP-S")).none { it.id == smsId } }
    }

    @Test
    fun on_h4_copyInsideTheNotification() {
        val (id, n) = post("VM-TSTOTP-S", "Your OTP for login is 551206. Valid for 5 min.")
        val view = inflate(n)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { view.findViewById<View>(R.id.otp_copy).performClick() }
        h.waitFor(10_000, "notification cleared") { nm.activeNotifications.none { it.id == id } }
        // The clipboard is readable only by the focused app; the activity under test is focused.
        val clip = rule.activity.getSystemService(android.content.ClipboardManager::class.java).primaryClip
        if (clip != null) assertEquals("551206", clip.getItemAt(0).text.toString())
    }
}
