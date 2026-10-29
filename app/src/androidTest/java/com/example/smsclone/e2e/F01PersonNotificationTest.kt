package com.example.smsclone.e2e

import android.app.Notification
import android.app.NotificationManager
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A message from a person (0.2.2, Harsh): one row with the sender, the message, and Call and Text inside the view,
 * so they show without expanding. Inflates the posted notification's own view and clicks its buttons.
 */
@RunWith(AndroidJUnit4::class)
class F01PersonNotificationTest {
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

    private fun shell(cmd: String): String =
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd).use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
        }

    @Test
    fun pn_h1_oneRowWithCallAndTextAndTheActionsWhenExpanded() {
        val number = h.number("0101")
        val name = SenderNormalizer.displayPhone(number)
        val (id, n) = post(number, "Running late, see you at 7")
        val view = inflate(n)
        assertEquals(name, view.findViewById<TextView>(R.id.sms_from).text.toString())
        assertEquals("Running late, see you at 7", view.findViewById<TextView>(R.id.sms_body).text.toString())
        assertEquals("Call shows for a phone sender", View.VISIBLE, view.findViewById<View>(R.id.sms_call).visibility)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.sms_text).visibility)
        val dp = rule.activity.resources.displayMetrics.density
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            view.measure(View.MeasureSpec.makeMeasureSpec((320 * dp).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        }
        assertTrue("row is ${view.measuredHeight / dp}dp tall", view.measuredHeight <= 50 * dp)
        assertNotNull("expanded form with the whole message", n.bigContentView)
        assertEquals(listOf("Reply", "Delete", "Mark read"), n.actions.map { it.title.toString() })
        nm.cancel(id)
    }

    @Test
    fun pn_h2_updatesKeepTheChatStyleNotification() {
        val (id, n) = post("VM-TSTUPD-S", "Your parcel is out for delivery today.")
        assertNull("only People get the custom row", n.contentView)
        nm.cancel(id)
    }

    @Test
    fun pn_h3_textOpensTheChatWithTheKeyboardThenCallOpensTheDialer() {
        val number = h.number("0103")
        val name = SenderNormalizer.displayPhone(number)
        val (id, n) = post(number, "Call me when free")
        val view = inflate(n)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { view.findViewById<View>(R.id.sms_text).performClick() }
        h.waitForDescription("Send $name", substring = false)
        h.waitFor(10_000, "message field focused") { runCatching { rule.onNode(hasSetTextAction()).assertIsFocused() }.isSuccess }

        InstrumentationRegistry.getInstrumentation().runOnMainSync { view.findViewById<View>(R.id.sms_call).performClick() }
        h.waitFor(10_000, "dialer in front") { shell("dumpsys activity activities").lineSequence().any { "topResumedActivity" in it && "dialer" in it.lowercase() } }
        shell("input keyevent 4")
        nm.cancel(id)
    }

    /** A card-due SMS: the title is the sender exactly as received; the text is our summary without the minimum due. */
    @Test
    fun pn_h4_billTitleIsTheExactSender() {
        val due = java.text.SimpleDateFormat("dd-MMM-yy", java.util.Locale.ENGLISH).format(System.currentTimeMillis() + 9 * 86_400_000L).uppercase()
        val body = "YES BANK Credit Card XX5521 statement: Total due INR 7,777.70 Min due INR 390.00 Due by $due. Pay full outstanding"
        val (id, n) = post("JX-TSTCRD-S", body)
        val extras = n.extras
        assertEquals("JX-TSTCRD-S", extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        val text = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text, text.contains("₹7,777.70") && text.contains("Card ending 5521") && !text.contains("Min due"))
        assertTrue("full SMS under the summary", extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().endsWith(body))
        nm.cancel(id)
    }
}
