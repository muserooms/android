package io.github.muserooms.ui.settings

import android.content.Context
import android.graphics.Color
import io.github.muserooms.ui.common.MUSE_BLUE

/** A settings switch: Muse blue with a white knob when on, a dim grey track when off. */
internal fun Context.museSwitch(description: String, onChange: (Boolean) -> Unit) = android.widget.Switch(this).apply {
    contentDescription = description
    // On reads at a glance: Muse blue with a white knob; off is a dim grey track.
    thumbTintList = android.content.res.ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.WHITE, 0xFFB0B6C0.toInt()))
    // The stock track is see-through, which sinks any tint; a solid pill of our own instead.
    fun pill(color: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color)
        cornerRadius = 17f
        setSize(76, 34)
    }
    trackDrawable = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_checked), pill(MUSE_BLUE))
        addState(intArrayOf(), pill(0x40FFFFFF))
    }
    switchMinWidth = 76
    setOnClickListener { onChange(isChecked) }
}
