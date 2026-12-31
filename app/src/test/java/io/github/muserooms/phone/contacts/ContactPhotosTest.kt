package io.github.muserooms.phone.contacts

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import io.github.muserooms.state.PhoneCaller
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** The caller's photo on the call's card, from the contacts Android copied here. */
@RunWith(RobolectricTestRunner::class)
class ContactPhotosTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val photos = ContactPhotos(app)
    private val caller = PhoneCaller("Hanako", number = "+81 90-0000-0001")
    private val photo = Uri.parse("content://com.android.contacts/display_photo/2")
    private val asked = mutableListOf<String>()
    private var broken = false

    @Before
    fun contacts() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor {
                asked += uri.lastPathSegment!!
                check(!broken) { "broken" }
                return MatrixCursor(arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI)).apply {
                    addRow(arrayOf("Taro", "content://com.android.contacts/display_photo/1"))
                    addRow(arrayOf("Hanako", photo.toString()))
                }
            }
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
        })
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(3, 5, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        shadowOf(app.contentResolver).registerInputStream(photo, png.toByteArray().inputStream())
    }

    @Test
    fun `the photo is found by the number`() {
        val found = photos.of(caller)!!
        assertEquals(3 to 5, found.width to found.height)
        assertEquals(listOf(caller.number), asked)
    }

    @Test
    fun `a hidden number is not looked up, nor anything without the permission`() {
        assertNull(photos.of(caller.copy(number = "")))
        shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertNull(photos.of(caller))
        assertEquals(emptyList<String>(), asked)
    }

    /** The call's card must come up all the same. */
    @Test
    fun `contacts that cannot be read leave the card without a photo`() {
        broken = true
        assertNull(photos.of(caller))
    }

    @Test
    fun `a shared number shows the photo of the one the card names`() {
        val home = listOf("Taro" to "a", "Hanako" to "b", "Jiro" to null)
        assertEquals("b", ContactPhotos.choose(home, "Hanako"))
        assertNull(ContactPhotos.choose(home, "Jiro"))
        assertNull(ContactPhotos.choose(home, "Suzuki"))
        assertEquals("a", ContactPhotos.choose(home.take(1), ""))
        assertEquals("a", ContactPhotos.choose(listOf("Taro" to "a", "Taro" to "a"), ""))
        assertNull(ContactPhotos.choose(emptyList(), "Taro"))
    }
}
