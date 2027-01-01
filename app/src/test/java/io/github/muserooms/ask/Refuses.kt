package io.github.muserooms.ask

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals

/** [read] asks the owner about [what]; they say no, and it gives nothing. */
internal fun MuseReadGate.refuses(what: MuseReads, read: suspend () -> Any?) = runBlocking {
    val told = async(Dispatchers.Default) { runCatching { read() } }
    val question = withTimeoutOrNull(5_000) { question.first { it != null } }
    assertEquals("the owner is asked", what, question?.what)
    question!!.answer(OwnerAsk.Answer.DENY)
    assertEquals("declined", (told.await().exceptionOrNull() as? CommandFailure)?.code)
}
