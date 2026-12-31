package io.github.muserooms.ui.standby

import io.github.muserooms.screen.Box
import io.github.muserooms.screen.ScreenGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockRulesTest {
    private val screens = listOf(ScreenGeometry.ECHO_SHOW_5, ScreenGeometry(1280, 800), ScreenGeometry(2400, 1080))

    private fun Box.touches(o: Box) = x < o.right && o.x < right && y < o.bottom && o.y < bottom

    @Test
    fun `the time and the date keep clear of the mark, on either side`() {
        for (geo in screens) for (right in listOf(false, true)) {
            val place = ClockPlace(geo, right)
            val beside = place.dateBesideTime(top = 40)
            for (box in listOf(place.time, place.dateUnderTime, beside)) {
                assertFalse("on the mark", box.touches(geo.mark))
                assertTrue("off the screen", box.x >= 0 && box.right <= geo.designW)
            }
        }
    }

    @Test
    fun `beside the time the date ends with the widget's card`() {
        for (geo in screens) {
            val card = geo.widgetBox(full = false)
            assertEquals(card.right, ClockPlace(geo, right = false).dateBesideTime(40).right)
            assertEquals(card.mirrored(geo.designW).x, ClockPlace(geo, right = true).dateBesideTime(40).x)
        }
    }

    private val ink = ClockInk()
    /** What the clock turns to over a wall this bright, [s] seconds in. */
    private fun over(luma: Float?, s: Int, scene: Long = 1L) = ink.over(scene, s * 1_000L, s * 1_000L) { luma }.also { ink.dark = it }

    @Test
    fun `deep ink on a white room, white on a dark one`() {
        assertTrue(over(0.95f, s = 1))
        assertFalse(over(0.2f, s = 2, scene = 2L))
    }

    @Test
    fun `a new room decides at once, not from the ink of the last one`() {
        assertTrue(over(0.95f, s = 10))
        assertFalse("between the two", over(0.7f, s = 11, scene = 2L))
    }

    @Test
    fun `a room that flickers around the middle does not make the clock flicker`() {
        assertTrue(over(0.9f, s = 0))
        val later = (6..60).map { over(if (it % 2 == 0) 0.70f else 0.80f, it) }
        assertEquals(setOf(true), later.toSet())
    }

    @Test
    fun `an old room is looked at only now and then`() {
        over(0.9f, s = 0)
        var looks = 0
        for (s in 10 until 40) ink.over(1L, s * 1_000L, s * 1_000L) { looks++; 0.9f }
        assertEquals(10, looks)
    }

    @Test
    fun `without a scene to read it is white`() {
        over(0.9f, s = 0)
        assertFalse(over(null, s = 1))
    }

    @Test
    fun `the drift moves once a minute, by a few pixels, and comes back`() {
        val drift = ClockDrift()
        val moves = (1L..3_600L).mapNotNull { drift.next(it * 1_000L) }
        assertEquals("one hour", 60, moves.size)
        assertTrue(moves.all { (x, y) -> x in -3f..3f && y in -3f..3f })
        assertTrue("its own place too", 0f to 0f in moves)
        moves.zipWithNext { a, b -> assertNotEquals("every pixel gets its rest", a, b) }
        assertEquals("looked at again within the second", listOf(true, false), listOf(3_660_000L, 3_660_400L).map { drift.next(it) != null })
    }
}
