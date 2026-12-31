package io.github.muserooms.phone.nearby

import io.github.muserooms.music.FakeSteps
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The link that reads how near the phone is: it calls the phone seldom, and never while the radio carries sound. */
class PhoneSignalTest {
    private val steps = FakeSteps()
    private var busy = false
    private var told = 0
    private val phone = "aa:bb:cc:dd:ee:01"

    private class Opened(val phone: String, val call: Boolean, val events: PhoneSignal.Events) : PhoneSignal.Link {
        var closed = false
        var asked = 0
        var answers = true
        override fun ask(): Boolean { asked++; return answers }
        override fun close() { closed = true }
    }
    private val links = mutableListOf<Opened>()
    private var works = true
    private val signal = PhoneSignal(object : PhoneSignal.Radio {
        override fun open(phone: String, call: Boolean, events: PhoneSignal.Events): PhoneSignal.Link? {
            val link = Opened(phone, call, events)
            links += link
            return link.takeIf { works }
        }
    }, steps, { busy }, { told++ })

    private fun follow(phone: String? = this.phone, connected: Boolean = true) { signal.follow(phone, connected); steps.pass() }
    private fun answers() { links.last().events.changed(true, 0); steps.pass() }

    @Test fun itCallsForAFewSecondsAndThenWaitsForAWhile() {
        follow()
        assertEquals("AA:BB:CC:DD:EE:01", links.single().phone)
        assertTrue(links.single().call)
        steps.pass(8_000)
        assertEquals(listOf(true, false), links.map { it.call })
        assertTrue(links[0].closed)
        steps.pass(49_000)
        assertEquals(2, links.size)
        steps.pass(1_000)
        assertEquals(listOf(true, false, true), links.map { it.call })
        assertEquals("one at a time", 1, links.count { !it.closed })
    }

    @Test fun whileSoundPlaysItOnlyWaits() {
        busy = true
        follow()
        steps.pass(200_000)
        assertEquals("the same link all the time", listOf(false), links.map { it.call })
        busy = false
        steps.pass(50_000)
        assertTrue(links.last().call)
    }

    @Test fun oneThatIsUpStaysUntilThePhoneGoes() {
        follow()
        answers()
        assertTrue(signal.up)
        steps.pass(600_000)
        assertEquals(1, links.size)
        follow()
        assertEquals("the same phone again changes nothing", 1, links.size)
        follow(connected = false)
        assertTrue(links.single().closed)
        assertFalse(signal.up)
        steps.pass(600_000)
        assertEquals("nobody to look for", 1, links.size)
    }

    @Test fun aLostLinkIsOpenedAgainAfterAMoment() {
        follow()
        answers()
        links[0].events.changed(false, 8)
        steps.pass()
        assertFalse(signal.up)
        assertEquals(2, told)
        steps.pass(3_000)
        assertEquals(listOf(true, false), links.map { it.call })
    }

    @Test fun anOldLinkSaysNothingAboutTheNewOne() {
        follow()
        val old = links[0]
        steps.pass(8_000)
        old.events.changed(true, 0)
        steps.pass()
        assertFalse(signal.up)
        assertEquals(0, told)
    }

    @Test fun aRadioThatIsOffIsTriedAgain() {
        works = false
        follow()
        steps.pass(3_000)
        assertEquals(2, links.size)
        works = true
        steps.pass(3_000)
        assertEquals(3, links.size)
        steps.pass(10_000)
        assertEquals(3, links.size)
    }

    @Test fun oneReadingAnswersEveryoneWhoAsks() = runBlocking {
        follow()
        answers()
        val asks = List(2) { async(start = CoroutineStart.UNDISPATCHED) { signal.read() } }
        steps.pass()
        assertEquals(1, links.single().asked)
        links.single().events.strength(-61)
        steps.pass()
        assertEquals(listOf(-61, -61), asks.map { it.await() })
    }

    @Test fun withoutALinkThereIsNoReading() = runBlocking {
        follow()
        val away = async(start = CoroutineStart.UNDISPATCHED) { signal.read() }
        steps.pass()
        assertNull(away.await())
        answers()
        links.single().answers = false
        val refused = async(start = CoroutineStart.UNDISPATCHED) { signal.read() }
        steps.pass()
        assertNull(refused.await())
        links.single().answers = true
        // The link goes while one waits.
        val lost = async(start = CoroutineStart.UNDISPATCHED) { signal.read() }
        steps.pass()
        links.single().events.changed(false, 8)
        steps.pass()
        assertNull(lost.await())
    }

    @Test fun whoNeedsThePhoneNowHasItCalled() = runBlocking {
        busy = true
        follow()
        assertFalse(links.single().call)
        val reach = async(start = CoroutineStart.UNDISPATCHED) { signal.reach() }
        steps.pass()
        assertTrue("also while sound plays", links.last().call)
        assertFalse(reach.isCompleted)
        answers()
        reach.await()
        signal.reach()
        assertEquals("up already", 2, links.size)
    }

    @Test fun withNoPhoneSetNobodyWaits() = runBlocking {
        val reach = async(start = CoroutineStart.UNDISPATCHED) { signal.reach() }
        steps.pass()
        reach.await()
        assertTrue(links.isEmpty())
        assertTrue(signal.dump().contains("idle"))
    }
}
