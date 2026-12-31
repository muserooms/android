package io.github.muserooms.ask

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class OneQuestionTest {
    private class Door(val name: String) : OwnerQuestion<Boolean>()
    private val doors = OneQuestion<Boolean, Door>()

    @Test fun theFirstAnswerCountsAndTheQuestionGoes() = runBlocking {
        val front = Door("front")
        val asked = async(start = CoroutineStart.UNDISPATCHED) { doors.ask(front, 60_000L) }
        assertSame(front, doors.now.value)
        front.answer(true)
        front.answer(false)
        assertEquals(true, asked.await())
        assertNull(doors.now.value)
    }

    @Test fun nobodyThereIsNeitherYesNorNo() = runBlocking {
        assertNull(doors.ask(Door("front"), 1L))
        assertNull(doors.now.value)
        // Something else took the card away.
        val asked = async(start = CoroutineStart.UNDISPATCHED) { doors.ask(Door("back"), 60_000L) }
        doors.now.value!!.answer(null)
        assertNull(asked.await())
    }

    @Test fun aSecondQuestionDoesNotTakeThePlaceOfTheFirst() = runBlocking {
        val front = Door("front")
        val asked = async(start = CoroutineStart.UNDISPATCHED) { doors.ask(front, 60_000L) }
        val second = runCatching { doors.ask(Door("back"), 60_000L) }.exceptionOrNull() as CommandFailure
        assertEquals("busy", second.code)
        assertNull(doors.ask(Door("back"), 60_000L) { null })
        assertSame(front, doors.now.value)
        front.answer(false)
        assertEquals(false, asked.await())
    }

    @Test fun aMuseThatStopsAskingTakesItsQuestionAway() = runBlocking {
        val asked = async(start = CoroutineStart.UNDISPATCHED) { doors.ask(Door("front"), 60_000L) }
        asked.cancel()
        asked.join()
        assertNull(doors.now.value)
    }
}
