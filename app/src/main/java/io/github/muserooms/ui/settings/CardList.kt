package io.github.muserooms.ui.settings

import android.app.Activity
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.ui.common.MuseCard
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundedBg

/**
 * A list for a [MuseCard] that scrolls ([scrollWithHints]): headed groups of rows with a title, an
 * optional detail line under it, something at the end (a switch or a [pill]) and optionally
 * something at the start (an app's icon).
 */
internal class CardList(private val activity: Activity, private val card: MuseCard) {
    val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val rowH = card.s(62)

    fun heading(text: String) = list.addView(activity.label(text, card.s(15), true).apply {
        gravity = Gravity.START or Gravity.BOTTOM
        setTextColor(0xFF8FA3CC.toInt())
        letterSpacing = 0.06f
        setPadding(0, 0, 0, card.s(4))
    }, LinearLayout.LayoutParams(MATCH_PARENT, card.s(if (list.childCount == 0) 30 else 46)))

    /** A line or two of explanation, in grey. */
    fun note(text: String) = list.addView(activity.label(text, card.s(15)).apply {
        gravity = Gravity.START
        setTextColor(0x99FFFFFF.toInt())
        setLineSpacing(0f, 1.2f)
        setPadding(0, 0, 0, card.s(8))
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

    /** A small outlined button for the end of a row. */
    fun pill(text: String): TextView = activity.label(text, card.s(17), true).apply {
        background = roundedBg(0x12FFFFFF, card.s(22).toFloat(), 0x2BFFFFFF, 1)
    }

    /** One point of a list, over as many lines as it needs. */
    fun point(text: String) = list.addView(LinearLayout(activity).apply {
        fun part(s: String) = activity.label(s, card.s(18)).apply {
            gravity = Gravity.START
            setTextColor(0xE6FFFFFF.toInt())
            setLineSpacing(0f, 1.2f)
        }
        addView(part("•"), LinearLayout.LayoutParams(card.s(20), WRAP_CONTENT))
        addView(part(text), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        setPadding(0, 0, 0, card.s(8))
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

    /** A row; returns its detail line, to change later, or null without one. */
    fun entry(title: String, detail: String, trailing: View, trailingW: Int, leading: View? = null): TextView? {
        val row = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
        leading?.let {
            row.addView(it, LinearLayout.LayoutParams(card.s(36), card.s(36)).apply { marginEnd = card.s(14) })
        }
        val texts = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        texts.addView(activity.label(title, card.s(20), true).apply {
            gravity = Gravity.START; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        })
        val sub = if (detail.isEmpty()) null else activity.label(detail, card.s(15)).apply {
            gravity = Gravity.START; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setTextColor(0x99FFFFFF.toInt())
        }.also { texts.addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }
        row.addView(texts, LinearLayout.LayoutParams(0, rowH, 1f))
        row.addView(trailing, LinearLayout.LayoutParams(trailingW, card.s(if (trailing is android.widget.Switch) 56 else 44)))
        list.addView(row)
        return sub
    }
}

/** Ends [card] with [list], [height] high, that scrolls ([scrollWithHints]), and its [buttons], or the one to close it; then shows it. */
internal fun showList(activity: Activity, card: MuseCard, list: View, height: Int, vararg buttons: TextView) {
    val chevron = ImageView(activity).apply { setImageResource(R.drawable.ic_chevron_down) }
    card.body.addView(scrollWithHints(list, card, chevron), LinearLayout.LayoutParams(MATCH_PARENT, card.s(height)).apply { topMargin = card.s(4) })
    val last = if (buttons.isEmpty()) arrayOf(card.button(activity.getString(R.string.cd_close), true) { card.dialog.dismiss() }) else buttons
    card.buttons(*last, centre = chevron, top = 10)
    card.show(cancelable = true)
}

/**
 * [content] in a scroll box that shows when there is more: the text melts into the card's
 * colour at the bottom with a small chevron, and at the top once scrolled. No scroll bar.
 */
private fun scrollWithHints(content: View, card: MuseCard, chevron: ImageView): View {
    val frame = FrameLayout(card.body.context)
    val scroll = android.widget.ScrollView(card.body.context).apply {
        addView(content); isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER
    }
    frame.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    val bg = 0x141C30
    fun fade(down: Boolean) = View(card.body.context).apply {
        background = android.graphics.drawable.GradientDrawable(
            if (down) android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM
            else android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(bg, 0xB3000000.toInt() or bg, 0xF5000000.toInt() or bg))
        isClickable = false
    }
    val bottom = fade(true)
    val top = fade(false).apply { alpha = 0f }
    frame.addView(bottom, FrameLayout.LayoutParams(MATCH_PARENT, card.s(56), Gravity.BOTTOM))
    frame.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, card.s(36), Gravity.TOP))
    chevron.alpha = 0.85f
    // A slow nudge, so the chevron is seen.
    val nudge = android.animation.ObjectAnimator.ofFloat(chevron, View.TRANSLATION_Y, 0f, card.s(5).toFloat()).apply {
        duration = 900L; repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
        interpolator = android.view.animation.AccelerateDecelerateInterpolator()
    }
    fun update() {
        val more = scroll.canScrollVertically(1)
        bottom.animate().alpha(if (more) 1f else 0f).setDuration(200L).start()
        chevron.animate().alpha(if (more) 0.85f else 0f).setDuration(200L).start()
        top.animate().alpha(if (scroll.canScrollVertically(-1)) 1f else 0f).setDuration(200L).start()
        if (more && !nudge.isStarted) nudge.start() else if (!more) nudge.cancel()
    }
    scroll.setOnScrollChangeListener { _, _, _, _, _ -> update() }
    scroll.viewTreeObserver.addOnGlobalLayoutListener { update() }
    frame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {}
        override fun onViewDetachedFromWindow(v: View) { nudge.cancel() }
    })
    return frame
}
