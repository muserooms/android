package io.github.muserooms.phone.contacts

import org.junit.Assert.assertEquals
import org.junit.Test

class CallerNumberTest {
    @Test
    fun onlyANumberIsANumber() {
        for (n in listOf("0300000000", "+81300000000", "110", "03-0000-0000", "(03) 0000 0000")) assertEquals(n, CallerNumber.real(n))
        for (n in listOf(null, "", " ", "0", "-1", "-2", "P", "anonymous", "Unavailable", "非通知")) assertEquals("", CallerNumber.real(n))
    }
}
