package io.github.muserooms.ui.standby

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The last conversation, to read back. It opens at its end, with short ones resting at the bottom, and
 * fades toward an edge only while there is more past it. A drag scrolls; a tap is [onTap].
 */
@SuppressLint("ViewConstructor")
internal class LastTalkView(
    context: Context,
    private val words: TextView,
    private val fadePx: Int,
    onTap: () -> Unit,
) : ScrollView(context) {
    private var toEnd = false

    init {
        isVerticalScrollBarEnabled = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(fadePx)
        isFillViewport = true
        words.gravity = Gravity.BOTTOM or Gravity.START
        // A scroll view takes a drag from its child but not a tap, so the words take the tap.
        words.setOnClickListener { onTap() }
        addView(words, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
    }

    fun show(text: CharSequence) {
        words.text = text
        toEnd = true
        requestLayout()
    }

    /** How much there is to scroll in all. */
    private fun range() = (words.height - height).coerceAtLeast(0)

    override fun getTopFadingEdgeStrength() = (scrollY.toFloat() / fadePx).coerceIn(0f, 1f)
    override fun getBottomFadingEdgeStrength() = ((range() - scrollY).toFloat() / fadePx).coerceIn(0f, 1f)

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        // Only once the words are measured: while the card is hidden nothing is.
        if (toEnd && height > 0) {
            toEnd = false
            scrollTo(0, range())
        }
    }
}
