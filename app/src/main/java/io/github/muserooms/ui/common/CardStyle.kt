package io.github.muserooms.ui.common

import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider

/** The corners of every glass card: they stand side by side. */
internal const val CARD_RADIUS = 22f

/** The tint over a widget card's frosted glass; the page's own background goes over it. */
internal const val WIDGET_GLASS_TINT = 0x33101624

// The widget card moves as the talk card does, so the two sides of a swipe match.
internal const val SIDE_CARD_SHIFT_PX = 60f
internal const val SIDE_CARD_IN_DELAY_MS = 120L
internal const val SIDE_CARD_IN_MS = 520L
internal const val SIDE_CARD_OUT_MS = 320L

internal fun roundedOutline(radiusPx: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
    }
}
