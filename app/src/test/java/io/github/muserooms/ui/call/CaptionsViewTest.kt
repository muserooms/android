package io.github.muserooms.ui.call

import android.os.SystemClock
import android.view.MotionEvent
import io.github.muserooms.ui.OnScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The words of a conversation follow the newest line, unless the owner reads back. */
@RunWith(RobolectricTestRunner::class)
class CaptionsViewTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val told = mutableListOf<Boolean>()
    private val view = CaptionsView(screen.activity, scope) { told += it }.also { screen.show(it, 400, 200) }

    @After
    fun done() = scope.cancel()

    private fun says(lines: Int) { view.show((1..lines).joinToString("\n") { "Line $it" }); screen.pass(3_000) }

    private fun touch(action: Int, y: Float) = MotionEvent.obtain(0, SystemClock.uptimeMillis(), action, 100f, y, 0).let { view.dispatchTouchEvent(it); it.recycle() }

    /** Drags the words down by [px], in small steps as a finger does. */
    private fun drag(px: Int) {
        touch(MotionEvent.ACTION_DOWN, 20f)
        for (y in 0..px step 10) touch(MotionEvent.ACTION_MOVE, 20f + y)
        touch(MotionEvent.ACTION_CANCEL, 20f + px)
    }

    @Test
    fun `new words glide in at the end`() {
        says(20)
        val end = view.scrollY
        says(30)
        assertTrue("$end to ${view.scrollY}", view.scrollY > end)
        assertTrue(told.isEmpty())
    }

    @Test
    fun `read back, the words stay, and follow again after a while`() {
        says(30)
        val end = view.scrollY
        drag(160)
        assertEquals(listOf(true), told.distinct())
        val back = view.scrollY
        assertTrue("$back before $end", back < end)
        screen.pass(5_000)
        assertEquals(false, told.last())
        assertEquals(end, view.scrollY)
    }

    @Test
    fun `a tap does not count as reading back`() {
        says(30)
        drag(0)
        assertTrue(told.isEmpty())
    }

    @Test
    fun `the button goes back to the newest words at once`() {
        says(30)
        val end = view.scrollY
        drag(160)
        view.toLatest()
        assertEquals(false, told.last())
        screen.pass(3_000)
        assertEquals(end, view.scrollY)
    }
}
