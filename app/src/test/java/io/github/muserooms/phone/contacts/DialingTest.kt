package io.github.muserooms.phone.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialingTest {
    private fun contact(name: String, reading: String, vararg numbers: String) = Contact(name, reading, numbers.map { it to "mobile" })

    @Test
    fun `the digits of a number however it is written`() {
        assertEquals("09000000000", Dialing.digits("090-0000-0000"))
        assertEquals("0300000000", Dialing.digits("(03) 0000 0000"))
        assertEquals("+819000000000", Dialing.digits("+81 90-0000-0000"))
        assertEquals("09000000000", Dialing.digits("\uFF10\uFF19\uFF10-\uFF10\uFF10\uFF10\uFF10-\uFF10\uFF10\uFF10\uFF10"))
        assertEquals("117", Dialing.digits("117"))
    }

    @Test
    fun `codes and words are not dialled`() {
        listOf("*21*090#", "#31#", "12", "", "Hanako", "090+1234567", "1234567890123456").forEach { assertNull(it, Dialing.digits(it)) }
    }

    @Test
    fun `emergency numbers are left to the phone`() {
        assertTrue(Dialing.isEmergency("119"))
        assertTrue(Dialing.isEmergency(Dialing.digits("+110")!!))
        assertFalse(Dialing.isEmergency("117"))
        assertEquals(emptyList<Callee>(), Dialing.choices(listOf(contact("Fire", "", "119")), "Fire"))
    }

    @Test
    fun `each number is a choice, and the whole name wins over a part of one`() {
        val hana = contact("Hana", "", "090-0000-0001", "03-0000-0001")
        val hanako = contact("Hanako", "", "090-0000-0002")
        assertEquals(listOf("090-0000-0001", "03-0000-0001"), Dialing.choices(listOf(hana, hanako), "Hana").map { it.number })
        assertEquals(3, Dialing.choices(listOf(hana, hanako), "Han").size)
        assertEquals(1, Dialing.choices(listOf(contact("\u82B1\u5B50", "\u30CF\u30CA\u30B3", "090-0000-0003"), hana), "\u306F\u306A\u3053\u3055\u3093").size)
    }

    @Test
    fun `whose number it is, however it is written`() {
        val hana = contact("Hana", "", "03-0000-0001", "090-0000-0001")
        assertEquals(Callee("Hana", "090-0000-0001", "mobile"), Dialing.owner(listOf(hana), "09000000001"))
        assertNull(Dialing.owner(listOf(hana), "09000000002"))
    }
}
