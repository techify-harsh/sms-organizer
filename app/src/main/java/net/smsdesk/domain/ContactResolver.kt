package net.smsdesk.domain

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import net.smsdesk.data.sms.SenderNormalizer
import java.util.concurrent.ConcurrentHashMap

/** Phone number -> contact display name, cached. Returns null without the contacts permission. */
class ContactResolver(private val context: Context) {
    /** One phone number of one contact, as the compose autocomplete offers it. */
    data class Match(val name: String, val number: String, val e164: String)

    private val cache = ConcurrentHashMap<String, String>()
    private val misses = ConcurrentHashMap.newKeySet<String>()

    fun lookupName(e164: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        cache[e164]?.let { return it }
        if (e164 in misses) return null
        // A contact saved as "98100 12345" on a phone whose region is not India has no normalised number, so
        // PhoneLookup misses the +91 form; try the national ten digits as well.
        val national = if (e164.startsWith("+91") && e164.length == 13) e164.substring(3) else null
        val name = listOfNotNull(e164, national).firstNotNullOfOrNull { phoneLookup(it) }
        if (name != null) cache[e164] = name else misses += e164
        return name
    }

    /**
     * The saved contact's photo for this number, as a bitmap (a content URI would need the shade to hold the contacts
     * permission). Null without the permission, for a number that is not a contact, or for a contact with no photo.
     */
    fun photo(e164: String): android.graphics.Bitmap? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        if (e164 in photoMisses) return null
        val national = if (e164.startsWith("+91") && e164.length == 13) e164.substring(3) else null
        val bmp = listOfNotNull(e164, national).firstNotNullOfOrNull { number ->
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            try {
                val id = context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                    ?: return@firstNotNullOfOrNull null
                val contact = android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
                ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, contact, false)?.use { android.graphics.BitmapFactory.decodeStream(it) }
            } catch (e: SecurityException) {
                null
            }
        }
        if (bmp == null) photoMisses += e164
        return bmp
    }

    /** A contact edited meanwhile (photo added) is seen again from the next app start. */
    private val photoMisses = ConcurrentHashMap.newKeySet<String>()

    private fun phoneLookup(number: String): String? {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return try {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (e: SecurityException) {
            null
        }
    }

    /** Contacts whose name or number matches what the user typed, one row per distinct number. Empty without the permission. */
    fun search(query: String, limit: Int = 8): List<Match> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(q))
        val out = LinkedHashMap<String, Match>()
        try {
            context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, "${Phone.DISPLAY_NAME} COLLATE NOCASE ASC")?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val name = c.getString(0) ?: continue
                    val number = c.getString(1) ?: continue
                    val e164 = SenderNormalizer.e164(number)
                    if (e164 !in out) out[e164] = Match(name, number, e164)
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        }
        return out.values.toList()
    }

    fun invalidate() { cache.clear(); misses.clear() }
}
