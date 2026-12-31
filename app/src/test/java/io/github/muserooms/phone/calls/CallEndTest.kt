package io.github.muserooms.phone.calls

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CallEndTest {
    /** What was done to a call and what Muse is told. */
    private fun end(call: Boolean, ringing: Boolean = false, obeys: Boolean = true): Pair<String, String> = runBlocking {
        var going = call
        var did = ""
        fun act(what: String) { did = what; if (obeys) going = false }
        val told = runCatching { CallEnd.end({ if (going) 1 else 0 }, { ringing }, { act("decline") }, { act("hang up") }).getString("result") }
            .getOrElse { (it as CommandFailure).code }
        did to told
    }

    @Test fun `a call that goes on is ended`() = assertEquals("hang up" to "ended", end(call = true))
    @Test fun `a ringing one is declined`() = assertEquals("decline" to "declined", end(call = true, ringing = true))
    @Test fun `without a call nothing is done`() = assertEquals("" to "not_found", end(call = false))
    @Test fun `Muse learns when it did not end`() = assertEquals("hang up" to "failed", end(call = true, obeys = false))

    @Test fun `one of two ends and Muse hears of the other`() = runBlocking {
        var calls = 2
        val told = CallEnd.end({ calls }, { false }, {}, { calls = 1 })
        assertEquals("ended", told.getString("result"))
        assertEquals(true, told.has("note"))
    }
}
