package io.github.muserooms.phone.calls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Whose calls the Echo Show takes and makes. */
class HandsFreePhoneTest {
    private fun of(connected: List<String>, chosen: String?) = HandsFree.theirs(connected, chosen) { it }

    @Test fun `the phone the owner set, wherever it stands in the list`() =
        assertEquals("AA:02", of(listOf("AA:01", "AA:02"), "aa:02"))

    @Test fun `no other in its place`() = assertNull(of(listOf("AA:01"), "AA:02"))

    @Test fun `the first one when none is set`() {
        assertEquals("AA:01", of(listOf("AA:01", "AA:02"), null))
        assertNull(of(emptyList(), null))
    }
}
