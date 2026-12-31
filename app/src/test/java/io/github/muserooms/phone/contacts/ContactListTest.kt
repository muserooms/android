package io.github.muserooms.phone.contacts

import android.provider.ContactsContract.CommonDataKinds.Phone
import io.github.muserooms.assertRefused
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The contacts for Muse: only those it looks for, with made-up people here. */
class ContactListTest {
    private var rows: List<ContactList.Row>? = listOf(
        ContactList.Row(1, "山田花子", "やまだはなこ", "090-1234-5678", Phone.TYPE_MOBILE),
        ContactList.Row(1, "山田花子", "やまだはなこ", "03-1234-5678", Phone.TYPE_WORK_MOBILE),
        ContactList.Row(2, "Taro Sample", null, "080-1111-2222", Phone.TYPE_HOME),
        ContactList.Row(3, "No Number", null, null, Phone.TYPE_MOBILE),
    )
    private var allow = true
    private val list = ContactList(object : ContactList.Source {
        override val allowed get() = allow
        override fun rows() = this@ContactListTest.rows
    })

    @Test fun onePersonComesOnceWithAllNumbers() {
        val found = list.findJson("山田", 5)
        assertEquals(1, found["count"])
        val person = found.getJSONArray("contacts").getJSONObject(0)
        assertEquals("やまだはなこ", person["reading"])
        val numbers = person.getJSONArray("numbers")
        assertEquals(listOf("mobile", "work"), List(numbers.length()) { numbers.getJSONObject(it)["kind"] })
    }

    @Test fun noMoreThanAskedForButTheirNumberIsTold() {
        rows = List(8) { ContactList.Row(it.toLong(), "Sample $it", null, "080-0000-000$it", Phone.TYPE_OTHER) }
        val found = list.findJson("Sample", 3)
        assertEquals(8, found["count"])
        assertEquals(3, found.getJSONArray("contacts").length())
    }

    @Test fun noContactsHereIsNotTheSameAsNobodyFound() {
        rows = emptyList()
        assertTrue(assertRefused("unavailable") { list.find("山田") }.contains("Sync Contacts"))
        rows = null
        assertTrue(assertRefused("unavailable") { list.find("山田") }.contains("Try again"))
    }

    @Test fun withoutThePermissionThereAreNoNames() {
        assertTrue(list.names().containsValue("Taro Sample"))
        allow = false
        assertEquals(emptyMap<String, String>(), list.names())
    }
}
