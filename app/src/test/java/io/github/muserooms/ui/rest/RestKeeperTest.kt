package io.github.muserooms.ui.rest

import android.view.MotionEvent
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.input.TouchGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestKeeperTest {
    private val host = object : RestHost {
        override var state = homeState
        override var callAsked = false
        override var covered = false
        override var pageOpen = false
        override var pagePlays = false
        override var recordingVoice = false
        override var restMinutes: Int? = 10
        override fun setResting(on: Boolean, listens: Boolean) {
            state = state.copy(resting = on, restListens = on && listens)
        }
        override fun closePage() { pageOpen = false }
        override fun closeCovers() { covered = false }
    }
    private var now = 1_000_000L
    private val rest = RestKeeper(host) { now }
    private val touches = TouchGate(rest)
    private val resting get() = host.state.resting

    /** Lets [minutes] go by with nobody at the screen. */
    private fun wait(minutes: Int) = repeat(minutes * 60) { now += 1_000L; rest.tick() }

    /** A tap; true when it reached the screen. */
    private fun tap(): Boolean {
        val down = touches.takes(MotionEvent.ACTION_DOWN)
        val up = touches.takes(MotionEvent.ACTION_UP)
        assertEquals("a tap goes through whole or not at all", down, up)
        return !down
    }

    @Test
    fun `a screen nobody touches goes to rest and still hears Hey Muse`() {
        wait(9)
        assertFalse(resting)
        wait(1)
        assertTrue(resting && host.state.restListens)
    }

    @Test
    fun `a touch starts the time anew`() {
        wait(9)
        assertTrue(tap())
        wait(9)
        assertFalse(resting)
    }

    @Test
    fun `the owner can turn resting off`() {
        host.restMinutes = null
        wait(120)
        assertFalse(resting)
    }

    @Test
    fun `it does not rest in a conversation, a phone call, pairing, or while a wake word is recorded`() {
        val busy = listOf(
            homeState.copy(callPhase = CallPhase.LISTENING),
            homeState.copy(callFace = CallFace.Talking(PhoneCaller("Hanako"), since = 0, muted = false)),
            homeState.copy(pairingWindowOpen = true),
            homeState.copy(isPaired = false),
        )
        for (st in busy) {
            host.state = st
            wait(30)
            assertFalse("$st", resting)
        }
        host.state = homeState
        rest.used()
        host.recordingVoice = true
        wait(30)
        assertFalse(resting)
    }

    @Test
    fun `the time counts from the end of a conversation`() {
        host.state = homeState.copy(callPhase = CallPhase.SPEAKING)
        wait(30)
        host.state = homeState
        wait(9)
        assertFalse(resting)
        wait(1)
        assertTrue(resting)
    }

    @Test
    fun `a video in the browser keeps the screen on, and a page left open does not`() {
        host.pageOpen = true
        host.pagePlays = true
        wait(60)
        assertFalse(resting)
        assertTrue(host.pageOpen)
        host.pagePlays = false
        wait(1)
        assertFalse("the page goes", host.pageOpen)
        assertTrue(resting)
    }

    @Test
    fun `settings left open close first, and then it rests`() {
        host.covered = true
        wait(10)
        assertFalse(host.covered)
        wait(1)
        assertTrue(resting)
    }

    @Test
    fun `one tap on a resting screen only wakes it, the next one works`() {
        wait(10)
        assertFalse(tap())
        assertFalse(resting)
        assertTrue(tap())
        rest.toggle()
        assertFalse("after the top button too", tap())
        assertFalse(resting)
        assertTrue(tap())
    }

    @Test
    fun `a drag that wakes the screen moves nothing, down to the last bit`() {
        wait(10)
        assertTrue(touches.takes(MotionEvent.ACTION_DOWN))
        assertTrue(touches.takes(MotionEvent.ACTION_MOVE))
        assertTrue(touches.takes(MotionEvent.ACTION_CANCEL))
        assertFalse(touches.takes(MotionEvent.ACTION_DOWN))
    }

    @Test
    fun `the top button rests the home screen without listening, and wakes it`() {
        rest.toggle()
        assertTrue(resting)
        assertFalse(host.state.restListens)
        rest.toggle()
        assertFalse(resting)
    }

    @Test
    fun `the top button leaves a conversation and the setup alone`() {
        for (st in listOf(homeState.copy(callPhase = CallPhase.THINKING), homeState.copy(isPaired = false))) {
            host.state = st
            rest.toggle()
            assertFalse(resting)
        }
    }

    @Test
    fun `a page Muse opens ends the rest that came by itself, not the owner's own`() {
        wait(10)
        rest.usedAwake()
        assertFalse(resting)
        rest.toggle()
        rest.usedAwake()
        assertTrue(resting)
    }

    @Test
    fun `what goes from the screen ends no rest, and counts as use without one`() {
        wait(9)
        rest.gone()
        wait(9)
        assertFalse(resting)
        wait(1)
        assertTrue(resting)
        rest.gone()
        assertTrue(resting)
    }

    @Test
    fun `a new notice wakes the screen, and it goes back to the same rest`() {
        for (listens in listOf(false, true)) {
            host.setResting(true, listens)
            rest.notices(setOf(iPhoneNoticeId(1)))
            assertFalse(resting)
            wait(1)
            assertFalse("while the notice shows", resting)
            rest.notices(emptySet())
            assertTrue(resting)
            assertEquals(listens, host.state.restListens)
        }
    }

    @Test
    fun `a notice already seen does not wake it again`() {
        host.setResting(true)
        rest.notices(setOf(iPhoneNoticeId(1), iPhoneNoticeId(2)))
        rest.toggle()
        rest.notices(setOf(iPhoneNoticeId(2)))
        assertTrue(resting)
        rest.notices(setOf(iPhoneNoticeId(2), iPhoneNoticeId(3)))
        assertFalse(resting)
    }

    @Test
    fun `somebody who touched the screen meanwhile keeps it awake`() {
        host.setResting(true)
        rest.notices(setOf(iPhoneNoticeId(1)))
        now += 500
        assertTrue(tap())
        rest.notices(emptySet())
        assertFalse(resting)
    }

    @Test
    fun `a question wakes it, and once answered by nobody it rests again`() {
        host.setResting(true)
        rest.wakeForQuestion()
        host.covered = true
        assertFalse(resting)
        rest.restAgain()
        assertFalse("while it is open", resting)
        host.covered = false
        rest.restAgain()
        assertTrue(resting)
    }

    @Test
    fun `a question during a notice does not end the rest it was woken from`() {
        host.setResting(true)
        rest.notices(setOf(iPhoneNoticeId(1)))
        now += 5_000
        rest.wakeForQuestion()
        rest.notices(emptySet())
        assertTrue(resting)
    }

    @Test
    fun `a ringing iPhone keeps it awake until the call is over`() {
        host.setResting(true)
        rest.wakeForPhone()
        host.state = host.state.copy(callFace = CallFace.Ringing(PhoneCaller("Hanako"), canAnswer = true))
        wait(1)
        assertFalse(resting)
        host.state = host.state.copy(callFace = null)
        rest.restAgain()
        assertTrue(resting)
    }

    @Test
    fun `no question or call of Muse's is put to rest`() {
        val open = listOf<() -> Unit>(
            { host.callAsked = true },
            { host.callAsked = false; host.state = host.state.copy(museCalling = true) },
            { host.state = host.state.copy(museCalling = false, museConnecting = true) },
        )
        host.setResting(true)
        rest.wakeForPhone()
        for (one in open) {
            one()
            rest.restAgain()
            assertFalse(resting)
        }
        host.state = host.state.copy(museConnecting = false)
        rest.restAgain()
        assertTrue(resting)
    }
}
