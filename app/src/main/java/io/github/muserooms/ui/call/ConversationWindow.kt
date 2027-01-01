package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.screen.Box
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.mint
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.common.roundedBg
import kotlinx.coroutines.CoroutineScope

private const val HEADER_ALPHA = 0.62f
/** The row of the [ConversationWindow.setName] line at the top. */
private const val NAME_ROW = 40
/** Another conversation takes the place of this one: how far past its own width the window goes, and the time out and in. */
private const val SWAP_BEYOND_PX = 40
private const val SWAP_OUT_MS = 260L
private const val SWAP_IN_MS = 420L
/** The window slides this far in from the right as a conversation starts. */
private const val CARD_SLIDE_PX = 140
internal const val CARD_SLIDE_MS = 600L

/**
 * The window of a conversation at [box]: its words, which follow the newest line, a quiet status line under
 * them, and the button back to the newest words. What it says and what a tap does ([onTap], on a picture [onPicture]) are the caller's; a
 * round button of the caller's goes at [corner]. Its frosted glass is a [CardWindow] that follows [card].
 */
internal class ConversationWindow(
    context: Context,
    private val box: Box,
    scope: CoroutineScope,
    private val fades: Fades,
    onPicture: (String) -> Unit = {},
    onTap: () -> Unit,
) {
    /** Clear: it only marks where the window is and how it moves. */
    val card = FrameLayout(context)
    /** Where a round button fits, at the lower right of the window; the captions end above it. */
    val corner = Box(box.x + box.w - 76, box.y + box.h - 76, 60, 60)
    /** How wide its words are. */
    val room = box.w - 48
    /** The window is in view, or on its way. */
    var shown = false
        private set

    /** What shows once the old words have left. */
    private class Coming(val name: String, var words: CharSequence)
    private var coming: Coming? = null
    private var words: CharSequence = ""

    // A quiet status line; the captions above are what matters.
    private val status = context.label("", 17, true).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setTextColor(mint)
        alpha = HEADER_ALPHA
        letterSpacing = 0.02f
    }
    /** What the conversation is in; the words start under it. */
    private val name = context.label("", 17, true).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        alpha = HEADER_ALPHA
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        visibility = View.GONE
    }
    private val captions = CaptionsView(context, scope, ::showJump).apply { onTaps(onPicture, onTap) }
    private val jump = TextView(context).apply {
        text = context.getString(R.string.call_jump_latest)
        // In the canvas's units like every label: it is scaled to the screen with it.
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 17f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        maxLines = 1
        setPadding(14, 0, 14, 0)
        // The dark pill of the volume display, a step lighter than the card and nearly solid:
        // the words pass behind it.
        background = roundedBg(0xF2383C47.toInt(), 22f, 0x33FFFFFF, 1)
        visibility = View.GONE
        setOnClickListener { captions.toLatest() }
    }

    /** All that moves with the window. */
    private val parts = listOf(card, name, captions, status, jump)

    /** Puts the [card] in [layer], under what the caller adds before [placeContents]. */
    fun placeCard(layer: FrameLayout) = layer.place(card, box.x, box.y, box.w, box.h)

    fun placeContents(layer: FrameLayout) {
        layer.place(status, box.x + 26, box.y + box.h - 44, 330, 32)
        // From the card's top edge, so old lines fade out inside it; 24 units in from both sides, and
        // it ends above the button in the corner.
        layer.place(captions, box.x + 24, box.y, box.w - 48, 40 - box.y + box.h - 70)
        layer.place(name, box.x + 24, box.y + 12, box.w - 48, NAME_ROW - 12)
        // Centered in the card, on the corner button's row.
        layer.place(jump, box.x + (box.w - 140) / 2, box.y + box.h - 46 - 22, 140, 44)
    }

    fun setStatus(text: CharSequence, colour: Int) {
        status.setTextColor(colour)
        status.text = text
    }

    /**
     * A line at the top of the window; empty for none, and then the words use its place. In view, the change is a
     * change of conversations: the window leaves to the right, and then the new one comes in from there.
     */
    fun setName(text: String) {
        if ((coming?.name ?: name.text.toString()) == text) return
        val before = coming
        coming = Coming(text, before?.words ?: words)
        if (before != null) return // On its way out already.
        if (!shown || !card.isShown) return settle()
        captions.toLatest()
        hideJump()
        val away = (box.w + SWAP_BEYOND_PX).toFloat()
        for (v in parts) {
            v.animate().cancel()
            v.animate().translationX(away).setDuration(SWAP_OUT_MS).setInterpolator(AccelerateInterpolator(1.5f))
                .withEndAction(if (v === card) Runnable { settle(); comeIn(away) } else null).start()
        }
    }

    private fun comeIn(from: Float) {
        for (v in parts) {
            v.translationX = from
            v.animate().translationX(0f).setDuration(SWAP_IN_MS).setInterpolator(PathInterpolator(0.2f, 0f, 0f, 1f)).start()
        }
    }

    /** Puts the name and the words that come at their place, without their way in. */
    private fun settle() {
        val next = coming ?: return
        coming = null
        for (v in parts) {
            v.animate().cancel()
            v.translationX = 0f
        }
        name.text = next.name
        val row = if (next.name.isEmpty()) 0 else NAME_ROW
        name.visibility = if (row == 0) View.GONE else View.VISIBLE
        captions.layoutParams = (captions.layoutParams as FrameLayout.LayoutParams).apply {
            topMargin = box.y + row
            height = 40 - box.y + box.h - 70 - row
        }
        captions.show(next.words)
    }

    fun setWords(text: CharSequence) {
        words = text
        val next = coming
        if (next == null) captions.show(text) else next.words = text
    }

    /** At once, with no fade left half way. */
    private fun hideJump() {
        jump.animate().cancel()
        jump.visibility = View.GONE
        fades.mark(jump, false)
        status.animate().cancel()
        status.alpha = HEADER_ALPHA
    }

    /** A new conversation starts without the button, with no fade left over from the last one. */
    fun reset() {
        settle()
        captions.reset()
        hideJump()
    }

    /**
     * The window slides in from the right as a conversation starts and back out as it ends, under its
     * layer's own fade. The card, its captions and button move as one; the corner button stays put.
     */
    fun slide(show: Boolean) {
        if (shown == show) return
        shown = show
        settle()
        val shift = CARD_SLIDE_PX.toFloat()
        for (v in parts) {
            v.animate().cancel()
            if (show) {
                v.translationX = shift
                v.animate().translationX(0f).setDuration(CARD_SLIDE_MS)
                    .setInterpolator(PathInterpolator(0.2f, 0f, 0f, 1f)).start()
            } else {
                v.animate().translationX(shift).setDuration(CARD_SLIDE_MS * 2 / 3)
                    .setInterpolator(AccelerateInterpolator(1.5f))
                    .withEndAction { v.translationX = 0f }.start()
            }
        }
    }

    /** The window is in place already, so it does not slide in. */
    fun appear() { shown = true }

    /** The button shares its row with the status line, which steps aside while it shows. */
    private fun showJump(show: Boolean) {
        fades.fade(jump, show, ms = 240L)
        status.animate().alpha(if (show) 0f else HEADER_ALPHA).setDuration(160L).start()
    }
}
