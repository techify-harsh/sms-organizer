package net.smsdesk.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.smsdesk.Graph
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.notify.SenderImage
import java.util.concurrent.ConcurrentHashMap

/**
 * A saved contact's photo for the list rows (0.4.4, Harsh: the photo showed in the chat but not outside it). Read off
 * the main thread and kept, round and at the row's size, so scrolling a list of hundreds does not read the contacts
 * again; numbers with no photo are remembered too. Like [net.smsdesk.domain.ContactResolver], a photo added meanwhile
 * shows from the next app start.
 */
object ContactPhotos {
    private val photos = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val none = ConcurrentHashMap.newKeySet<String>()

    private fun key(family: String, px: Int) = "$family@$px"

    fun cached(family: String, px: Int): ImageBitmap? = photos.get(key(family, px))

    fun knownNone(family: String, px: Int) = key(family, px) in none

    /** The photo, or null for a group, a business, a number that is not a contact, or a contact without a photo. */
    fun load(context: Context, family: String, px: Int): ImageBitmap? {
        val key = key(family, px)
        photos.get(key)?.let { return it }
        if (key in none) return null
        // Without the permission nothing is remembered, so the photos come once it is granted.
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val sender = SenderNormalizer.normalize(family)
        val photo = if (sender.isPhone && !SenderNormalizer.isGroup(family) && Graph.contacts.lookupName(sender.family) != null) Graph.contacts.photo(sender.family) else null
        if (photo == null) { none += key; return null }
        return SenderImage.bitmap(context, SenderImage.Choice(SenderImage.Kind.PHOTO, photo = photo), px).asImageBitmap().also { photos.put(key, it) }
    }
}

/** The contact's photo at [size], or null while it loads and when there is none. */
@Composable
fun rememberContactPhoto(family: String, size: Dp, enabled: Boolean = true): ImageBitmap? {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val photo by produceState(if (enabled) ContactPhotos.cached(family, px) else null, family, px, enabled) {
        if (!enabled) { value = null; return@produceState }
        if (value == null && !ContactPhotos.knownNone(family, px)) value = withContext(Dispatchers.IO) { ContactPhotos.load(context, family, px) }
    }
    return photo
}
