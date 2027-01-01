package io.github.muserooms.phone

import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import io.github.muserooms.FakeContext
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.refuses
import io.github.muserooms.assertRefused
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.contacts.Callee
import io.github.muserooms.phone.contacts.ContactList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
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
    private val scope = CoroutineScope(Dispatchers.Default)
    private val out = CallOut(scope)
    private val gate = MuseReadGate()

    @Test
    fun severalPeopleGoBackToMuse() {
        val json = out.choiceJson(listOf(Callee("Hanako", "090-0000-0001", "mobile"), Callee("Hanako", "03-0000-0001", "work")))
        assertEquals("choose", json.getString("result"))
        assertEquals(listOf("mobile", "work"), (0..1).map { json.getJSONArray("people").getJSONObject(it).getString("kind") })
        assertTrue(json.getString("note").contains("Nobody was called"))
    }

    @Test
    fun aPhoneThatCannotCallAsksNobody() {
        val phone = FakeAskedPhone().apply { problem = "The owner is on the phone already." }
        val e = assertThrows(CommandFailure::class.java) { runBlocking { out.call(gate, FakeContext(java.io.File("unused")), "Hanako", phone) } }
        assertEquals(phone.problem, e.message)
        assertEquals(null, out.card.value)
        assertTrue(phone.placed.isEmpty())
    }

    /** An Echo Show that does not have the phone's contacts: only numbers can be called. */
    private val app = object : ContextWrapper(null) {
        override fun checkSelfPermission(permission: String) = PackageManager.PERMISSION_DENIED
    }
    private val phone = FakeAskedPhone()

    @After
    fun done() = scope.cancel()

    private fun CoroutineScope.call(to: String): Deferred<Result<JSONObject>> = async { runCatching { out.call(gate, app, to, phone) } }
    private suspend fun card() = out.card.first { it != null }!!
    private fun Result<JSONObject>.refusal() = (exceptionOrNull() as? CommandFailure)?.code

    @Test
    fun `a yes calls that number, and its card stays until the phone begins`() = runBlocking {
        val call = call("090-0000-0001")
        val asked = card()
        assertEquals("090-0000-0001", asked.callee.number)
        assertFalse(asked.placing)
        // The phone's word about another call does not take the question away.
        out.begun()
        assertSame(asked, out.card.value)
        assertTrue(phone.placed.isEmpty())
        asked.answer(true)
        assertEquals("calling", call.await().getOrThrow().getString("result"))
        assertEquals(listOf("09000000001"), phone.placed)
        assertTrue(out.card.value!!.placing)
        out.begun()
        assertNull(out.card.value)
    }

    @Test
    fun `a no calls nobody`() = runBlocking {
        val call = call("090-0000-0001")
        card().answer(false)
        assertEquals("declined", call.await().refusal())
        assertTrue(phone.placed.isEmpty())
        assertNull(out.card.value)
    }

    @Test
    fun `a phone that rang while the owner was asked is not called through`() = runBlocking {
        val call = call("090-0000-0001")
        val asked = card()
        phone.problem = "The owner is on the phone already."
        asked.answer(true)
        assertEquals("unavailable", call.await().refusal())
        assertTrue(phone.placed.isEmpty())
        assertNull(out.card.value)
    }

    @Test
    fun `a second call does not take the place of the question`() = runBlocking {
        val first = call("090-0000-0001")
        val asked = card()
        assertEquals("busy", call("090-0000-0002").await().refusal())
        assertSame(asked, out.card.value)
        asked.answer(true)
        first.await()
        assertEquals(listOf("09000000001"), phone.placed)
    }

    @Test
    fun `a late yes is not for the next person`() = runBlocking {
        val first = call("090-0000-0001")
        val old = card()
        first.cancelAndJoin()
        assertNull("nobody is asked any more", out.card.value)
        val next = call("090-0000-0002")
        val asked = card()
        old.answer(true)
        asked.answer(false)
        assertEquals("declined", next.await().refusal())
        assertTrue(phone.placed.isEmpty())
    }

    @Test
    fun `whom it must not or cannot call is not even asked about`() {
        fun refused(code: String, to: String) = assertRefused(code) { runBlocking { out.call(gate, app, to, phone) } }
        for (emergency in listOf("119", "1 1 0", "911")) assertTrue(refused("unsupported", emergency).contains("iPhone"))
        for (code in listOf("*21*090#", "12", "")) refused("invalid_params", code)
        // A name needs the contacts.
        refused("unavailable", "Hanako")
        assertRefused("unavailable") { runBlocking { out.call(gate, null, "090-0000-0001", phone) } }
        assertNull(out.card.value)
        assertTrue(phone.placed.isEmpty())
    }

    private var rows = listOf(
        ContactList.Row(1, "Hanako Sample", null, "090-0000-0001", Phone.TYPE_MOBILE),
        ContactList.Row(1, "Hanako Sample", null, "03-0000-0001", Phone.TYPE_HOME),
        ContactList.Row(2, "Taro Sample", null, "090-0000-0002", Phone.TYPE_MOBILE),
    )
    private val contacts = ContactList(object : ContactList.Source {
        override val allowed = true
        override fun rows() = this@CallOutTest.rows
    })
    private fun CoroutineScope.callByName(to: String): Deferred<Result<JSONObject>> = async { runCatching { out.call(gate, app, to, phone) { contacts } } }

    @Test
    fun `one person of that name is asked about by name`() = runBlocking {
        val call = callByName("taro")
        val asked = card()
        assertEquals("Taro Sample 090-0000-0002", "${asked.callee.name} ${asked.callee.number}")
        asked.answer(true)
        call.await().getOrThrow()
        assertEquals(listOf("09000000002"), phone.placed)
    }

    @Test
    fun `a number of a contact is asked about by name`() = runBlocking {
        val call = callByName("0900000 0001")
        val asked = card()
        assertEquals("Hanako Sample", asked.callee.name)
        asked.answer(true)
        call.await().getOrThrow()
        assertEquals("the number that was asked for", listOf("09000000001"), phone.placed)
    }

    /** Muse then has to tell them apart; who they are needs the owner's yes, as with all contacts. */
    @Test
    fun `when several match nobody is called`() = runBlocking {
        gate.setAlways(MuseReads.CONTACTS, true)
        val json = callByName("Sample").await().getOrThrow()
        assertEquals("choose", json["result"])
        assertEquals(3, json.getJSONArray("people").length())
        assertEquals("the same for one person with two numbers", "choose", callByName("Hanako").await().getOrThrow()["result"])
        assertTrue(phone.placed.isEmpty())
        assertNull(out.card.value)
    }

    /** To tell them apart Muse would get their names and numbers. */
    @Test
    fun `without the owner's yes Muse does not learn who they are`() {
        val asks = MuseReadGate()
        asks.refuses(MuseReads.CONTACTS) { out.call(asks, app, "Sample", phone) { contacts } }
        assertTrue(phone.placed.isEmpty())
    }

    @Test
    fun `nobody and too many are told apart`() = runBlocking {
        assertEquals("not_found", callByName("Jiro").await().refusal())
        rows = List(9) { ContactList.Row(it.toLong(), "Sample $it", null, "090-0000-000$it", Phone.TYPE_MOBILE) }
        assertEquals("ambiguous", callByName("Sample").await().refusal())
        assertTrue(phone.placed.isEmpty())
    }
}
