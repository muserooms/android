package io.github.muserooms.kiosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerPinTest {
    private class MapStore : OwnerPin.Store {
        val values = HashMap<String, Any>()
        override fun string(key: String) = values[key] as String?
        override fun long(key: String) = values[key] as Long? ?: 0L
        override fun put(key: String, value: String?) { if (value == null) values.remove(key) else values[key] = value }
        override fun put(key: String, value: Long) { values[key] = value }
    }

    private var clock = 1_000_000L
    private val store = MapStore()
    private val pin = OwnerPin(store) { clock }

    @Test fun onlyTheSetPinOpens() {
        assertFalse(pin.isSet)
        assertEquals(OwnerPin.Result.Wrong, pin.check("1234"))
        pin.set("2580")
        assertTrue(pin.isSet)
        assertEquals(OwnerPin.Result.Ok, pin.check("2580"))
        assertEquals(OwnerPin.Result.Wrong, pin.check("2581"))
    }

    @Test fun thePinIsNotKeptAsIs() {
        pin.set("2580")
        assertTrue(store.values.values.none { it.toString().contains("2580") })
    }

    @Test fun onlyFourToEightDigits() {
        listOf("123", "123456789", "12a4", "", " 1234").forEach { assertFalse(it, OwnerPin.isValid(it)) }
        listOf("1234", "12345678").forEach { assertTrue(it, OwnerPin.isValid(it)) }
    }

    @Test fun wrongTriesMakeTheNextWaitLongerEachTime() {
        pin.set("2580")
        repeat(OwnerPin.FREE_TRIES - 1) { assertEquals(OwnerPin.Result.Wrong, pin.check("0000")) }
        assertEquals(OwnerPin.Result.Wait(30_000), pin.check("0000"))
        // While waiting, even the right PIN is not tried.
        assertEquals(OwnerPin.Result.Wait(30_000), pin.check("2580"))
        clock += 30_000
        assertEquals(OwnerPin.Result.Wait(60_000), pin.check("0000"))
        clock += 60_000
        assertEquals(OwnerPin.Result.Ok, pin.check("2580"))
        assertEquals(OwnerPin.Result.Wrong, pin.check("0000"))
    }

    @Test fun theWaitStopsGrowingAtFifteenMinutes() {
        pin.set("2580")
        var last: OwnerPin.Result = OwnerPin.Result.Wrong
        repeat(20) {
            last = pin.check("0000")
            clock += 60 * 60_000
        }
        assertEquals(OwnerPin.Result.Wait(OwnerPin.MAX_WAIT_MS), last)
    }

    @Test fun clearingRemovesThePinAndTheWait() {
        pin.set("2580")
        repeat(OwnerPin.FREE_TRIES) { pin.check("0000") }
        pin.clear()
        assertFalse(pin.isSet)
        assertEquals(0L, pin.waitMs())
    }

    @Test fun theWaitStaysShortWhenTheClockGoesBack() {
        pin.set("2580")
        repeat(10) { clock += OwnerPin.MAX_WAIT_MS; pin.check("0000") }
        // The clock was days ahead and is put right: the wait it saved is far in the future.
        clock -= 3 * 24 * 60 * 60_000L
        assertTrue(pin.waitMs() <= OwnerPin.MAX_WAIT_MS)
        // And it does come to its end.
        clock += OwnerPin.MAX_WAIT_MS
        assertEquals(OwnerPin.Result.Ok, pin.check("2580"))
    }
}
