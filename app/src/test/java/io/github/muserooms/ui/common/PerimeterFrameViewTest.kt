package io.github.muserooms.ui.common

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.PerimeterFrameView.SignalMode
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The light along the screen's edge, looked at pixel by pixel. */
@RunWith(RobolectricTestRunner::class)
class PerimeterFrameViewTest {
    private val screen = OnScreen()
    private val frame = PerimeterFrameView(screen.activity).also { screen.show(it) }
    private var voice = 0f

    init { frame.voiceLevel = { voice } }

    private fun seen(): Bitmap = Bitmap.createBitmap(960, 480, Bitmap.Config.ARGB_8888).also { frame.draw(Canvas(it)) }
    /** At the middle of the top edge, and in the middle of the screen. */
    private val edge get() = seen().getPixel(480, 1)
    private val middle get() = seen().getPixel(480, 240)
    private fun signal(mode: SignalMode, dim: Boolean = false) { frame.setSignal(mode, dim); screen.pass(1_000) }

    @Test
    fun `it stays at the edge, and goes out`() {
        assertEquals(0, edge)
        signal(SignalMode.LISTENING)
        assertTrue(Color.alpha(edge) > 80)
        frame.looksLike("edge-listening")
        assertEquals(0, middle)
        signal(SignalMode.OFF)
        assertEquals(0, edge)
    }

    @Test
    fun `whose turn it is shows in the colour`() {
        signal(SignalMode.LISTENING)
        edge.let { assertTrue("blue", Color.blue(it) > Color.red(it)) }
        signal(SignalMode.SPEAKING)
        edge.let { assertTrue("green", Color.green(it) > Color.blue(it) && Color.green(it) > Color.red(it)) }
        signal(SignalMode.ERROR)
        edge.let { assertTrue("red", Color.red(it) > Color.green(it)) }
        signal(SignalMode.UNCLEAR)
        edge.let { assertTrue("yellow", Color.red(it) > 150 && Color.green(it) > 150 && Color.blue(it) < 60) }
    }

    @Test
    fun `it is blue while it connects, and violet while Muse thinks, with a light that runs along the top`() {
        signal(SignalMode.CONNECTING)
        edge.let { assertTrue("blue", Color.blue(it) > Color.red(it)) }
        signal(SignalMode.THINKING)
        val places = List(6) { screen.pass(150); seen().let { p -> (60 until 900).maxByOrNull { x -> Color.alpha(p.getPixel(x, 1)) }!! } }
        assertTrue(places.toString(), places.distinct().size > 3)
        edge.let { assertTrue("violet", Color.blue(it) > Color.green(it) && Color.red(it) > Color.green(it)) }
    }

    @Test
    fun `only a failed conversation darkens the room`() {
        signal(SignalMode.FAILED)
        assertTrue(Color.alpha(middle) > 60)
        assertEquals("dark, not coloured", 0, middle and 0xFFFFFF)
        frame.looksLike("edge-failed")
        signal(SignalMode.OFF)
        assertEquals(0, middle)
    }

    @Test
    fun `a voice makes it reach further in, and the night makes it weaker`() {
        signal(SignalMode.LISTENING)
        val still = Color.alpha(edge)
        fun reach() = seen().let { p -> (0 until 240).count { Color.alpha(p.getPixel(480, it)) > 2 } }
        val quiet = reach()
        voice = 1f
        repeat(12) { seen() }
        assertTrue(reach() > quiet)
        voice = 0f
        repeat(60) { seen() }
        signal(SignalMode.LISTENING, dim = true)
        assertTrue(Color.alpha(edge) < still)
    }

    /** The part of the light still there is the time left before it hangs up. */
    @Test
    fun `the countdown runs around the edge`() {
        signal(SignalMode.LISTENING)
        frame.setCountdown(5)
        fun strong() = seen().let { p -> (0 until 960).count { Color.alpha(p.getPixel(it, 1)) > 100 } + (0 until 960).count { Color.alpha(p.getPixel(it, 478)) > 100 } }
        val full = strong()
        screen.pass(4_000)
        val late = strong()
        assertTrue("$full, then $late", full > 1_700 && late < 700)
        frame.setCountdown(0)
        edge.let { assertTrue("the listening blue again", Color.blue(it) > Color.red(it)) }
    }

    @Test
    fun `a flash comes and goes by itself, with or without a signal`() {
        screen.pass(10)
        frame.flash(0xFF0000)
        screen.pass(300)
        assertTrue(Color.red(edge) > 150)
        screen.pass(2_000)
        assertEquals(0, edge)
    }
}
