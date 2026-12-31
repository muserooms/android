package io.github.muserooms.ui.common

import android.view.View
import android.widget.TextView
import io.github.muserooms.ui.OnScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A line too long for its place glides to its end and comes back; one that fits stays still. */
@RunWith(RobolectricTestRunner::class)
class TextScrollerTest {
    private val screen = OnScreen()
    private val view = TextView(screen.activity)
    private val scroller = TextScroller(view)

    private fun shows(text: String) {
        view.text = text
        if (view.parent == null) screen.show(view, w = 200, h = 40)
        scroller.restart()
        screen.settle()
    }

    private val places = mutableListOf<Int>()

    init { view.setOnScrollChangeListener { _, x, _, _, _ -> places += x } }

    /** Where the line went in the next [ms]; a whole glide can lie in one look at it here. */
    private fun course(ms: Long): List<Int> { places.clear(); screen.pass(ms); return places.toList() }

    @Test
    fun `a short one never moves`() {
        shows("Song")
        assertEquals(emptyList<Int>(), course(20_000))
    }

    @Test
    fun `a long one is shown to its end, then from its start again`() {
        shows("A song with a name that is far too long for its place on the card")
        val over = view.layout.getLineWidth(0).toInt() - view.width
        assertTrue(over > 0)
        assertEquals("it rests at its start first", emptyList<Int>(), course(2_500))
        val seen = course(30_000)
        assertEquals("it can be read to the end", over.toFloat(), seen.max().toFloat(), 1f)
        val end = seen.indexOf(seen.max())
        assertTrue("and is back at its start", 0 in seen.drop(end))
        assertEquals("only forwards on the way", seen.take(end), seen.take(end).sorted())
    }

    @Test
    fun `another text begins at its start`() {
        shows("A song with a name that is far too long for its place on the card")
        assertTrue("on its way", course(6_000).any { it > 0 })
        shows("Song")
        assertEquals(0, view.scrollX)
        assertEquals(1f, view.alpha, 0f)
        assertEquals(emptyList<Int>(), course(20_000))
    }

    @Test
    fun `out of sight it does not move`() {
        shows("A song with a name that is far too long for its place on the card")
        view.visibility = View.INVISIBLE
        assertEquals(emptyList<Int>(), course(20_000))
    }
}
