package io.github.muserooms.ui.call

import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.standby.CardGlass
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The one window under the conversation, the call card and the talk card: it goes with whichever is up. */
@RunWith(RobolectricTestRunner::class)
class CardWindowTest {
    private val screen = OnScreen()
    /** As the real glass: what the room shows lies first. */
    private val glass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card.apply { addView(View(context)) }
        override fun forget(card: FrameLayout) = Unit
    }
    private val window = CardWindow(screen.activity, glass).also { screen.show(it.view) }
    private var white = false
    private val first = content { white }
    private val second = content { false }
    private val room = window.view.getChildAt(0)
    private val behind = window.view.getChildAt(1)

    private fun content(onWhite: () -> Boolean): CardWindow.Content {
        val layer = FrameLayout(screen.activity)
        val card = View(screen.activity)
        layer.addView(card)
        screen.show(layer)
        return CardWindow.Content(layer, card, onWhite)
    }

    private fun follow() = window.follow(listOf(first, second))

    @Test
    fun `it moves and fades with the card and with its layer`() {
        first.layer.alpha = 0.5f; first.card.alpha = 0.5f
        first.layer.translationY = 10f; first.card.translationY = 5f; first.card.translationX = 7f
        follow()
        assertEquals(View.VISIBLE, window.view.visibility)
        assertEquals(0.25f, window.view.alpha, 0f)
        assertEquals(7f to 15f, window.view.translationX to window.view.translationY)
    }

    @Test
    fun `it stays while one card turns into another, and goes with the last`() {
        first.layer.visibility = View.GONE
        second.card.translationX = 3f
        follow()
        assertEquals(View.VISIBLE, window.view.visibility)
        assertEquals(3f, window.view.translationX, 0f)
        second.card.visibility = View.GONE
        follow()
        assertEquals(View.GONE, window.view.visibility)
    }

    /** With Muse's picture the ground is white: the room must not shine through. */
    @Test
    fun `on white it is white behind the tint, and the room comes back after`() {
        follow()
        assertEquals(View.GONE to 1f, behind.visibility to room.alpha)
        white = true
        follow()
        assertEquals(View.VISIBLE to 0f, behind.visibility to room.alpha)
        white = false
        follow()
        assertEquals(View.GONE to 1f, behind.visibility to room.alpha)
    }
}
