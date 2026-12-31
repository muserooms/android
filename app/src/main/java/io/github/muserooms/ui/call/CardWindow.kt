package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import io.github.muserooms.ui.standby.CARD_RADIUS
import io.github.muserooms.ui.standby.CardGlass

/**
 * The one frosted window that the conversation, the call card and the talk card share, under the contents
 * of all three. It follows whichever is up, so one can turn into another while the window stays.
 */
internal class CardWindow(context: Context, glass: CardGlass) {
    /** A clear [card] and the [layer] it is in; the window moves with the card and with its layer's fade. [onWhite]: white is behind it, not the room. */
    class Content(val layer: View, val card: View, val onWhite: () -> Boolean = { false })

    val view: FrameLayout = glass.frost(FrameLayout(context), CARD_RADIUS, 0x8C10162A.toInt()).apply {
        visibility = View.GONE
    }
    /** What the room shows through the glass, under its tint. */
    private val room = view.getChildAt(0)
    private val white = View(context).apply {
        setBackgroundColor(Color.WHITE)
        visibility = View.GONE
    }

    init { view.addView(white, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }

    /** Moves the window with the first of [contents] on screen; called for each frame. */
    fun follow(contents: List<Content>) {
        val up = contents.firstOrNull { it.card.isShown }
        val alpha = up?.run { layer.alpha * card.alpha } ?: 0f
        val tx = up?.card?.translationX ?: 0f
        val ty = up?.run { layer.translationY + card.translationY } ?: 0f
        val vis = if (up != null) View.VISIBLE else View.GONE
        if (view.visibility != vis) view.visibility = vis
        if (up != null) {
            val behind = if (up.onWhite()) View.VISIBLE else View.GONE
            if (white.visibility != behind) {
                white.visibility = behind
                room.alpha = if (behind == View.VISIBLE) 0f else 1f
            }
        }
        if (view.alpha != alpha) view.alpha = alpha
        if (view.translationX != tx) view.translationX = tx
        if (view.translationY != ty) view.translationY = ty
    }
}
