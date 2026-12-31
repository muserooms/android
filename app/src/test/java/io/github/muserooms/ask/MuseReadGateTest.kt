package io.github.muserooms.ask

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MuseReadGateTest {
    @After fun forget() = MuseReadGate.forgetOwner()

    /** Asks for [what] and gives [answer]; the error's code, or null when Muse may read. */
    private fun ask(what: MuseReads, answer: OwnerAsk.Answer): String? = runBlocking {
        val asked = async(start = CoroutineStart.UNDISPATCHED) { runCatching { MuseReadGate.pass(what, "Taro") } }
        MuseReadGate.question.value?.let { assertEquals(what, it.what); assertEquals("Taro", it.detail); MuseReadGate.answer(it, answer) }
        val result = asked.await()
        assertNull(MuseReadGate.question.value)
        (result.exceptionOrNull() as CommandFailure?)?.code
    }

    @Test fun onceIsForThisTimeOnly() {
        assertNull(ask(MuseReads.CONTACTS, OwnerAsk.Answer.ONCE))
        assertEquals("declined", ask(MuseReads.CONTACTS, OwnerAsk.Answer.DENY))
    }

    @Test fun alwaysIsForThatThingOnlyAndCanBeTakenBack() {
        assertNull(ask(MuseReads.CONTACTS, OwnerAsk.Answer.ALWAYS))
        runBlocking { MuseReadGate.pass(MuseReads.CONTACTS) }
        assertEquals("declined", ask(MuseReads.NOTICES, OwnerAsk.Answer.DENY))
        MuseReadGate.setAlways(MuseReads.CONTACTS, false)
        assertEquals("declined", ask(MuseReads.CONTACTS, OwnerAsk.Answer.DENY))
    }

    @Test fun oneQuestionAtATime() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { MuseReadGate.pass(MuseReads.NOTICES) }
        assertEquals("busy", (runCatching { MuseReadGate.pass(MuseReads.CONTACTS) }.exceptionOrNull() as CommandFailure).code)
        MuseReadGate.answer(MuseReadGate.question.value!!, OwnerAsk.Answer.ONCE)
        first.await()
    }

    @Test fun aLateAnswerIsNotForTheNextQuestion() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { runCatching { MuseReadGate.pass(MuseReads.LIGHT) } }
        val old = MuseReadGate.question.value!!
        first.cancelAndJoin()  // its time is over
        val next = async(start = CoroutineStart.UNDISPATCHED) { runCatching { MuseReadGate.pass(MuseReads.NOTICES) } }
        MuseReadGate.answer(old, OwnerAsk.Answer.ALWAYS)
        yield()
        assertEquals(MuseReads.NOTICES, MuseReadGate.question.value?.what)
        assertEquals(emptySet<MuseReads>(), MuseReadGate.always.value)
        MuseReadGate.answer(MuseReadGate.question.value!!, OwnerAsk.Answer.DENY)
        assertEquals("declined", (next.await().exceptionOrNull() as CommandFailure).code)
    }
}
