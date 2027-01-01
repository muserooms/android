package io.github.muserooms.ui.common

import android.content.Context
import android.view.ViewGroup

/** Its views side by side, [gap] px apart, in as many rows as they need. */
internal class FlowRow(context: Context, private val gap: Int) : ViewGroup(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        for (i in 0 until childCount) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        }
        setMeasuredDimension(width, resolveSize(place(width) { _, _, _ -> }, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        place(r - l) { i, x, y -> getChildAt(i).run { layout(x, y, x + measuredWidth, y + measuredHeight) } }
    }

    /** Tells where each view goes; how tall all of them are. */
    private fun place(width: Int, at: (Int, Int, Int) -> Unit): Int {
        var x = 0
        var y = 0
        var row = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (x > 0 && x + child.measuredWidth > width) { x = 0; y += row + gap; row = 0 }
            at(i, x, y)
            x += child.measuredWidth + gap
            row = maxOf(row, child.measuredHeight)
        }
        return y + row
    }
}
