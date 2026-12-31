package io.github.muserooms.ui.common

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import io.github.muserooms.screen.ScreenGeometry

/**
 * For a full-screen layer: lays [layer] out at the design size and scales it to fill the
 * screen from its top left corner. At a scale of 1 it simply fills the screen.
 */
internal fun ScreenGeometry.canvasParams(layer: View): FrameLayout.LayoutParams {
    if (scale == 1f) return FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
    layer.scaleTo(scale)
    return FrameLayout.LayoutParams(designW, designH)
}

/** Places [view] on the screen-sized root at a design-unit box, drawn at the screen's scale. */
internal fun FrameLayout.placeScaled(geo: ScreenGeometry, view: View, x: Int, y: Int, w: Int, h: Int) {
    view.scaleTo(geo.scale)
    addView(view, FrameLayout.LayoutParams(w, h).apply { leftMargin = geo.px(x); topMargin = geo.px(y) })
}

private fun View.scaleTo(scale: Float) {
    if (scale == 1f) return
    pivotX = 0f
    pivotY = 0f
    scaleX = scale
    scaleY = scale
}
