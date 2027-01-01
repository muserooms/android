package io.github.muserooms.phone

import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.nearby.Nearness
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNearbyTest {
    @Test fun saysHowNearTheOwnerIsWithARoughDistanceAndTheSignal() {
        for (place in Nearness.Place.entries) {
            val told = PhoneNearby.answer(Nearness.Found(place, -60), true)
            assertEquals(place.name.lowercase(), told.getString("owner"))
            assertTrue("about" in told.getString("distance"))
            assertEquals(-60, told.getInt("signal_dbm"))
        }
    }

    @Test fun aConnectedPhoneWithoutASignalIsNotCalledAway() =
        assertEquals("unknown", PhoneNearby.answer(null, true).getString("owner"))

    @Test fun awayComesWithWhatItCanMean() {
        val told = PhoneNearby.answer(null, false)
        assertEquals("away", told.getString("owner"))
        assertFalse(told.has("distance"))
        assertTrue("its Bluetooth is off" in told.getString("note"))
    }

    private val phone = FakeAskedPhone()
    private val nearby = PhoneNearby { phone }
    private val pauses = mutableListOf<Long>()
    private fun look() = runBlocking { nearby.look { pauses += it } }

    @Test fun itReadsTheSignalSeveralTimes() {
        repeat(Nearness.READINGS) { phone.signal += -50 }
        val look = look()
        assertEquals(1, phone.reached)
        assertTrue(phone.signal.isEmpty())
        assertEquals(Nearness.READINGS - 1, pauses.size)
        assertEquals(look.found!!.place.name.lowercase(), look.owner)
    }

    @Test fun aSignalThatStopsIsNotWaitedFor() {
        look()
        assertTrue(pauses.isEmpty())
    }

    @Test fun aPhoneThatIsNotConnectedIsNotMeasured() {
        phone.connected = false
        assertEquals("away", look().owner)
        assertEquals(0, phone.reached)
    }

    @Test fun withNoPhoneSetTheOwnerIsNotEvenAsked() {
        phone.address = null
        val e = assertThrows(CommandFailure::class.java) { runBlocking { nearby.tell(MuseReadGate()) } }
        assertTrue("No phone is set" in e.message.orEmpty())
    }
}
