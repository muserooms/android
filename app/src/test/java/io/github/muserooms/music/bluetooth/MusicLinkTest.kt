package io.github.muserooms.music.bluetooth

import android.bluetooth.BluetoothProfile
import io.github.muserooms.FakePrefs
import io.github.muserooms.music.FakeSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's music connected anew: it must never stay disconnected. */
class MusicLinkTest {
    private val steps = FakeSteps()
    private val prefs = FakePrefs()
    private val phone = "00:00:00:00:00:01"
    private val sink = object : MusicLink.Sink {
        var connected: String? = phone
        var state: Int? = BluetoothProfile.STATE_CONNECTED
        /** How many times a connect is ignored, as while Android still closes the last one. */
        var ignores = 0
        val asked = mutableListOf<String>()
        override fun phone() = connected
        override fun state(phone: String) = state
        override fun connect(phone: String) { asked += "connect"; if (ignores-- <= 0) state = BluetoothProfile.STATE_CONNECTED }
        override fun disconnect(phone: String) { asked += "disconnect"; state = BluetoothProfile.STATE_DISCONNECTED }
    }
    private var ready: MusicLink.Sink? = sink
    private fun link() = MusicLink(prefs, steps, { steps.now }) { ready }
    private var done = 0

    @Test fun itIsDisconnectedAndConnectedAgain() {
        val link = link()
        link.renew { done++ }
        assertEquals(listOf("disconnect"), sink.asked)
        assertFalse(link.ready)
        steps.pass(4_000)
        assertEquals(listOf("disconnect", "connect"), sink.asked)
        assertEquals("not before it is connected", 0, done)
        steps.pass(4_500)
        assertEquals(1, done)
        assertTrue(prefs.kept.isEmpty())
    }

    @Test fun aConnectThatIsIgnoredIsAskedAgain() {
        sink.ignores = 2
        link().renew { done++ }
        steps.pass(4_000 + 3 * 3_000 + 1_500)
        assertEquals(3, sink.asked.count { it == "connect" })
        assertEquals(1, done)
    }

    @Test fun aPhoneThatWentAwayIsNotAskedForEver() {
        sink.ignores = 1_000
        link().renew { done++ }
        steps.pass(120_000)
        assertEquals(10, sink.asked.count { it == "connect" })
        assertEquals("who waits is told", 1, done)
        assertTrue(prefs.kept.isEmpty())
    }

    @Test fun whileItConnectsItIsNotAskedAgain() {
        link().renew { done++ }
        sink.state = BluetoothProfile.STATE_CONNECTING
        steps.pass(10_000)
        assertEquals(listOf("disconnect"), sink.asked)
    }

    @Test fun notOverAndOver() {
        val link = link()
        link.renew { done++ }
        steps.pass(60_000)
        link.renew { done++ }
        assertEquals("told at once, and nothing is cut", 2, done)
        assertEquals(1, sink.asked.count { it == "disconnect" })
        steps.pass(600_000)
        assertTrue(link.ready)
    }

    @Test fun withoutAPhoneNothingIsCut() {
        sink.connected = null
        link().renew { done++ }
        ready = null
        link().renew { done++ }
        assertEquals(2, done)
        assertTrue(sink.asked.isEmpty())
    }

    @Test fun anAppStoppedInBetweenConnectsItAtTheNextStart() {
        link().renew { done++ }
        assertEquals(phone, prefs.kept["renewing"])
        // Another process: the steps of the first are gone.
        val next = FakeSteps()
        val link = MusicLink(prefs, next, { next.now }) { ready }
        ready = null
        link.recover()
        ready = sink
        link.recover()
        next.pass(5_000)
        assertEquals(listOf("disconnect", "connect"), sink.asked)
        assertTrue(prefs.kept.isEmpty())
        link.recover(); next.pass(5_000)
        assertEquals("only then", 2, sink.asked.size)
    }
}
