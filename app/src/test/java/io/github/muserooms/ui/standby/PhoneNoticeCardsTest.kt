package io.github.muserooms.ui.standby

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.notice.Notice
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.glass.CardGlass
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneNoticeCardsTest {
    private val screen = OnScreen()
    private val gone = mutableListOf<Int>()
    private var changes = 0
    private val noGlass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card
        override fun forget(card: FrameLayout) = Unit
    }
    private val cards: PhoneNoticeCards = PhoneNoticeCards(screen.activity, screen.geo, noGlass, {}, { gone += it.key.toInt() }, {}, { changes++ }).also { screen.show(it.layer) }

    private fun notice(uid: Int, title: String) = PhoneNotice(uid = uid, app = "com.example.mail", appName = "メール", title = title, message = "3時に集合").toNotice()
    private fun show(vararg list: Notice) { cards.show(list.toList(), emptyMap(), right = false, columnFree = true); screen.settle() }

    private fun card(title: String): View {
        fun find(v: View): View? = if ((v as? TextView)?.text?.toString() == title) v
            else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        return generateSequence(find(cards.layer)) { it.parent as? View }.first { (it.parent as? View)?.parent === cards.layer }
    }

    /** A finger on the card moves by [dy] px over [ms] and lets go. */
    private fun swipe(title: String, dy: Float, ms: Long) {
        val card = card(title)
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, y: Float, at: Long) = MotionEvent.obtain(start, start + at, action, 100f, y, 0).also { card.dispatchTouchEvent(it); it.recycle() }
        send(MotionEvent.ACTION_DOWN, 200f, 0)
        for (i in 1..4) send(MotionEvent.ACTION_MOVE, 200f + dy * i / 4, ms * i / 4)
        send(MotionEvent.ACTION_UP, 200f + dy, ms)
        screen.settle()
    }

    @Test
    fun `the first comes and the last goes with one word to the screen each`() {
        show(notice(1, "花子"))
        show(notice(2, "太郎"), notice(1, "花子"))
        cards.layer.looksLike("phone-notices")
        assertTrue(cards.up)
        assertEquals(1, changes)
        assertTrue(screen.texts().toString(), screen.texts().containsAll(listOf("花子", "太郎", "3時に集合")))
        show()
        assertFalse(cards.up)
        assertEquals(2, changes)
        assertTrue(screen.texts().isEmpty())
    }

    @Test
    fun `the newest stands lowest`() {
        show(notice(2, "太郎"), notice(1, "花子"))
        assertTrue(card("太郎").translationY > card("花子").translationY)
    }

    @Test
    fun `swiped up it is put away`() {
        show(notice(1, "花子"))
        swipe("花子", dy = -60f, ms = 300)
        assertEquals(listOf(1), gone)
        assertTrue(screen.texts().isEmpty())
    }

    @Test
    fun `a short drag or one down springs back`() {
        show(notice(1, "花子"))
        for (dy in listOf(-6f, 80f)) {
            swipe("花子", dy, ms = 400)
            assertTrue(gone.isEmpty())
            assertEquals(0f, card("花子").translationY)
        }
    }

    @Test
    fun `without a title the app's name stands there`() {
        show(notice(1, ""))
        assertTrue(screen.texts().toString(), "メール" in screen.texts())
    }
}
