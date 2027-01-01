package io.github.muserooms.phone.calls

import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallFacesTest {
    private var now = 1_000L
    private val steps = mutableListOf<Pair<Long, () -> Unit>>()
    private val shown = mutableListOf<CallFace?>()
    private val faces = CallFaces({ now }, { ms, step -> steps += now + ms to step }, { shown += it })
    private val hanako = PhoneCaller("Hanako", "Tokyo")
    private val idle = HandsFreeState(connected = true)
    private val talking = idle.copy(active = true, soundHere = true)

    private fun pass(ms: Long) {
        val end = now + ms
        while (true) {
            val next = steps.filter { it.first <= end }.minByOrNull { it.first } ?: break
            steps -= next
            now = next.first
            next.second()
        }
        now = end
    }

    private val answered = AnsweredRing()
    private var noticed = PhoneCalls()
    private var atLine = HandsFreeState()
    private var muted = false
    private fun both() = faces.follow(answered.without(noticed, atLine), atLine, muted)
    private fun line(state: HandsFreeState, muted: Boolean = false) { atLine = state; this.muted = muted; both() }
    private fun phone(calls: PhoneCalls) { noticed = calls; both() }
    private fun ring(who: PhoneCaller? = hanako) = phone(PhoneCalls(who))

    @Test
    fun aNameThatComesDuringTheRingIsShown() {
        val rings = idle.copy(ringing = true, number = "03-0000-0001")
        line(rings)
        assertEquals("", (shown.last() as CallFace.Ringing).caller.name)
        line(rings.copy(name = "Hanako"))
        assertEquals("Hanako", (shown.last() as CallFace.Ringing).caller.name)
    }

    @Test
    fun aCallFromRingToEnd() {
        line(idle)
        ring()
        assertEquals(CallFace.Ringing(hanako, canAnswer = true), shown.last())
        line(idle.copy(ringing = true, soundHere = true))
        now = 5_000
        line(talking)
        phone(PhoneCalls(talking = true))
        assertEquals(CallFace.Talking(hanako, 5_000, false), shown.last())
        line(talking, muted = true)
        assertEquals(CallFace.Talking(hanako, 5_000, true), shown.last())
        pass(60_000)
        line(talking.copy(soundHere = false))  // first the sound goes, then the call
        pass(100)
        line(idle)
        phone(PhoneCalls())
        assertEquals(CallFace.Ended(hanako, 60_100), shown.last())
        pass(CallFaces.ENDED_MS)
        assertNull(shown.last())
        assertEquals(5, shown.size)
    }

    @Test
    fun withoutHandsFreeTheCardOnlyTells() {
        ring()
        assertEquals(CallFace.Ringing(hanako, canAnswer = false), shown.last())
        phone(PhoneCalls(talking = true))
        assertNull(shown.last())
    }

    @Test
    fun answeredOnThePhoneTheCardGoes() {
        line(idle)
        ring()
        line(idle.copy(active = true))
        assertNull(shown.last())
        line(idle)  // the notice of the ring is still there
        assertNull(shown.last())
        assertEquals(2, shown.size)
        ring(null)
        ring()
        assertEquals(CallFace.Ringing(hanako, canAnswer = true), shown.last())
    }

    @Test
    fun aLateNoticeDoesNotRingAgainAfterTheCall() {
        line(idle)
        ring()
        line(talking)
        line(idle)
        pass(CallFaces.ENDED_MS)
        assertNull(shown.last())
    }

    @Test
    fun movedToThePhoneAndBack() {
        line(idle)
        ring()
        line(talking)
        pass(10_000)
        line(talking.copy(soundHere = false))
        pass(CallFaces.LEAVE_MS)
        assertNull(shown.last())
        pass(5_000)
        line(talking)
        assertEquals(CallFace.Talking(hanako, 1_000, false), shown.last())
    }

    @Test
    fun aSecondCallLeavesTheFirstOnScreen() {
        line(idle)
        ring()
        line(talking)
        val first = shown.last()
        ring(PhoneCaller("Taro"))
        assertEquals(first, shown.last())
    }

    @Test
    fun aNewCallWaitsForTheEndOfTheLast() {
        line(idle)
        ring()
        line(talking)
        line(idle)
        ring(PhoneCaller("Taro"))
        assertEquals(CallFace.Ended(hanako, 0), shown.last())
        pass(CallFaces.ENDED_MS)
        assertEquals("Taro", shown.last()?.caller?.name)
    }

    @Test
    fun aCallWithoutANoticeStillRingsAndForgetsTheLastName() {
        line(idle)
        ring()
        ring(null)
        line(idle.copy(ringing = true))
        assertNull(shown.last())
        pass(CallFaces.WHO_MS)
        assertEquals(CallFace.Ringing(PhoneCaller(""), canAnswer = true), shown.last())
    }

    @Test
    fun theCardWaitsAMomentToSayWhoCalls() {
        line(idle.copy(ringing = true))
        pass(300)
        line(idle.copy(ringing = true, number = "03-0000-0000"))
        assertEquals(listOf(PhoneCaller("", number = "03-0000-0000")), shown.map { it?.caller })
        pass(CallFaces.WHO_MS)
        assertEquals(1, shown.size)
    }

    @Test
    fun theNumberComesFromTheHandsFreeLine() {
        line(idle)
        ring()
        line(idle.copy(ringing = true, number = "03-0000-0000"))
        assertEquals("03-0000-0000", shown.last()?.caller?.number)
        line(talking.copy(number = "03-0000-0000"))
        line(idle)
        assertEquals(hanako.copy(number = "03-0000-0000"), shown.last()?.caller)
        // The next call has no notice: it must not get the last one's name.
        line(idle.copy(ringing = true, number = "03-1111-1111"))
        pass(CallFaces.ENDED_MS)
        assertEquals(PhoneCaller("", number = "03-1111-1111"), shown.last()?.caller)
    }

    @Test
    fun theLogHoldsNoNumber() {
        assertEquals(false, "03" in idle.copy(number = "03-0000-0000").toString())
    }

    @Test
    fun aCallMadeFromThePhoneTakesItsNameFromTheContacts() {
        line(idle)
        line(talking.copy(outgoing = true, number = "03-0000-0000", name = "Taro"))
        assertEquals(CallFace.Talking(PhoneCaller("Taro", number = "03-0000-0000"), 1_000, false), shown.last())
    }

    @Test
    fun theNotificationsNameStaysOverTheContacts() {
        line(idle)
        ring()
        line(idle.copy(ringing = true, number = "03-0000-0000", name = "Taro"))
        assertEquals(CallFace.Ringing(hanako.copy(number = "03-0000-0000"), canAnswer = true), shown.last())
    }

    @Test
    fun aCallMadeHereFromDiallingToEnd() {
        val calling = idle.copy(dialing = true, placedHere = true, outgoing = true, number = "090-0000-0000", name = "Hanako")
        val who = PhoneCaller("Hanako", number = "090-0000-0000")
        line(idle)
        line(calling)  // the sound comes a moment later
        assertEquals(CallFace.Calling(who), shown.last())
        line(calling.copy(soundHere = true))
        now = 9_000
        line(calling.copy(dialing = false, active = true, soundHere = true))
        assertEquals(CallFace.Talking(who, 9_000, false), shown.last())
        pass(5_000)
        line(idle)
        assertEquals(CallFace.Ended(who, 5_000), shown.last())
        assertEquals(3, shown.size)
    }

    @Test
    fun aCallNobodyPicksUp() {
        line(idle)
        line(idle.copy(dialing = true, placedHere = true, soundHere = true, number = "117"))
        pass(20_000)
        line(idle)
        assertEquals(CallFace.Ended(PhoneCaller("", number = "117"), 0), shown.last())
        pass(CallFaces.ENDED_MS)
        assertNull(shown.last())
    }

    @Test
    fun aCallMadeOnThePhoneItselfHasNoCard() {
        line(idle)
        line(idle.copy(dialing = true, number = "117"))
        line(idle.copy(active = true, number = "117"))
        line(idle)
        assertEquals(0, shown.filterNotNull().size)
    }

    @Test
    fun theCardFollowsTheOwnerToASecondCallAndBack() {
        val taro = PhoneCaller("Taro")
        val first = talking.copy(number = "03-0000-0001")
        val second = talking.copy(number = "03-0000-0002")
        line(idle)
        ring()
        line(idle.copy(ringing = true, number = first.number))
        now = 5_000
        line(first)
        phone(PhoneCalls(talking = true))
        // The second call only rings: the first person stays.
        phone(PhoneCalls(taro, talking = true))
        line(first.copy(ringing = true))
        assertEquals("Hanako", shown.last()!!.caller.name)
        now = 60_000
        line(second)
        phone(PhoneCalls(talking = true))
        assertEquals(CallFace.Talking(taro.copy(number = second.number), 60_000, false), shown.last())
        now = 90_000
        line(first)
        assertEquals(CallFace.Talking(hanako.copy(number = first.number), 5_000, false), shown.last())
        line(idle)
        assertEquals("Hanako", (shown.last() as CallFace.Ended).caller.name)
    }

    @Test
    fun aSecondCallNobodyAnnouncedShowsItsNumberThenItsName() {
        line(idle)
        line(talking.copy(number = "03-0000-0001", name = "Hanako"))
        line(talking.copy(number = "03-0000-0002"))
        assertEquals("", shown.last()!!.caller.name)
        assertEquals("03-0000-0002", shown.last()!!.caller.number)
        line(talking.copy(number = "03-0000-0002", name = "Taro"))
        assertEquals("Taro", shown.last()!!.caller.name)
    }
}
