package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Color
import android.view.View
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
    private val ground = GlassOnWhite(view, Color.WHITE)

    /** Moves the window with the first of [contents] on screen; called for each frame. */
    fun follow(contents: List<Content>) {
        val up = contents.firstOrNull { it.card.isShown }
        val alpha = up?.run { layer.alpha * card.alpha } ?: 0f
        val tx = up?.card?.translationX ?: 0f
        val ty = up?.run { layer.translationY + card.translationY } ?: 0f
        val vis = if (up != null) View.VISIBLE else View.GONE
        if (view.visibility != vis) view.visibility = vis
        if (up != null) ground.on = up.onWhite()
        if (view.alpha != alpha) view.alpha = alpha
        if (view.translationX != tx) view.translationX = tx
        if (view.translationY != ty) view.translationY = ty
    }
}
