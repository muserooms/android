package io.github.muserooms.ui.room

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import io.github.muserooms.ui.OnScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The scene under a finger, and back to where it rests. */
@RunWith(RobolectricTestRunner::class)
class SceneSlideTest {
    private val screen = OnScreen()
    private val room = View(screen.activity).also { screen.show(it) }
    private val pan = ScenePan { false }.apply { resize(960, 480); showPicture(3f) }
    private val told = mutableListOf<String>()
    private val slide = SceneSlide(room, pan) {}.apply {
        onSnap = { told += "at ${it.toInt()}" }
        onDrag = { told += if (it) "drag" else "end" }
        onTap = { told += "tap ${it.toInt()}" }
    }
    private var began = 0L

    private fun touch(action: Int, x: Float) {
        if (action == MotionEvent.ACTION_DOWN) began = SystemClock.uptimeMillis()
        MotionEvent.obtain(began, SystemClock.uptimeMillis(), action, x, 200f, 0).let { slide.onTouch(it); it.recycle() }
        screen.pass(40)
    }
    private fun swipe(vararg xs: Float, end: Int = MotionEvent.ACTION_UP) {
        touch(MotionEvent.ACTION_DOWN, xs.first())
        xs.drop(1).forEach { touch(MotionEvent.ACTION_MOVE, it) }
        touch(end, xs.last())
    }

    @Test
    fun `a swipe goes to the next place and tells of it`() {
        slide.snapStops = { listOf(230f, 0f, -230f) }
        swipe(400f, 450f, 520f)
        screen.pass(1_000)
        assertEquals(230f, pan.now)
        assertEquals("the place is known before the drag is over", listOf("drag", "at 230", "end"), told)
    }

    @Test
    fun `a tap tells where`() {
        swipe(400f)
        assertEquals(listOf("tap 400"), told)
        assertEquals(0f, pan.now)
    }

    @Test
    fun `a touch taken away is no tap`() {
        swipe(400f, end = MotionEvent.ACTION_CANCEL)
        assertTrue(told.isEmpty())
    }

    @Test
    fun `after a look around it goes back to rest by itself`() {
        swipe(400f, 440f, 480f, 520f)
        screen.pass(5_000)
        assertTrue("${pan.now}", pan.now > 100f)
        screen.pass(30_000)
        assertEquals(0f, pan.now)
    }

    @Test
    fun `it stays while a finger looks around again`() {
        swipe(400f, 440f, 480f, 520f)
        screen.pass(20_000)
        touch(MotionEvent.ACTION_DOWN, 400f)
        val there = pan.now
        screen.pass(30_000)
        assertEquals(there, pan.now)
    }

    @Test
    fun `it slides to a new place to rest`() {
        slide.restAt(-120f)
        screen.pass(2_000)
        assertEquals(-120f, pan.now)
        assertTrue("nobody dragged it", told.isEmpty())
    }
}
