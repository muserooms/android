package io.github.muserooms.phone.contacts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import io.github.muserooms.state.PhoneCaller

/** The photos the owner gave the phone's contacts, copied here with them over Bluetooth. */
internal class ContactPhotos(private val context: Context) {
    /** The photo of [caller] by the number, or null. Reads files: not for the main thread. */
    fun of(caller: PhoneCaller): Bitmap? {
        if (caller.number.none(Char::isDigit) || !ContactList(context).allowed) return null
        return runCatching {
            val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(caller.number))
            val found = context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI), null, null, null)?.use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0).orEmpty() to c.getString(1)) }
            }.orEmpty()
            choose(found, caller.name)?.let { photo -> context.contentResolver.openInputStream(Uri.parse(photo))?.use(BitmapFactory::decodeStream) }
        }.getOrNull()
    }

    companion object {
        /**
         * The photo among the contacts (name to photo) that share the number: of the one the card names. When it
         * names none of them, only a photo that cannot be someone else's. One contact can come more than once.
         */
        fun choose(found: List<Pair<String, String?>>, name: String): String? {
            val named = found.filter { ContactSearch.same(it.first, name) }
            return if (named.isNotEmpty()) named.firstNotNullOfOrNull { it.second } else found.distinct().singleOrNull()?.second
        }
    }
}
