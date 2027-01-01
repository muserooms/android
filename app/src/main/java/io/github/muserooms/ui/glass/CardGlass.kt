package io.github.muserooms.ui.glass

import android.widget.FrameLayout

/** The frosted glass every card on the room has behind it. */
internal interface CardGlass {
    /** Puts the glass under the children of [card], with [tint] over it and corners of [radius]. */
    fun frost(card: FrameLayout, radius: Float, tint: Int): FrameLayout
    fun forget(card: FrameLayout)
}
