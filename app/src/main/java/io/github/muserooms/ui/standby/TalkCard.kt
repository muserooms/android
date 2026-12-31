package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.ui.call.CAPTION_FADE_PX
import io.github.muserooms.ui.call.emphasiseLatest
import io.github.muserooms.ui.common.label

/**
 * The talk card: where a call's captions sit, with the last conversation and a tap to talk ([onTap]).
 * It comes when the owner slides Muse left. Its window is the one the call has too (CardWindow), so a
 * call started here keeps the same window.
 */
internal class TalkCard(private val context: Context, onTap: () -> Unit) {
    val view = FrameLayout(context).apply {
        visibility = View.GONE
        setOnClickListener { onTap() }
    }
    private val words = LastTalkView(context, context.label("", 22).apply {
        setLineSpacing(0f, 1.25f)
        setTextColor(Color.WHITE)
        setPadding(0, 24, 0, 0)
    }, CAPTION_FADE_PX) { view.performClick() }
    private val hint = context.label("", 19, true).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(0xD9FFFFFF.toInt())
    }
    /** The owner slid Muse left to it. */
    var open = false
        private set
    /** When a tap here started a call, so the card turns into the call's card in place; 0 for none. */
    var calledAt = 0L

    init {
        // From the card's top edge, so old lines fade out inside it.
        view.addView(words, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(24, 0, 24, 76) })
        view.addView(hint, FrameLayout.LayoutParams(MATCH_PARENT, 52, Gravity.BOTTOM).apply { setMargins(24, 0, 24, 14) })
    }

    /** Comes in with the [lastTalk], which may be blank. */
    fun show(lastTalk: String, museName: String) {
        open = true
        words.show(emphasiseLatest(lastTalk))
        hint.text = context.getString(R.string.talk_card_hint, museName)
        // Alone it stands in the middle, else under the last conversation.
        val alone = lastTalk.isBlank()
        hint.gravity = if (alone) Gravity.CENTER else Gravity.CENTER_VERTICAL or Gravity.START
        (hint.layoutParams as FrameLayout.LayoutParams).let { lp ->
            lp.gravity = if (alone) Gravity.CENTER_VERTICAL else Gravity.BOTTOM
            lp.bottomMargin = if (alone) 0 else 14
            hint.layoutParams = lp
        }
        view.translationX = 60f
        view.alpha = 0f
        view.visibility = View.VISIBLE
        view.animate().translationX(0f).alpha(1f).setDuration(520L).setStartDelay(120L)
            .setInterpolator(DecelerateInterpolator(1.6f)).withEndAction(null).start()
    }

    fun hide() {
        open = false
        view.animate().translationX(60f).alpha(0f).setDuration(320L).setStartDelay(0L)
            .withEndAction { view.visibility = View.GONE }.start()
    }

    /** The call's card has taken its place. */
    fun giveWay() {
        view.animate().cancel()
        view.visibility = View.GONE
    }
}
