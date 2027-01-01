package io.github.muserooms.ui.full

import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.ui.OnScreen
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
class PageTurnTest {
    private val screen = OnScreen()
    private val room = FrameLayout(screen.activity).also { screen.show(it) }
    private val turn = PageTurn(room)
    private val told = mutableListOf<String>()

    private inner class Content(val name: String, at: Int?) : FullContent {
        override val view = View(screen.activity)
        override val title = name
        override val place = at?.let { FullContent.Place(it, 3) }
        override fun leaving() { told += "$name leaves" }
        override fun gone() { told += "$name gone" }
        val x get() = view.translationX
    }

    /** Else a slide runs to its end as soon as anything waits, and there is no half way. Robolectric undoes it after each test. */
    @Before fun framesByTheClock() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(15))
    }

    /** Frame by frame. */
    private fun pass(ms: Long) = repeat((ms / 15).toInt() + 1) { screen.pass(15) }

    private val a = Content("a", 0)
    private val b = Content("b", 1)
    private val c = Content("c", 2)

    private fun standsAlone(one: Content) {
        assertEquals(1, room.childCount)
        assertEquals(one.view, room.getChildAt(0))
        assertEquals(0f, one.x)
    }

    @Test fun `the first one is simply there`() {
        turn.to(b)
        standsAlone(b)
    }

    @Test fun `going on, the next one comes from the right and pushes the old one out`() {
        turn.to(a)
        turn.to(b)
        assertEquals(960f, b.x)
        pass(PageTurn.MS / 2)
        assertTrue("${a.x} ${b.x}", a.x < 0 && b.x > 0)
        assertEquals("side by side", 960f, b.x - a.x, 1f)
        assertEquals(listOf("a leaves"), told)
        pass(PageTurn.MS)
        standsAlone(b)
        assertEquals(listOf("a leaves", "a gone"), told)
    }

    @Test fun `going back, it comes from the left`() {
        turn.to(b)
        turn.to(a)
        assertEquals(-960f, a.x)
        pass(PageTurn.MS * 2)
        standsAlone(a)
    }

    @Test fun `a quick second step goes on from where the first one was`() {
        turn.to(a)
        turn.to(b)
        pass(PageTurn.MS / 2)
        val at = b.x
        assertTrue("$at", at > 0 && at < 960)
        turn.to(c)
        assertEquals("a does not wait", listOf("a leaves", "a gone", "b leaves"), told)
        assertEquals("no jump", at, b.x)
        assertEquals(at + 960f, c.x)
        pass(PageTurn.MS * 2)
        standsAlone(c)
        assertEquals("b gone", told.last())
    }

    @Test fun `closed on the way, nothing is left`() {
        turn.to(a)
        turn.to(b)
        turn.to(null)
        assertEquals(0, room.childCount)
        pass(PageTurn.MS * 2)
        assertEquals(listOf("a leaves", "a gone", "b gone"), told)
    }

    @Test fun `what has no place among others does not slide`() {
        val map = Content("map", null)
        turn.to(a)
        turn.to(map)
        standsAlone(map)
        assertEquals(listOf("a gone"), told)
    }

    @Test fun `the same place again does not slide, as when more pictures came`() {
        val again = Content("a again", 0)
        turn.to(a)
        turn.to(again)
        standsAlone(again)
    }
}
