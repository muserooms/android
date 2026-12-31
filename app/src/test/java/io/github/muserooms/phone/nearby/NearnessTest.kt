package io.github.muserooms.phone.nearby

import io.github.muserooms.phone.nearby.Nearness.Place.BESIDE
import io.github.muserooms.phone.nearby.Nearness.Place.FARTHER
import io.github.muserooms.phone.nearby.Nearness.Place.NEAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearnessTest {
    private fun dbm(text: String) = text.split(" ").map(String::toInt)

    // One reading a second, an iPhone 17 Pro and an Echo Show 5, 1st generation.
    private val held = dbm("-36 -36 -35 -34 -34 -34 -33 -34 -37 -34 -34 -34 -35 -34 -34 -33 -33 -33 -33 -33 -33 -34 -35 -33 -33 -33 -37 -35 -34 -34")
    private val beside = dbm("-64 -56 -54 -48 -53 -57 -50 -44 -59 -69 -66 -70 -60 -60 -60 -68 -72 -64 -49 -58 -58 -56 -63 -56 -53 -47 -56 -53 -53 -53")
    private val at3m = dbm("-70 -69 -67 -64 -70 -66 -74 -66 -58 -65 -69 -64 -65 -70 -73 -70 -70 -63 -65 -69 -68 -65 -68 -71 -70 -72 -70 -68 -75 -70")
    private val at5m = dbm("-62 -59 -64 -60 -59 -59 -63 -59 -59 -59 -65 -59 -62 -61 -60 -61 -58 -58 -64 -62 -63 -61 -60 -59 -59 -60 -58 -64 -59 -58")
    private val inPocketAt3m = dbm("-70 -68 -64 -68 -66 -69 -72 -68 -68 -71 -69 -66 -62 -64 -65 -69 -65 -64 -65 -65 -65 -64 -67 -61 -60 -60 -60 -64 -60 -60")
    private val behindDoor = dbm("-79 -75 -75 -75 -77 -79 -77 -78 -80 -80 -79 -77 -77 -79 -81 -77 -74 -76 -79 -79 -78 -77 -76 -77 -76 -73 -76 -75 -80 -79")

    private fun answers(readings: List<Int>) = readings.windowed(Nearness.READINGS).map { Nearness().of(it, 0)?.place }.toSet()

    @Test fun besideWhenHeldAtTheEchoShow() = assertEquals(setOf(BESIDE), answers(held))

    @Test fun nearWithNothingButTheOwnerInBetween() {
        for (place in listOf(at3m, at5m, inPocketAt3m)) assertEquals(setOf(NEAR), answers(place))
        // Lying beside it, turned away, it can look like a few metres, but never farther.
        assertEquals(setOf(NEAR, BESIDE), answers(beside))
    }

    @Test fun fartherBehindOneClosedDoor() = assertEquals(setOf(FARTHER), answers(behindDoor))

    @Test fun tooFewReadingsAreNoAnswer() {
        assertNull(Nearness().of(emptyList(), 0))
        assertNull(Nearness().of(listOf(-50, -50), 0))
    }

    @Test fun tellsTheMiddleReading() = assertEquals(-60, Nearness().of(listOf(-90, -60, -61, -40, -59), 0)?.dbm)

    @Test fun staysWhatItWasCloseToAnEdge() {
        val n = Nearness()
        fun at(dbm: Int, now: Long) = n.of(List(5) { dbm }, now)?.place
        assertEquals(NEAR, at(-60, 0))
        assertEquals(NEAR, at(-74, 1_000))
        assertEquals(FARTHER, at(-75, 2_000))
        assertEquals(FARTHER, at(-71, 3_000))
        assertEquals(NEAR, at(-70, 4_000))
        assertEquals(NEAR, at(-49, 5_000))
        assertEquals(BESIDE, at(-48, 6_000))
        assertEquals(BESIDE, at(-52, 7_000))
        assertEquals(NEAR, at(-53, 8_000))
        // Long after, the last answer no longer counts.
        assertEquals(FARTHER, at(-73, 8_000 + 600_000))
    }
}
