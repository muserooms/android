package io.github.muserooms.phone

import io.github.muserooms.FakeContext
import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CallOutTest {
    @Test
    fun severalPeopleGoBackToMuse() {
        val json = CallOut.choiceJson(listOf(Callee("Hanako", "090-0000-0001", "mobile"), Callee("Hanako", "03-0000-0001", "work")))
        assertEquals("choose", json.getString("result"))
        assertEquals(listOf("mobile", "work"), (0..1).map { json.getJSONArray("people").getJSONObject(it).getString("kind") })
        assertTrue(json.getString("note").contains("Nobody was called"))
    }

    @Test
    fun aPhoneThatCannotCallAsksNobody() {
        val phone = FakeAskedPhone().apply { problem = "The owner is on the phone already." }
        val e = assertThrows(CommandFailure::class.java) { runBlocking { CallOut.call(FakeContext(java.io.File("unused")), "Hanako", phone) } }
        assertEquals(phone.problem, e.message)
        assertEquals(null, CallOut.card.value)
        assertTrue(phone.placed.isEmpty())
    }
}
