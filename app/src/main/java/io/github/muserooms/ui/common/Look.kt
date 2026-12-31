package io.github.muserooms.ui.common

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/** How the screens draw their texts, buttons and pills. */

/** Muse's brand blue, as on muse.ai; it reads on bright and dark scenes alike. */
internal const val MUSE_BLUE = 0xFF1A6EF0.toInt()
internal const val mint = 0xFFF5F5F5.toInt() // Muse accent (dark appearance)
/** Text on [mint]. */
internal const val INK = 0xFF141414.toInt()

internal fun Context.label(value: CharSequence, size: Int, bold: Boolean = false) = TextView(this).apply {
    text = value
    setTextSize(TypedValue.COMPLEX_UNIT_PX, size.toFloat())
    setTextColor(Color.WHITE)
    gravity = Gravity.CENTER
    includeFontPadding = false
    if (bold) typeface = Typeface.DEFAULT_BOLD
}

internal fun TextView.icon(id: Int, size: Int, color: Int = Color.WHITE) {
    val image = context.getDrawable(id)!!.mutate()
    image.setTint(color)
    image.setBounds(0, 0, size, size)
    compoundDrawablePadding = 10
    setCompoundDrawables(image, null, null, null)
}

// In design units: inside a layer laid out at the design size and scaled to the screen
// (see canvasParams). On the Echo Show 5's 960x480 panel these are screen px.
internal fun FrameLayout.place(view: View, x: Int, y: Int, w: Int, h: Int) {
    addView(view, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })
}

internal fun Context.roundButton(id: Int, description: String, action: () -> Unit) = label("", 1).apply {
    background = roundedBg(0x12FFFFFF, 27f, 0x2BFFFFFF, 1)
    icon(id, 26)
    setPadding(14, 0, 14, 0)
    contentDescription = description
    setOnClickListener { action() }
}

internal fun roundedBg(
    fillColor: Int,
    radiusPx: Float,
    strokeColor: Int = 0,
    strokeWidthPx: Int = 0,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = radiusPx
    setColor(fillColor)
    if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
}
