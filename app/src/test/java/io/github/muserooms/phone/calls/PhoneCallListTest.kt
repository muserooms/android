package io.github.muserooms.phone.calls

import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneCallListTest {
    private val told = mutableListOf<PhoneCalls>()
    private val list = PhoneCallList { told += it }

    private fun PhoneCallList.rings(id: Any, who: PhoneCaller) = rings(id, who.name, who.detail)
    private val sato = PhoneCaller("Sato", "mobile")
    private val kato = PhoneCaller("Kato")

    @Test fun theLogNamesNobody() = assertEquals(listOf("call ringing", "call going on", "no call"),
        listOf(PhoneCalls(sato, talking = true), PhoneCalls(talking = true), PhoneCalls()).map { it.forLog })

    @Test fun aCallRingsThenGoesOnThenEnds() {
        list.rings(1, sato); list.ended(1); list.talks(2); list.ended(2)
        assertEquals(listOf(PhoneCalls(sato), PhoneCalls(), PhoneCalls(talking = true), PhoneCalls()), told)
    }

    @Test fun aSecondCallRingsDuringTheFirst() {
        list.talks(1); list.rings(2, kato)
        assertEquals(PhoneCalls(kato, talking = true), list.now)
        list.ended(2)
        assertEquals(PhoneCalls(talking = true), list.now)
    }

    @Test fun theNewestOfTwoRingingCallsShows() {
        list.rings(1, sato); list.rings(2, kato)
        assertEquals(kato, list.now.ringing)
        list.ended(2)
        assertEquals(sato, list.now.ringing)
    }

    @Test fun onlyChangesAreTold() {
        list.ended(9); list.clear()
        assertTrue(told.isEmpty())
        list.talks(1); list.talks(2); list.ended(1)
        assertEquals(1, told.size)
    }

    @Test fun ringingOrTalkingIsBusy() {
        assertFalse(PhoneCalls().busy)
        assertTrue(PhoneCalls(sato).busy)
        assertTrue(PhoneCalls(talking = true).busy)
    }

    @Test fun theHandsFreeLineCountsWithoutNotices() {
        assertEquals(PhoneCalls(), PhoneCalls().with(HandsFreeState(connected = true)))
        assertEquals(PhoneCalls(PhoneCaller("")), PhoneCalls().with(HandsFreeState(ringing = true)))
        assertEquals(PhoneCalls(sato), PhoneCalls(sato).with(HandsFreeState(ringing = true)))
        assertEquals(PhoneCalls(talking = true), PhoneCalls().with(HandsFreeState(active = true)))
        assertEquals(PhoneCalls(talking = true), PhoneCalls(talking = true).with(HandsFreeState()))
    }
}
