package io.github.muserooms.ui.call

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout

/** A frosted [card] that may also stand on the white of a conversation with video: then [ground] is under its tint, not the room. */
internal class GlassOnWhite(card: FrameLayout, ground: Int) {
    private val room: View? = card.getChildAt(0)
    private val plain = View(card.context).apply {
        setBackgroundColor(ground)
        visibility = View.GONE
    }

    init { card.addView(plain, minOf(1, card.childCount), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }

    var on = false
        set(value) {
            if (field == value) return
            field = value
            plain.visibility = if (value) View.VISIBLE else View.GONE
            room?.alpha = if (value) 0f else 1f
        }
}
