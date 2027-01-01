package io.github.muserooms.ui.common

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Makes the [MuseCard]s, at the screen's [scale], and knows which of them show. [onTouch]: a button of one was pressed. */
internal class MuseCards(private val activity: Activity, val scale: Float, val onTouch: () -> Unit) {
    private val shown = mutableSetOf<Dialog>()
    val anyShowing get() = shown.any { it.isShowing }

    fun card(width: Int) = MuseCard(activity, this, width)

    fun shows(dialog: Dialog) {
        shown.removeAll { !it.isShowing }
        shown += dialog
    }

    fun dismissAll() = shown.toList().forEach { it.dismiss() }
}

/** A dialog drawn as a card in the screen's own style: a dark translucent panel with rounded corners. */
internal class MuseCard(private val activity: Activity, private val cards: MuseCards, width: Int) {
    private val k = cards.scale
    fun s(v: Int) = (v * k).toInt()
    val dialog = Dialog(activity)
    val body = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(s(36), s(30), s(36), s(28))
        background = roundedBg(0xF2141C30.toInt(), 28f * k, 0x33FFFFFF, maxOf(1, s(1)))
    }
    private val w = s(width)

    fun text(value: CharSequence, size: Int, color: Int = Color.WHITE, bold: Boolean = false, top: Int = 0): TextView =
        activity.label(value, s(size), bold).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(color)
            setLineSpacing(0f, 1.25f)
        }.also { body.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = s(top) }) }

    /** A line to type in. Its window moves up with it, out from under the keyboard. */
    fun field(top: Int = 16): EditText = CardField(activity).apply {
        setSingleLine()
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
        setTextColor(Color.WHITE)
        setHintTextColor(0x66FFFFFF)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, s(20).toFloat())
        gravity = Gravity.CENTER_VERTICAL
        background = roundedBg(0x12FFFFFF, 14f * k, 0x33FFFFFF, maxOf(1, s(1)))
        setPadding(s(18), 0, s(18), 0)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        body.addView(this, LinearLayout.LayoutParams(MATCH_PARENT, s(52)).apply { topMargin = s(top) })
    }

    fun chip(value: String): TextView = activity.label(value, s(20), true).apply {
        setPadding(s(18), s(10), s(18), s(10))
        background = roundedBg(0x1FFFFFFF, 18f * k)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.MIDDLE
    }

    fun button(text: String, filled: Boolean, action: () -> Unit): TextView = activity.label(text, s(20), true).apply {
        setPadding(s(30), 0, s(30), 0)
        minWidth = s(130)
        background = if (filled) roundedBg(mint, 26f * k) else roundedBg(0, 26f * k, 0x66FFFFFF, maxOf(1, s(2)))
        setTextColor(if (filled) 0xFF141C30.toInt() else Color.WHITE)
        setOnClickListener { cards.onTouch(); action() }
    }

    /** The buttons, right-aligned along the bottom; [centre] (a hint such as a chevron) sits mid-row, [note] in grey at the start. */
    fun buttons(vararg views: TextView, centre: View? = null, note: String? = null, top: Int = 24) {
        val row = LinearLayout(activity).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        views.forEachIndexed { i, v ->
            row.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, s(52)).apply { if (i > 0) marginStart = s(14) })
        }
        val holder = FrameLayout(activity)
        holder.addView(row, FrameLayout.LayoutParams(MATCH_PARENT, s(52)))
        centre?.let { holder.addView(it, FrameLayout.LayoutParams(s(34), s(34), Gravity.CENTER)) }
        note?.let {
            holder.addView(activity.label(it, s(16)).apply { setTextColor(0x99FFFFFF.toInt()) },
                FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
        }
        body.addView(holder, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = s(top) })
    }

    /** [dim]: how much the card darkens the screen behind it, its edge too. */
    fun show(cancelable: Boolean, dim: Float = DIM): Dialog = dialog.apply {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        setContentView(body)
        setCancelable(cancelable)
        // The card takes all keys, but those of the device itself stay the screen's.
        setOnKeyListener { _, code, event -> code in DEVICE_KEYS && activity.dispatchKeyEvent(event) }
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(w, WRAP_CONTENT)
            setDimAmount(dim)
        }
        cards.shows(this@apply)
        show()
    }

    companion object {
        const val DIM = 0.55f
        /** The top button and the volume. */
        private val DEVICE_KEYS = setOf(KeyEvent.KEYCODE_F12, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)
    }
}
