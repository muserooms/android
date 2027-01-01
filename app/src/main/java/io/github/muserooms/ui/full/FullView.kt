package io.github.muserooms.ui.full

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundedBg

/**
 * The whole screen for one [FullContent], on black: a button to close it, where the browser has its own, and when there are more,
 * the buttons to the one before and after it and where one is. It knows nothing of what it shows.
 */
@SuppressLint("ViewConstructor")
internal class FullView(context: Context, private val geo: ScreenGeometry, private val host: Host) : FrameLayout(context) {
    interface Host {
        fun close()
        /** To the one before (-1) or after (1) this. */
        fun step(by: Int)
    }

    private val content = FrameLayout(context)
    private var shown: FullContent? = null
    private val close = button(R.drawable.ic_close, context.getString(R.string.cd_close), CLOSE) { host.close() }
    private val previous = button(R.drawable.ic_chevron_left, context.getString(R.string.cd_full_previous), STEP) { host.step(-1) }
    private val next = button(R.drawable.ic_chevron_left, context.getString(R.string.cd_full_next), STEP) { host.step(1) }.apply { rotation = 180f }
    private val count = context.label("", 1, true).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, geo.pxF(16f))
        background = roundedBg(OVER, geo.pxF(16f))
        setPadding(geo.px(14), 0, geo.px(14), 0)
    }

    init {
        setBackgroundColor(Color.BLACK)
        // What lies under it must not feel the fingers.
        isClickable = true
        addView(content, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(previous, at(STEP, Gravity.START or Gravity.CENTER_VERTICAL))
        addView(next, at(STEP, Gravity.END or Gravity.CENTER_VERTICAL))
        addView(count, LayoutParams(WRAP_CONTENT, geo.px(32), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = geo.px(14) })
        addView(close, at(CLOSE, Gravity.END or Gravity.TOP))
    }

    /** Shows [next], or nothing any more. */
    fun show(next: FullContent?) {
        val before = shown
        if (before === next) return
        shown = next
        content.removeAllViews()
        before?.gone()
        if (next == null) return
        contentDescription = next.title
        content.addView(next.view, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val place = next.place
        previous.visibility = visible(place?.hasPrevious == true)
        this.next.visibility = visible(place?.hasNext == true)
        count.visibility = visible(place != null && place.count > 1)
        count.text = place?.let { "${it.at + 1} / ${it.count}" }
    }

    private fun visible(yes: Boolean) = if (yes) View.VISIBLE else View.GONE

    private fun at(size: Int, where: Int) = LayoutParams(geo.px(size), geo.px(size), where).apply {
        val edge = geo.px(EDGE)
        setMargins(edge, edge, edge, edge)
    }

    private fun button(icon: Int, description: String, size: Int, action: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = geo.px(size / 4)
        setPadding(pad, pad, pad, pad)
        background = roundedBg(OVER, geo.pxF(size / 2f), 0x2BFFFFFF, geo.px(1).coerceAtLeast(1))
        contentDescription = description
        setOnClickListener { action() }
    }

    private companion object {
        const val EDGE = 12
        const val CLOSE = 48
        const val STEP = 56
        /** Dark enough for the white signs on a bright picture. */
        const val OVER = 0x99101218.toInt()
    }
}
