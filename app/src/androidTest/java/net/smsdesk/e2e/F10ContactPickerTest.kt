package net.smsdesk.e2e

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.HomeActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F10 with the contact picker (S22 RecipientField): search three letters, pick, chip, send. */
@RunWith(AndroidJUnit4::class)
class F10ContactPickerTest {
    @get:Rule val rule = createAndroidComposeRule<HomeActivity>()
    private lateinit var h: Harness
    private val contacts = ArrayList<Long>()

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup(); contacts.forEach { TestContacts.delete(it) } }

    @Test
    fun f10_h3_pickAContactFromThreeLettersAndSend() {
        val number = h.number("2201")
        contacts += TestContacts.add("Qixa Lal", number.removePrefix("+91"))
        val shown = SenderNormalizer.displayPhone(number)

        h.button("New message").performClick()
        h.waitForText("New message")
        // Combobox semantics: the To field is a dropdown list that says whether suggestions are open.
        rule.onNode(hasSetTextAction() and h.role(Role.DropdownList)).assertExists()
        h.textField(0).performTextInput("Qix")
        h.waitForText(shown)
        rule.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Contact suggestions shown")).assertExists()
        h.assertClickablesLabelled("compose with suggestions")
        rule.onNodeWithText(shown).performClick()

        h.waitForDescription("Remove Qixa Lal", substring = false)
        h.waitGone(shown)
        h.assertClickablesLabelled("compose with a chip")
        h.textField(1).performTextInput("Picked from contacts")
        h.button("Send").performClick()

        h.waitFor(15_000, "sent row") { h.providerRows(number).any { !it.incoming && it.body == "Picked from contacts" } }
        // The conversation opens under the contact's name, not the number.
        h.waitForText("Qixa Lal")
        h.waitForText("Picked from contacts")
    }

    @Test
    fun f10_e3_invalidNumberShowsTheHelper() {
        h.button("New message").performClick()
        h.waitForText("New message")
        h.textField(0).performTextInput("98a12")
        h.waitForText("That isn’t a number we can send to", substring = true)
    }
}

/** Seeds and removes contacts with the shell's WRITE_CONTACTS, so the app needs no extra permission. */
object TestContacts {
    private val ui get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val resolver get() = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver

    /** [photo]: JPEG or PNG bytes saved as the contact's photo. */
    fun add(name: String, number: String, photo: ByteArray? = null): Long = asShell {
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, name).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, number)
                .withValue(Phone.TYPE, Phone.TYPE_MOBILE).build(),
        )
        if (photo != null) ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
            .withValue(Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photo).build()
        ContentUris.parseId(resolver.applyBatch(ContactsContract.AUTHORITY, ops)[0].uri!!)
    }

    fun delete(rawId: Long) = asShell {
        val uri = RawContacts.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build()
        resolver.delete(uri, "${RawContacts._ID} = ?", arrayOf(rawId.toString()))
    }

    private fun <T> asShell(block: () -> T): T {
        ui.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS)
        return try { block() } finally { ui.dropShellPermissionIdentity() }
    }
}
