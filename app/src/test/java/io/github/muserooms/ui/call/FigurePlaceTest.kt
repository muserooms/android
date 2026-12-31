package io.github.muserooms.ui.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FigurePlaceTest {
    private val box = PictureBox(30f, 30f, 420f, 420f)
    private val white = 0xFFFFFFFF.toInt()
    private val fur = 0xFFE8D8B8.toInt()

    private fun figure(ground: Int, x: IntRange, y: IntRange) = findFigure(100, 100) { px, py -> if (px in x && py in y) fur else ground }

    @Test
    fun `a wide picture keeps its width and a tall one its height`() {
        assertEquals(PictureBox(30f, 135f, 420f, 210f), fitIn(box, 1280, 640))
        assertEquals(PictureBox(135f, 30f, 210f, 420f), fitIn(box, 640, 1280))
        assertNull(fitIn(box, 0, 0))
    }

    @Test
    fun `Muse is found on white, on nothing and on a plain colour`() {
        val there = FigureBox(0.2f, 0.1f, 0.8f, 0.9f)
        for (ground in listOf(white, 0, 0xFF205080.toInt())) assertEquals(there, figure(ground, 20..79, 10..89))
    }

    @Test
    fun `a nearly white ground becomes white, another stays`() {
        val by = whitening(100, 100) { _, _ -> 0xFFFCFAF5.toInt() }!!
        listOf(0xFC, 0xFA, 0xF5).zip(by).forEach { (c, gain) -> assertEquals(255, (c * gain).toInt().coerceAtMost(255)) }
        assertNull(whitening(100, 100) { _, _ -> 0xFF205080.toInt() })
    }

    @Test
    fun `noise, a scene and a tiny thing are not Muse`() {
        assertNull(findFigure(100, 100) { x, y -> if (x == 50 && y == 50) fur else white })
        assertNull(findFigure(100, 100) { x, y -> if (x < 50 && y < 50) 0xFF000000.toInt() else white })
        assertNull(figure(white, 40..50, 40..50))
    }

    @Test
    fun `the live video shows Muse as large as the picture and on the same spot`() {
        val target = fitIn(box, 1000, 1000)!!.part(FigureBox(0.2f, 0.1f, 0.8f, 0.9f))
        // Muse is smaller in the video, and not in its middle.
        val inVideo = FigureBox(0.25f, 0.3f, 0.55f, 0.7f)
        val place = matchFigure(480, 480, inVideo, target, fitIn(box, 480, 480)!!)!!
        val shown = place.part(inVideo)
        for ((a, b) in listOf(target.x to shown.x, target.y to shown.y, target.w to shown.w, target.h to shown.h)) assertEquals(a, b, 0.01f)
        // The same video in another resolution stays where it is.
        val finer = matchFigure(960, 960, inVideo, target, fitIn(box, 960, 960)!!)!!
        assertEquals(place.w, finer.w, 0.01f)
        assertEquals(place.x, finer.x, 0.01f)
    }

    @Test
    fun `another pose or too large a change is no match`() {
        val plain = fitIn(box, 480, 480)!!
        val target = plain.part(FigureBox(0.2f, 0.1f, 0.8f, 0.9f))
        assertNotNull(matchFigure(480, 480, FigureBox(0.2f, 0.1f, 0.8f, 0.9f), target, plain))
        assertNull(matchFigure(480, 480, FigureBox(0.2f, 0f, 0.8f, 1f), target, plain))
        assertNull(matchFigure(480, 480, FigureBox(0.4f, 0.3f, 0.6f, 0.5667f), target, plain))
    }
}
