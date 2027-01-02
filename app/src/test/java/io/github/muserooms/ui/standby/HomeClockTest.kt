package io.github.muserooms.ui.standby

import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import io.github.muserooms.widget.Widget
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowChoreographer

/** Where the time and the date stand, and what they make room for. */
@RunWith(RobolectricTestRunner::class)
class HomeClockTest {
    private val screen = OnScreen()
    private val host = object : ClockHost {
        override var widget: SideCard? = null
        override var widgetUp = false
        override var dragging = false
        override var talkLook = false
        override var clockCovered = false
        val placed = mutableListOf<Pair<Boolean, Boolean>>()
        override fun placeWidget(right: Boolean, full: Boolean) { placed += right to full }
    }
    private val layer = FrameLayout(screen.activity)
    private val clock = HomeClock(screen.activity, screen.geo, host).also {
        it.addTo(layer); it.addMicTo(layer)
        it.setTime(LocalDateTime.of(2030, 1, 1, 10, 9))
        it.settle()
        screen.show(layer)
    }
    private val time = layer.getChildAt(0) as TextView
    private val date = layer.getChildAt(1) as TextView
    private val mic = layer.getChildAt(2) as TextView
    private val middle get() = layer.width / 2
    private fun View.centre() = (left + right) / 2

    /** Else each frame drawn takes some of the time, more on a busy computer, and what is due later comes too soon. */
    private fun exactFrames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(15))
    }

    /** Lets [ms] pass frame by frame, after [exactFrames]. */
    private fun pass(ms: Long) = repeat((ms / 15).toInt()) { screen.pass(15) }

    private fun widget(right: Boolean, full: Boolean = false) =
        SideCard.Page(Widget("memo", File("memo"), html = true, from = null, to = null, stamp = 0, right = right, full = full))

    @Test
    fun `the time is at the left with the date under it`() {
        assertEquals("10:09", time.text.toString())
        // Robolectric does not put the pattern into the language's order.
        assertTrue(date.text.toString(), "1月" in date.text && "火曜日" in date.text)
        assertTrue(date.top >= time.top + time.baseline)
        assertTrue(time.centre() < middle && mic.centre() > middle)
        assertEquals(listOf(false to false), host.placed)
        layer.looksLike("clock")
    }

    @Test
    fun `for a widget on the right all of it moves there, faded out on the way`() {
        host.widget = widget(right = true)
        exactFrames()
        clock.move(right = true, full = false)
        // It moves at 360 ms.
        pass(330)
        assertFalse("not yet moved", clock.right)
        assertTrue("it cannot be seen", time.alpha < 0.05f)
        pass(1_000)
        assertTrue(clock.right)
        assertTrue(time.centre() > middle && date.centre() > middle && mic.centre() < middle)
        assertEquals(1f, time.alpha)
        assertEquals(true to false, host.placed.last())
        layer.looksLike("clock-right")
    }

    @Test
    fun `a widget that went during the move is not made room for`() {
        host.widget = widget(right = true, full = true)
        clock.move(right = true, full = true)
        host.widget = widget(right = false)
        screen.pass(1_000)
        assertFalse(clock.right)
        assertEquals(View.VISIBLE, time.visibility)
    }

    @Test
    fun `a widget over the full height hides the clock`() {
        host.widget = widget(right = false, full = true)
        clock.move(right = false, full = true)
        screen.pass(1_000)
        assertEquals(listOf(View.INVISIBLE, View.INVISIBLE), listOf(time.visibility, date.visibility))
    }

    @Test
    fun `what covers the clock hides it until it goes`() {
        host.clockCovered = true; clock.applyVisibility()
        assertEquals(View.INVISIBLE, time.visibility)
        host.clockCovered = false; clock.applyVisibility()
        assertEquals(View.VISIBLE, time.visibility)
    }

    @Test
    fun `with a widget the date goes beside the time, on its line, and back under it after`() {
        val under = date.top
        host.widgetUp = true; clock.placeDate()
        assertEquals("not moved while it can be seen", under, date.top)
        screen.pass(1_000)
        assertTrue(date.top < under)
        fun TextView.digitsEnd() = top + baseline + android.graphics.Rect().also { paint.getTextBounds("1", 0, 1, it) }.bottom
        assertEquals(time.digitsEnd(), date.digitsEnd())
        assertEquals(listOf(1f, 1f), listOf(time.alpha, date.alpha))
        layer.looksLike("clock-beside-widget")
        host.widgetUp = false; clock.placeDate()
        screen.pass(1_000)
        assertEquals(under, date.top)
    }

    @Test
    fun `during a drag the date changes its place only once it has faded out`() {
        exactFrames()
        val under = date.top
        host.dragging = true; clock.stepAside()
        host.widgetUp = true; clock.placeDate()
        pass(105)
        assertEquals(under, date.top)
        pass(300)
        assertTrue(date.top < under)
        assertEquals("it stays away", 0f, date.alpha)
        host.dragging = false; clock.comeBack()
        pass(1_000)
        assertEquals(1f, date.alpha)
    }

    @Test
    fun `over a bright room it turns dark, and white again`() {
        clock.setInk(dark = true); screen.pass(1_500)
        assertNotEquals(Color.WHITE, time.currentTextColor)
        assertEquals(time.currentTextColor, date.currentTextColor)
        clock.setInk(dark = false); screen.pass(1_500)
        assertEquals(Color.WHITE, time.currentTextColor)
    }

    /** No words on the screen: the red light says it to those who see. */
    @Test
    fun `the microphone's state is told to TalkBack`() {
        clock.setMicOff(true)
        assertEquals(screen.activity.getString(R.string.cd_mic_off), mic.contentDescription)
        clock.setMicOff(false)
        assertEquals(screen.activity.getString(R.string.cd_mic_on), mic.contentDescription)
        assertEquals("", mic.text.toString())
    }
}
