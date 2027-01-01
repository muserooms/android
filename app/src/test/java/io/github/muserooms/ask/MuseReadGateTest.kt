package io.github.muserooms.ask

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MuseReadGateTest {
    private val gate = MuseReadGate()

    /** Asks for [what] and gives [answer]; the error's code, or null when Muse may read. */
    private fun ask(what: MuseReads, answer: OwnerAsk.Answer): String? = runBlocking {
        val asked = async(start = CoroutineStart.UNDISPATCHED) { runCatching { gate.pass(what, "Taro") } }
        gate.question.value?.let { assertEquals(what, it.what); assertEquals("Taro", it.detail); it.answer(answer) }
        val result = asked.await()
        assertNull(gate.question.value)
        (result.exceptionOrNull() as CommandFailure?)?.code
    }

    @Test fun onceIsForThisTimeOnly() {
        assertNull(ask(MuseReads.CONTACTS, OwnerAsk.Answer.ONCE))
        assertEquals("declined", ask(MuseReads.CONTACTS, OwnerAsk.Answer.DENY))
    }

    @Test fun alwaysIsForThatThingOnlyAndCanBeTakenBack() {
        assertNull(ask(MuseReads.CONTACTS, OwnerAsk.Answer.ALWAYS))
        runBlocking { gate.pass(MuseReads.CONTACTS) }
        assertEquals("declined", ask(MuseReads.NOTICES, OwnerAsk.Answer.DENY))
        gate.setAlways(MuseReads.CONTACTS, false)
        assertEquals("declined", ask(MuseReads.CONTACTS, OwnerAsk.Answer.DENY))
    }

    @Test fun oneQuestionAtATime() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { gate.pass(MuseReads.NOTICES) }
        assertEquals("busy", (runCatching { gate.pass(MuseReads.CONTACTS) }.exceptionOrNull() as CommandFailure).code)
        gate.question.value!!.answer(OwnerAsk.Answer.ONCE)
        first.await()
    }

    @Test fun aLateAnswerIsNotForTheNextQuestion() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { runCatching { gate.pass(MuseReads.LIGHT) } }
        val old = gate.question.value!!
        first.cancelAndJoin()  // its time is over
        val next = async(start = CoroutineStart.UNDISPATCHED) { runCatching { gate.pass(MuseReads.NOTICES) } }
        old.answer(OwnerAsk.Answer.ALWAYS)
        yield()
        assertEquals(MuseReads.NOTICES, gate.question.value?.what)
        assertEquals(emptySet<MuseReads>(), gate.always.value)
        gate.question.value!!.answer(OwnerAsk.Answer.DENY)
        assertEquals("declined", (next.await().exceptionOrNull() as CommandFailure).code)
    }
}
