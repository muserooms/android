package io.github.muserooms.ui.settings

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.MUSE_BLUE
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The PIN pad over [root]. [mark] draws the Muse mark; [onClosed] runs shortly after the pad went, unless another came. */
internal class PinPad(
    private val activity: Activity, private val root: FrameLayout, private val geo: ScreenGeometry, private val scope: CoroutineScope,
    private val mark: () -> Bitmap, private val onTouch: () -> Unit, private val onClosed: () -> Unit,
) {
    private val k = geo.scale
    private fun s(v: Int) = (v * k).toInt()

    private var overlay: View? = null
    val isOpen get() = overlay != null
    /** The pad that is open now, for [close]: by then another may be. */
    fun view(): View? = overlay
    /** The question the pad's PIN answers, if it is for one. */
    var question: Any? = null
        private set
    /** The pad goes without a PIN. True: the owner closed it; false: something else took the screen, as a phone call. */
    private var onLeft: (byOwner: Boolean) -> Unit = {}

    /** Something else needs the screen: the owner has said neither yes nor no. */
    fun close(view: View? = overlay) = goes(view, byOwner = false)

    /** The owner does not want to enter it. */
    fun cancel(view: View? = overlay) = goes(view, byOwner = true)

    /** [byOwner]: null once the PIN was entered. */
    private fun goes(view: View?, byOwner: Boolean?) {
        view ?: return
        root.removeView(view)
        if (overlay === view) {
            overlay = null
            question = null
            val left = onLeft
            onLeft = {}
            byOwner?.let(left)
        }
        // A widget's hosts may still wait for an answer (the pad was cancelled): ask again shortly.
        scope.launch { delay(800); if (overlay == null) onClosed() }
    }

    /** A question went, answered or not: a PIN for it would answer nothing. [now]: the one that shows, or null. */
    inline fun <reified T : Any> drop(now: T?) {
        if (question is T && question !== now) close()
    }

    /**
     * A full-screen PIN pad: the text on the left, large keys on the right. [onPin] gets each PIN
     * entered and returns null to close the pad, or a message to show before the next try.
     */
    fun show(title: String, lead: String, question: Any? = null, onLeft: (byOwner: Boolean) -> Unit = {}, onPin: (String) -> String?) {
        close()
        val pin = StringBuilder()
        val overlay = FrameLayout(activity).apply {
            // The same ground as the settings, so it reads as part of them.
            setBackgroundColor(0xFF11172E.toInt())
            isClickable = true   // nothing behind it takes a tap
        }
        val columns = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(s(72), s(24), s(104), s(24))
        }
        val left = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun leftText(value: String, size: Int, color: Int, bold: Boolean = false, top: Int = 0) =
            activity.label(value, s(size), bold).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(color)
                setLineSpacing(0f, 1.25f)
            }.also { left.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = s(top) }) }
        leftText(title, 30, Color.WHITE, bold = true)
        leftText(lead, 20, 0xD9FFFFFF.toInt(), top = 14)
        val dots = leftText("", 26, Color.WHITE, bold = true, top = 30).apply { letterSpacing = 0.35f }
        val message = leftText("", 19, 0xFFFFB4A8.toInt(), top = 12)
        fun showDots() { dots.text = if (pin.isEmpty()) "–" else "●".repeat(pin.length) }
        showDots()
        val keys = GridLayout(activity).apply { columnCount = 3 }
        fun addKey(text: String, filled: Boolean = false, description: String? = null, onTap: () -> Unit) {
            keys.addView(key(text, filled, onTap).apply { contentDescription = description }, GridLayout.LayoutParams().apply {
                width = s(84); height = s(84)
                // By the edge, not by the text: OK is in smaller letters.
                setGravity(Gravity.TOP or Gravity.START)
                setMargins(s(14), s(8), s(14), s(8))
            })
        }
        fun digit(d: Char) {
            if (pin.length < 8) pin.append(d)
            message.text = ""
            showDots()
        }
        ('1'..'9').forEach { d -> addKey(d.toString()) { digit(d) } }
        addKey("⌫", description = activity.getString(R.string.dialog_muse_access_forget)) { if (pin.isNotEmpty()) pin.setLength(pin.length - 1); showDots() }
        addKey("0") { digit('0') }
        addKey("OK", filled = true) {
            val entered = pin.toString()
            pin.setLength(0)
            showDots()
            val answer = onPin(entered)
            if (answer == null) goes(overlay, byOwner = null) else message.text = answer
        }
        columns.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = s(32) })
        columns.addView(keys)
        overlay.addView(columns, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addCorners(overlay)
        root.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        this.overlay = overlay
        this.question = question
        this.onLeft = onLeft
    }

    /** Round keys, like a phone's keypad, drawn like the settings' buttons; OK in Muse blue. */
    private fun key(text: String, filled: Boolean, onTap: () -> Unit): TextView = activity.label(text, s(if (filled) 24 else 30), true).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (filled) setColor(MUSE_BLUE) else {
                setColor(0x12FFFFFF)
                setStroke(maxOf(1, s(1)), 0x2BFFFFFF)
            }
        }
        setOnClickListener { onTouch(); onTap() }
    }

    private fun addCorners(overlay: FrameLayout) {
        // The Muse mark where it sits on every screen.
        overlay.addView(ImageView(activity).apply {
            setImageBitmap(mark())
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams(s(geo.mark.w), s(geo.mark.h)).apply { setMargins(s(geo.mark.x), s(geo.mark.y), 0, 0) })
        overlay.addView(
            activity.roundButton(R.drawable.ic_close, activity.getString(R.string.dialog_cancel)) { cancel(overlay) },
            FrameLayout.LayoutParams(s(54), s(54), Gravity.TOP or Gravity.END).apply { setMargins(0, s(20), s(20), 0) },
        )
    }
}
