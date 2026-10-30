package net.smsdesk.e2e

import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.settings.ThemeName
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.HomeActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * The picture in a notification and at the top of a chat (Harsh, 29 Oct): an OTP and a stranger show the SMS Desk
 * logo, a saved contact their photo (or initial), a flagged sender a warning. Inflates the posted views and reads
 * the pixels of the picture the app put in them.
 */
@RunWith(AndroidJUnit4::class)
class F01SenderImageTest {
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()
    private lateinit var h: Harness
    private val contacts = mutableListOf<Long>()
    private val nm get() = rule.activity.getSystemService(NotificationManager::class.java)

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() {
        runBlocking { Graph.settings.setUseSystemTheme(true); Graph.settings.setTheme(ThemeName.CLASSIC) }
        h.cleanup(); contacts.forEach { TestContacts.delete(it) }
    }

    private fun post(address: String, body: String): Notification {
        val id = Graph.notifier.notifyIncoming(h.receive(address, body))
        assertNotNull("notification posted", id)
        h.waitFor(5_000, "notification listed") { nm.activeNotifications.any { it.id == id } }
        return nm.activeNotifications.first { it.id == id }.notification.also { nm.cancel(id!!) }
    }

    private fun picture(n: Notification, viewId: Int): Pair<Bitmap, CharSequence?> {
        var view: View? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { view = n.contentView.apply(rule.activity, FrameLayout(rule.activity)) }
        val image = view!!.findViewById<ImageView>(viewId)
        assertEquals("picture shown", View.VISIBLE, image.visibility)
        // Parcelled bitmaps come back as hardware bitmaps, which cannot be read pixel by pixel.
        return (image.drawable as BitmapDrawable).bitmap.copy(Bitmap.Config.ARGB_8888, false) to image.contentDescription
    }

    /** Near the top of the circle, clear of the logo's lines and of a letter. */
    private fun edge(b: Bitmap) = b.getPixel(b.width / 2, b.height / 8)
    private fun centre(b: Bitmap) = b.getPixel(b.width / 2, b.height / 2)
    private fun near(c: Int, target: Int) =
        Math.abs(Color.red(c) - Color.red(target)) < 24 && Math.abs(Color.green(c) - Color.green(target)) < 24 && Math.abs(Color.blue(c) - Color.blue(target)) < 24
    private val teal = 0xFF0B6468.toInt()

    @Test
    fun im_h1_otpShowsTheLogo() {
        val n = post(h.family("VM-SDIMG-S"), "Your OTP for login is 662211. Valid for 5 min.")
        val (b, label) = picture(n, R.id.otp_avatar)
        assertEquals("SMS Desk", label)
        assertTrue("logo's teal ground", near(edge(b), teal))
        assertTrue("logo's white line in the middle", near(centre(b), Color.WHITE))
    }

