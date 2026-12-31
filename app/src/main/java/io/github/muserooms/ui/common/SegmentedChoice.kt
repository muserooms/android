package io.github.muserooms.ui.common

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView

/** A few fixed choices joined in one pill, the chosen one lit. For longer or changing lists, a button that opens a list. */
internal class SegmentedChoice(context: Context, names: List<String>, onPick: (Int) -> Unit) : LinearLayout(context) {
    private var chosen = -1
    private val segments = names.mapIndexed { index, name ->
        TextView(context).apply {
            text = name
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 19f)
            setTextColor(OFF_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            minWidth = 84
            setPadding(20, 0, 20, 0)
            setOnClickListener { onPick(index) }
        }
    }

    init {
        background = pill(TRACK, HEIGHT / 2f).apply { setStroke(1, TRACK_EDGE) }
        setPadding(INSET, INSET, INSET, INSET)
        segments.forEach { addView(it, LayoutParams(WRAP_CONTENT, HEIGHT - 2 * INSET)) }
    }

    /** Lights [index], or nothing for an index that is not there. */
    fun choose(index: Int) {
        if (index == chosen) return
        chosen = index
        segments.forEachIndexed { i, segment ->
            val on = i == index
            segment.isSelected = on
            segment.setTextColor(if (on) Color.WHITE else OFF_TEXT)
            segment.background = if (on) pill(LIT, HEIGHT / 2f - INSET) else null
        }
    }

    private fun pill(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    companion object {
        /** As high as the buttons of the other rows. */
        const val HEIGHT = 48
        private const val INSET = 4
        private const val TRACK = 0x12FFFFFF
        private const val TRACK_EDGE = 0x2BFFFFFF
        private const val LIT = 0xFF1A6EF0.toInt()
        private const val OFF_TEXT = 0xC7FFFFFF.toInt()
    }
}
