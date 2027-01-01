package io.github.muserooms.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StillClipTest {
    @Test
    fun sameFramesDoNotDiffer() {
        val f = IntArray(96 * 32) { 0xFF808080.toInt() }
        assertEquals(0.0, ClipCheck.meanLumaDiff(f, f.copyOf()), 0.0)
    }

    @Test
    fun movedFramesDiffer() {
        val a = IntArray(96 * 32) { 0xFF808080.toInt() }
        val b = IntArray(96 * 32) { if (it % 10 == 0) 0xFFFFFFFF.toInt() else 0xFF808080.toInt() }
        assertTrue(ClipCheck.meanLumaDiff(a, b) > 0.4)
    }
}