    @Test
    fun im_h2_aContactShowsTheirPhoto() {
        val number = h.number("4101")
        val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 30, 160)) }
        val bytes = ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        contacts += TestContacts.add("Meera Photo", number.removePrefix("+91"), bytes)
        val n = post(number, "Reached, see you soon")
        val (b, label) = picture(n, R.id.sms_avatar)
        assertEquals("Photo of Meera Photo", label)
        assertTrue("the photo's colour", near(centre(b), Color.rgb(200, 30, 160)))
    }

    @Test
    fun im_h3_aContactWithoutAPhotoShowsTheirInitial() {
        val number = h.number("4102")
        contacts += TestContacts.add("Kabir Nophoto", number.removePrefix("+91"))
        val n = post(number, "On my way")
        val (b, label) = picture(n, R.id.sms_avatar)
        assertEquals("Photo of Kabir Nophoto", label)
        assertTrue("teal circle", near(edge(b), teal))
    }

    @Test
    fun im_h4_aStrangerShowsTheLogo() {
        val n = post(h.number("4103"), "Hello, is this the right number?")
        val (b, label) = picture(n, R.id.sms_avatar)
        assertEquals("SMS Desk", label)
        assertTrue(near(edge(b), teal))
        assertTrue(near(centre(b), Color.WHITE))
    }

    /** A flagged sender never gets the logo: an OTP from a bare number is red, and shows a red warning. */
    @Test
    fun im_h5_aFlaggedSenderShowsAWarningNotTheLogo() {
        val n = post(h.number("4104"), "Your OTP is 551177. Do not share it with anyone.")
        val (b, label) = picture(n, R.id.otp_avatar)
        assertEquals("Warning: check this sender", label)
        assertTrue("red", near(edge(b), 0xFFB42323.toInt()))
        // The red notification without a row carries it as its large icon.
        val red = post(h.number("4105"), "Rs 9,999 credited to your a/c XX9999 by mistake, UPI ref 999999. Please return it to this number")
        assertNotNull(red.getLargeIcon())
    }

    /** The chat's header picture is the app's own: the logo for a stranger, the initial for a contact, in Teal and in Black. */
    @Test
    fun im_h6_chatHeaderShowsTheAppsOwnPicture() {
        val stranger = h.number("4106")
        h.receive(stranger, "Who is this?")
        val friend = h.number("4107")
        contacts += TestContacts.add("Asha Header", friend.removePrefix("+91"))
        h.receive(friend, "Coming over")
        for (theme in listOf(ThemeName.CLASSIC, ThemeName.BLACK)) {
            runBlocking { Graph.settings.setUseSystemTheme(false); Graph.settings.setTheme(theme) }
            h.openThread(SenderNormalizer.displayPhone(SenderNormalizer.normalize(stranger).family))
            h.waitFor(5_000, "logo in the header ($theme)") { rule.onAllNodes(hasTestTag("sender-avatar") and hasContentDescription("SMS Desk")).fetchSemanticsNodes().isNotEmpty() }
            val img = rule.onNode(hasTestTag("sender-avatar")).captureToImage().asAndroidBitmap()
            assertTrue("drawn, not empty ($theme)", near(img.getPixel(img.width / 2, img.height / 8), teal))
            h.screenshot("IM6-header-$theme")
            h.back()
            h.openThread("Asha Header")
            h.waitFor(5_000, "initial in the header ($theme)") { rule.onAllNodes(hasTestTag("sender-avatar") and hasContentDescription("Photo of Asha Header")).fetchSemanticsNodes().isNotEmpty() }
            h.back()
        }
    }

    /**
     * 0.4.4 (Harsh: the photo showed in the chat, not outside it): the chat list shows a contact's photo too. A contact
     * without a photo keeps their initial, a stranger keeps theirs; Teal and Black.
     */
    @Test
    fun im_h7_listRowsShowTheContactsPhoto() {
        val withPhoto = h.number("4111")
        val photo = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 30, 160)) }
        val bytes = ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        contacts += TestContacts.add("Meera Listphoto", withPhoto.removePrefix("+91"), bytes)
        val noPhoto = h.number("4112")
        contacts += TestContacts.add("Kabir Listinitial", noPhoto.removePrefix("+91"))
        val stranger = h.number("4113")
        val strangerName = SenderNormalizer.displayPhone(SenderNormalizer.normalize(stranger).family)
        h.receive(stranger, "Is this the plumber?")
        h.receive(noPhoto, "Reached the station")
        h.receive(withPhoto, "Lunch at one?")
        fun photoIn(name: String) = rule.onAllNodes(hasTestTag("avatar-photo") and hasAnyAncestor(hasContentDescription("$name,", substring = true)), useUnmergedTree = true)
        for (theme in listOf(ThemeName.CLASSIC, ThemeName.BLACK)) {
            runBlocking { Graph.settings.setUseSystemTheme(false); Graph.settings.setTheme(theme) }
            h.waitForDescription("Meera Listphoto,")
            h.waitFor(5_000, "photo in the row ($theme)") { photoIn("Meera Listphoto").fetchSemanticsNodes().isNotEmpty() }
            val img = photoIn("Meera Listphoto")[0].captureToImage().asAndroidBitmap()
            assertTrue("the photo's colour ($theme)", near(img.getPixel(img.width / 2, img.height / 2), Color.rgb(200, 30, 160)))
            h.waitForDescription("Kabir Listinitial,")
            h.waitForDescription("$strangerName,")
            assertTrue("no photo, the initial stays", photoIn("Kabir Listinitial").fetchSemanticsNodes().isEmpty())
            assertTrue("a stranger keeps the initial", photoIn(strangerName).fetchSemanticsNodes().isEmpty())
            h.screenshot("IM7-list-$theme")
        }
        // Selecting the row still shows the tick, not the photo.
        h.longPress(h.row("Meera Listphoto"))
        h.waitFor(5_000, "selected") { photoIn("Meera Listphoto").fetchSemanticsNodes().isEmpty() }
    }
}
