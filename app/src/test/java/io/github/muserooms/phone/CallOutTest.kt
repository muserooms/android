package io.github.muserooms.phone

import android.content.ContextWrapper
import android.content.pm.PackageManager
import io.github.muserooms.FakeContext
import io.github.muserooms.assertRefused
import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    /** An Echo Show that does not have the phone's contacts: only numbers can be called. */
    private val app = object : ContextWrapper(null) {
        override fun checkSelfPermission(permission: String) = PackageManager.PERMISSION_DENIED
    }
    private val phone = FakeAskedPhone()

    @After
    fun takeTheCardOff() = CallOut.begun()

    private fun CoroutineScope.call(to: String): Deferred<Result<JSONObject>> = async { runCatching { CallOut.call(app, to, phone) } }
    private suspend fun card() = CallOut.card.first { it != null }!!
    private fun Result<JSONObject>.refusal() = (exceptionOrNull() as? CommandFailure)?.code

    @Test
    fun `a yes calls that number, and its card stays until the phone begins`() = runBlocking {
        val call = call("090-0000-0001")
        val asked = card()
        assertEquals("090-0000-0001", asked.callee.number)
        assertFalse(asked.placing)
        // The phone's word about another call does not take the question away.
        CallOut.begun()
        assertSame(asked, CallOut.card.value)
        assertTrue(phone.placed.isEmpty())
        CallOut.answer(asked, true)
        assertEquals("calling", call.await().getOrThrow().getString("result"))
        assertEquals(listOf("09000000001"), phone.placed)
        assertTrue(CallOut.card.value!!.placing)
        CallOut.begun()
        assertNull(CallOut.card.value)
    }

    @Test
    fun `a no calls nobody`() = runBlocking {
        val call = call("090-0000-0001")
        CallOut.answer(card(), false)
        assertEquals("declined", call.await().refusal())
        assertTrue(phone.placed.isEmpty())
        assertNull(CallOut.card.value)
    }

    @Test
    fun `a phone that rang while the owner was asked is not called through`() = runBlocking {
        val call = call("090-0000-0001")
        val asked = card()
        phone.problem = "The owner is on the phone already."
        CallOut.answer(asked, true)
        assertEquals("unavailable", call.await().refusal())
        assertTrue(phone.placed.isEmpty())
        assertNull(CallOut.card.value)
    }

    @Test
    fun `a second call does not take the place of the question`() = runBlocking {
        val first = call("090-0000-0001")
        val asked = card()
        assertEquals("busy", call("090-0000-0002").await().refusal())
        assertSame(asked, CallOut.card.value)
        CallOut.answer(asked, true)
        first.await()
        assertEquals(listOf("09000000001"), phone.placed)
    }

    @Test
    fun `a late yes is not for the next person`() = runBlocking {
        val first = call("090-0000-0001")
        val old = card()
        first.cancelAndJoin()
        assertNull("nobody is asked any more", CallOut.card.value)
        val next = call("090-0000-0002")
        val asked = card()
        CallOut.answer(old, true)
        CallOut.answer(asked, false)
        assertEquals("declined", next.await().refusal())
        assertTrue(phone.placed.isEmpty())
    }

    @Test
    fun `whom it must not or cannot call is not even asked about`() {
        fun refused(code: String, to: String) = assertRefused(code) { runBlocking { CallOut.call(app, to, phone) } }
        for (emergency in listOf("119", "1 1 0", "911")) assertTrue(refused("unsupported", emergency).contains("iPhone"))
        for (code in listOf("*21*090#", "12", "")) refused("invalid_params", code)
        // A name needs the contacts.
        refused("unavailable", "Hanako")
        assertRefused("unavailable") { runBlocking { CallOut.call(null, "090-0000-0001", phone) } }
        assertNull(CallOut.card.value)
        assertTrue(phone.placed.isEmpty())
    }
}
