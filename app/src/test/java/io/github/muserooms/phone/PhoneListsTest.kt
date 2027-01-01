package io.github.muserooms.phone

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CallLog
import android.provider.CallLog.Calls
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.refuses
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.calls.PastCall
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** The calls and contacts Android copied from the phone, as Muse gets them once the owner allowed it. */
@RunWith(RobolectricTestRunner::class)
class PhoneListsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val notices = PhoneNotices({ app }) { null }
    private val calls = mutableListOf<Array<Any?>>()
    private val contacts = mutableListOf<Array<Any?>>()

    private class Table(private val rows: List<Array<Any?>>) : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor =
            MatrixCursor(columns).apply { rows.forEach(::addRow) }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    private val gate = MuseReadGate()

    @Before
    fun copied() {
        ShadowContentResolver.registerProviderInternal(CallLog.AUTHORITY, Table(calls))
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Table(contacts))
        contacts += arrayOf(1L, "Hanako Yamada", null, "090-0000-0001", Phone.TYPE_MOBILE)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG)
        for (what in listOf(MuseReads.CALLS, MuseReads.CONTACTS)) gate.setAlways(what, true)
    }

    private fun call(minutesAgo: Long, type: Int, number: String?) { calls += arrayOf(System.currentTimeMillis() - minutesAgo * 60_000, type, number) }
    private fun history(kind: PastCall.Kind? = null, query: String = "") = runBlocking { PhoneLists.calls(gate, app, notices, kind, query, 20) }
    private fun JSONObject.each(key: String) = getJSONArray("calls").let { a -> List(a.length()) { a.getJSONObject(it).optString(key) } }

    @Test
    fun `calls come newest first, with the names of the contacts`() {
        call(300, Calls.OUTGOING_TYPE, "090-0000-0001")
        call(100, Calls.MISSED_TYPE, "090-0000-0002")
        call(200, Calls.INCOMING_TYPE, null)
        call(400, Calls.REJECTED_TYPE, "090-0000-0001")
        call(500, Calls.VOICEMAIL_TYPE, "090-0000-0001")
        val all = history()
        assertEquals(listOf("missed", "answered", "outgoing", "missed", "unknown"), all.each("kind"))
        assertEquals(listOf("", "", "Hanako Yamada", "Hanako Yamada", "Hanako Yamada"), all.each("name"))
        assertFalse(all.has("note"))
        assertEquals(2, history(PastCall.Kind.MISSED).getInt("total"))
        assertEquals(listOf("missed"), history(PastCall.Kind.MISSED, "Hanako").each("kind"))
    }

    /** Else Muse would say that nobody called. */
    @Test
    fun `until the list is copied Muse is told that it is not the whole history`() {
        assertTrue(history().getString("note").contains("Not the whole history"))
    }

    @Test
    fun `a contact is found with all it needs to tell the numbers apart`() {
        contacts += arrayOf(1L, "Hanako Yamada", null, "03-0000-0001", Phone.TYPE_WORK)
        contacts += arrayOf(2L, "Taro Sample", null, "090-0000-0003", Phone.TYPE_MOBILE)
        val found = runBlocking { PhoneLists.contacts(gate, app, "Hanako") }
        assertEquals(1, found.getInt("count"))
        val numbers = found.getJSONArray("contacts").getJSONObject(0).getJSONArray("numbers")
        assertEquals(listOf("mobile", "work"), List(numbers.length()) { numbers.getJSONObject(it).getString("kind") })
    }

    @Test
    fun `without the owner's yes Muse gets neither calls nor contacts`() {
        call(5, CallLog.Calls.MISSED_TYPE, "090-0000-0001")
        val asks = MuseReadGate()
        asks.refuses(MuseReads.CALLS) { PhoneLists.calls(asks, app, notices, null, "", 20) }
        asks.refuses(MuseReads.CONTACTS) { PhoneLists.contacts(asks, app, "Hanako") }
    }
}
