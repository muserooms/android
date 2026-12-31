package io.github.muserooms.phone.contacts

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** The name for a number on the call's card, from the contacts Android copied here. */
@RunWith(RobolectricTestRunner::class)
class PhoneBookTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private var told = 0
    private val book = PhoneBook(app, Handler(Looper.getMainLooper())) { told++ }
    private val asked = mutableListOf<String>()
    private var names: (String) -> String? = { null }

    init {
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor {
                val number = uri.lastPathSegment!!.also { asked += it }
                return MatrixCursor(arrayOf(PhoneLookup.DISPLAY_NAME)).apply { names(number)?.let { addRow(arrayOf(it)) } }
            }
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
        })
    }

    private fun allowed() = shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)

    @Test
    fun `without the permission nothing is looked up`() {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertEquals("", book.nameOf("090-0000-0001"))
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `a number that is known has its name, any other none`() {
        allowed()
        names = { if (it == "+81 90-0000-0001") " Hanako Yamada " else null }
        assertEquals("Hanako Yamada", book.nameOf("+81 90-0000-0001"))
        assertEquals("", book.nameOf("090-0000-0002"))
        assertEquals("a call that hides its number", "", book.nameOf(""))
        assertEquals(2, asked.size)
    }

    /** The call's card must come up all the same. */
    @Test
    fun `contacts that cannot be read leave the number`() {
        allowed()
        names = { error("broken") }
        assertEquals("", book.nameOf("090-0000-0001"))
    }

    @Test
    fun `the many changes of a copy are told once a second`() {
        book.start()
        fun change(times: Int) = repeat(times) { app.contentResolver.notifyChange(ContactsContract.AUTHORITY_URI, null) }
        fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
        change(50); pass(900)
        assertEquals(0, told)
        change(50); pass(200)
        assertEquals(1, told)
        change(1); pass(1_100)
        assertEquals(2, told)
    }
}
