package io.github.muserooms.ui.call

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.R

/**
 * The card for a call, the iPhone's or Muse's: an icon, who it is, and round buttons with their names,
 * all centred, and at times small ones in the top corners. A tap on
 * the name shows the number for a moment. Clear, like the talk card: the window behind it is the CardWindow. Taps stop on it.
 * [show] fills it; coming and going is the RingCard's part.
 */
@SuppressLint("ViewConstructor")
internal class CallCard(
    context: Context,
    private val w: Int,
    private val h: Int,
    private val museMark: Bitmap,
    close: View,
    private val onAction: (CallAction) -> Unit,
) : FrameLayout(context) {
    private var look: CallLook? = null
    private var photo: Bitmap? = null
    private val textW = w - 2 * MARGIN
    private var blockTop = 0
    private val face = CallFace(context, museMark)
    private val name = line(NAME_SIZE).apply { typeface = Typeface.DEFAULT_BOLD }
    private val sub = line(SUB_SIZE).apply { setTextColor(0xA6FFFFFF.toInt()) }
    private val buttons = List(3) { RoundButton() }
    private val closeButton = close
    private val startCorner = Corner(Gravity.START)
    private val endCorner = Corner(Gravity.END)
    /** The number is in place of the line under the name. */
    private var peeking = false
    private val endPeek = Runnable { peek(false) }

    init {
        isClickable = true
        face.views.forEach { put(it, (w - CallFace.SIZE) / 2, 0, CallFace.SIZE, CallFace.SIZE) }
        put(name, MARGIN, 0, textW, NAME_H)
        put(sub, MARGIN, 0, textW, SUB_H)
        put(close, w - 16 - 48, 16, 48, 48)
        listOf(name, sub).forEach { v -> v.setOnClickListener { peek(!peeking) } }
    }

    /** [picture]: the photo of who it is, in place of the icon. */
    fun show(next: CallLook, picture: Bitmap? = null) {
        val before = look
        if (next == before && picture === photo) return
        val newFace = picture !== photo
        look = next
        photo = picture
        if (name.text != next.name) name.fit(next.name, NAME_SIZE)
        if (next.number != before?.number || next.name != before.name) peek(false) else showSub()
        listOf(name, sub).forEach { it.isClickable = next.number.isNotEmpty() }
        closeButton.visibility = if (next.closes) VISIBLE else GONE
        if (next.icon != before?.icon || next.name != before.name || newFace) face.show(next, picture, moving = isShown)
        if (next.corners != before?.corners) {
            startCorner.show(next.corners.start)
            endCorner.show(next.corners.end)
        }
        if (next.buttons != before?.buttons) arrange(next, before != null && isShown)
    }

    private fun peek(on: Boolean) {
        removeCallbacks(endPeek)
        peeking = on
        if (on) postDelayed(endPeek, PEEK_MS)
        showSub()
    }

    private fun showSub() {
        val now = look ?: return
        val text = if (peeking) now.number else now.sub
        if (sub.text.toString() != text.toString()) sub.fit(text, if (now.hint && !peeking) HINT_SIZE else SUB_SIZE)
    }

    /** A button gives a little under the finger. */
    @SuppressLint("ClickableViewAccessibility")
    private fun press(button: View) = button.setOnTouchListener { v, e ->
        val scale = if (e.actionMasked == MotionEvent.ACTION_DOWN) 0.92f else if (e.actionMasked == MotionEvent.ACTION_MOVE) return@setOnTouchListener false else 1f
        if (v.isEnabled) v.animate().scaleX(scale).scaleY(scale).setDuration(120L).withEndAction(null).start()
        false
    }

    /** Stacks what [look] has from the icon down to the buttons, centred as one block. */
    private fun arrange(look: CallLook, moving: Boolean) {
        val nameTop = CallFace.SIZE + NAME_GAP
        val subTop = nameTop + NAME_H + SUB_GAP
        val buttonsTop = subTop + SUB_H + BUTTONS_GAP
        val height = if (look.buttons.isEmpty()) subTop + SUB_H else buttonsTop + BUTTON + LABEL_GAP + LABEL_H
        val top = (h - height) / 2
        val moved = top - blockTop
        blockTop = top
        val places = face.views.map { it to 0 } + listOf(name to nameTop, sub to subTop)
        places.forEach { (view, y) ->
            val to = (top + y).toFloat()
            view.animate().cancel()
            // The icon's own start delay is from [CallFace.arrive]: all of them set off together.
            if (moving) view.animate().translationY(to).setDuration(MOVE_MS).setStartDelay(0L).setInterpolator(DecelerateInterpolator(1.6f)).start()
            else view.translationY = to
        }
        face.settle()
        val first = w / 2 - (look.buttons.size - 1) * BUTTONS_APART / 2
        buttons.forEachIndexed { i, b -> b.show(look.buttons.getOrNull(i), first + i * BUTTONS_APART, top + buttonsTop, if (moving) moved else null) }
    }

    /** The card comes in. */
    fun arrive(delayMs: Long) = face.arrive(delayMs)

    /** The card is away, or the screen is: nothing moves. */
    fun rest() = face.rest()

    /** A small button in a top corner. All of the corner takes the finger, not only what shows. */
    private inner class Corner(side: Int) {
        private val view = line(LABEL_SIZE).apply {
            compoundDrawablePadding = 6
            visibility = GONE
            press(this)
        }

        init {
            addView(view, LayoutParams(LayoutParams.WRAP_CONTENT, CORNER_H + 2 * CORNER_EDGE, Gravity.TOP or side))
        }

        fun show(button: CallLook.Button?) {
            view.visibility = if (button == null) GONE else VISIBLE
            if (button == null) return
            val recording = button.tone == CallLook.Tone.RECORDING
            view.setText(button.label)
            view.setTextColor(if (recording) Color.WHITE else QUIET)
            view.isSelected = recording
            view.background = if (!recording) null
                else InsetDrawable(GradientDrawable().apply { cornerRadius = CORNER_H / 2f; setColor(REC_BACK) }, CORNER_EDGE)
            // A background brings its own padding.
            view.setPadding(CORNER_EDGE + CORNER_PAD, 0, CORNER_EDGE + CORNER_PAD, 0)
            val picture = button.icon?.let { image(it, if (recording) RED else QUIET).apply { setBounds(0, 0, CORNER_ICON, CORNER_ICON) } }
            view.setCompoundDrawables(picture, null, null, null)
            view.setOnClickListener { onAction(button.action) }
        }
    }

    /** One place in the row of buttons: a round button with its name under it. */
    private inner class RoundButton {
        private val round = View(context)
        private val label = line(LABEL_SIZE).apply {
            setTextColor(QUIET)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO  // the button says it
        }

        init {
            put(round, 0, 0, BUTTON, BUTTON)
            put(label, 0, 0, BUTTONS_APART - 4, LABEL_H)
            press(round)
        }

        /** Without a [button] it fades away, moving with the rest of the card ([moved]), or goes at once. */
        fun show(button: CallLook.Button?, centre: Int, y: Int, moved: Int?) {
            round.isEnabled = button != null
            listOf(round, label).forEach { v ->
                v.animate().cancel()
                v.scaleX = 1f; v.scaleY = 1f
                if (button == null && moved != null && v.visibility == VISIBLE) {
                    v.animate().alpha(0f).translationYBy(moved.toFloat()).setDuration(MOVE_MS).setInterpolator(DecelerateInterpolator(1.6f)).withEndAction { v.visibility = GONE }.start()
                } else {
                    v.alpha = 1f
                    v.visibility = if (button == null) GONE else VISIBLE
                }
            }
            if (button == null) return
            val lit = button.tone == CallLook.Tone.LIT
            round.background = circle(when (button.tone) {
                CallLook.Tone.GREEN -> GREEN
                CallLook.Tone.RED -> RED
                CallLook.Tone.PLAIN, CallLook.Tone.RECORDING -> PLAIN
                CallLook.Tone.LIT -> Color.WHITE
            })
            val inset = if (button.icon == R.drawable.ic_hangup) 14 else 18
            round.foreground = InsetDrawable(button.icon?.let { image(it, if (lit) DARK else Color.WHITE) } ?: BitmapDrawable(resources, museMark), inset)
            val name = context.getString(button.label)
            round.contentDescription = name
            round.isSelected = lit
            round.setOnClickListener { onAction(button.action) }
            label.text = name
            round.x = centre - BUTTON / 2f
            round.y = y.toFloat()
            label.x = centre - (BUTTONS_APART - 4) / 2f
            label.y = (y + BUTTON + LABEL_GAP).toFloat()
        }
    }

    /** All of [text] in one line: smaller when it is long, so that no digit of a number is cut off. */
    private fun TextView.fit(text: CharSequence, size: Int) {
        var px = size
        do setTextSize(TypedValue.COMPLEX_UNIT_PX, px.toFloat()) while (android.text.Layout.getDesiredWidth(text, paint) > textW && --px >= MIN_SIZE)
        this.text = text
    }

    private fun put(view: View, x: Int, y: Int, width: Int, height: Int) =
        addView(view, LayoutParams(width, height).apply { leftMargin = x; topMargin = y })

    private fun line(size: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size.toFloat())
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun circle(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    private fun image(id: Int, color: Int): Drawable = context.getDrawable(id)!!.mutate().apply { setTint(color) }

    private companion object {
        val GREEN = 0xFF34C759.toInt()
        val RED = 0xD9F2555A.toInt()
        val PLAIN = 0x2EFFFFFF
        val QUIET = 0xBFFFFFFF.toInt()
        val REC_BACK = 0x40F2555A
        val DARK = 0xFF2A2A30.toInt()
        const val MARGIN = 28
        const val NAME_GAP = 20
        const val NAME_SIZE = 32
        const val NAME_H = 40
        const val MIN_SIZE = 18
        const val SUB_GAP = 6
        const val SUB_SIZE = 20
        const val HINT_SIZE = 17
        const val SUB_H = 26
        const val BUTTONS_GAP = 32
        const val BUTTON = 64
        /** From the middle of one button to the next. */
        const val BUTTONS_APART = 128
        const val LABEL_GAP = 8
        const val LABEL_SIZE = 15
        const val LABEL_H = 22
        const val CORNER_EDGE = 16
        const val CORNER_H = 36
        const val CORNER_PAD = 10
        const val CORNER_ICON = 18
        const val PEEK_MS = 5_000L
        const val MOVE_MS = 260L
    }
}
