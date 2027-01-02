package io.github.muserooms.ui.standby

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.music.MusicState
import io.github.muserooms.screen.Box
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.glass.CardGlass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetCardTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val flips = mutableListOf<Int>()
    private val taps = mutableListOf<Float>()
    private var moves = 0
    private val noGlass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card
        override fun forget(card: FrameLayout) = Unit
    }
    private val phone = FakePlayer(phone = false)
    private val player = NowPlayingCard(screen.activity, Box(0, 0, 448, 280), PlayerMusic(phone), scope, { 0L }) {}
    private val card = WidgetCard(screen.activity, noGlass, WidgetPages(screen.activity, scope, 448, {}, {}), player, { taps += it }, { flips += it }, { moves++ })
        .also { c ->
            screen.root.addView(c.view, FrameLayout.LayoutParams(448, 280).apply { leftMargin = 22; topMargin = 178 })
            screen.root.addView(c.dots, FrameLayout.LayoutParams(12, 280))
            screen.settle()
        }
    private fun widget(name: String, right: Boolean = false) = SideCard.Page(io.github.muserooms.ui.standby.widget(name, right))
    private val web get() = (0 until card.view.childCount).map(card.view::getChildAt).filterIsInstance<WebView>().singleOrNull()

    @After
    fun done() { card.destroy(); scope.cancel() }

    private fun shows(w: SideCard) { card.put(w); card.slide(true); screen.settle() }

    /** A finger over the card, from ([x], 100) by [dy] in [ms]. */
    private fun finger(dy: Float, ms: Long, x: Float = 100f) {
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, y: Float, at: Long) = MotionEvent.obtain(start, start + at, action, x, y, 0).also { card.view.dispatchTouchEvent(it); it.recycle() }
        send(MotionEvent.ACTION_DOWN, 140f, 0)
        if (dy != 0f) for (i in 1..4) send(MotionEvent.ACTION_MOVE, 140f + dy * i / 4, ms * i / 4)
        send(MotionEvent.ACTION_UP, 140f + dy, ms)
        screen.settle()
    }

    @Test
    fun `it comes and goes, and its page does not run on unseen`() {
        shows(widget("memo"))
        assertTrue(card.up)
        assertEquals(View.VISIBLE to 0f, card.view.visibility to card.view.translationX)
        assertNotNull(web)
        card.slide(false)
        screen.settle()
        assertEquals(View.GONE, card.view.visibility)
        assertNull("the page is gone", web)
        assertNull("so it is loaded anew the next time", card.shown)
        assertEquals("told once for each", 2, moves)
    }

    @Test
    fun `it leaves to the side it stands on`() {
        card.put(widget("left"))
        assertEquals(-1f, card.outward())
        card.put(widget("right", right = true))
        assertEquals(1f, card.outward())
    }

    @Test
    fun `a quick swipe turns the stack, a tap goes to the room`() {
        shows(widget("memo"))
        finger(dy = -100f, ms = 60)
        finger(dy = 100f, ms = 60)
        assertEquals(listOf(1, -1), flips)
        assertTrue(taps.isEmpty())
        finger(dy = 0f, ms = 30)
        assertEquals("at its place in the room", listOf(122f), taps)
    }

    @Test
    fun `turning changes the widget out of sight`() {
        shows(widget("memo"))
        var alpha = -1f
        card.flip(1) { alpha = card.view.alpha; card.put(widget("weather")) }
        screen.settle()
        assertEquals(0f, alpha)
        assertEquals("weather", card.shown?.name)
        assertEquals(1f to 0f, card.view.alpha to card.view.translationY)
    }

    @Test
    fun `a page whose renderer is gone is made anew`() {
        shows(widget("memo"))
        val old = web!!
        assertFalse("another card's", card.letGo(WebView(screen.activity)))
        assertTrue(card.letGo(old))
        (old.parent as ViewGroup).removeView(old)
        card.reload()
        assertNotSame(old, web)
        assertNotNull(web)
    }

    @Test
    fun `a flip while the card still comes in does not leave it beside its place`() {
        card.put(widget("memo")); card.slide(true)
        card.flip(1) { card.put(widget("weather")) }
        screen.pass(2_000)
        assertEquals(listOf(0f, 0f, 1f), listOf(card.view.translationX, card.view.translationY, card.view.alpha))
    }

    @Test
    fun `the music card takes the page's place`() {
        shows(widget("memo"))
        phone.state.value = MusicState(session = true, phoneConnected = true, playback = "playing", title = "Song", artist = "Singer")
        card.put(SideCard.Player)
        assertTrue("with the track of now: ${screen.texts()}", "Song" in screen.texts())
        assertEquals(View.VISIBLE to View.GONE, player.view.visibility to web!!.visibility)
        card.put(widget("memo"))
        assertEquals(View.GONE to View.VISIBLE, player.view.visibility to web!!.visibility)
    }

    @Test
    fun `the dots tell which of the stack it is, and one alone has none`() {
        val memo = widget("memo"); val weather = widget("weather")
        shows(memo)
        card.updateDots(memo, listOf(memo))
        assertEquals(View.GONE, card.dots.visibility)
        card.updateDots(weather, listOf(memo, weather))
        assertEquals(View.VISIBLE, card.dots.visibility)
        assertEquals(listOf(0.5f, 1f), List(card.dots.childCount) { card.dots.getChildAt(it).alpha })
    }
}
