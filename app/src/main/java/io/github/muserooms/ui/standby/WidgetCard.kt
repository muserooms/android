package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.muserooms.ui.common.CARD_RADIUS
import io.github.muserooms.ui.common.SIDE_CARD_IN_DELAY_MS
import io.github.muserooms.ui.common.SIDE_CARD_IN_MS
import io.github.muserooms.ui.common.SIDE_CARD_OUT_MS
import io.github.muserooms.ui.common.SIDE_CARD_SHIFT_PX
import io.github.muserooms.ui.common.WIDGET_GLASS_TINT
import io.github.muserooms.ui.common.roundedBg
import io.github.muserooms.ui.glass.CardGlass

/** The widget card of the home screen with the dots of its stack: shows a page, a picture or the music card. */
internal class WidgetCard(
    private val context: Context,
    glass: CardGlass,
    private val pages: WidgetPages,
    private val player: NowPlayingCard,
    /** A plain tap, at this x in [view]'s parent. */
    onTap: (Float) -> Unit,
    /** A swipe up (1) or down (-1). */
    onFlip: (Int) -> Unit,
    /** The card has just come or gone, before it moves: the date and the notice find their place. */
    private val onUpChanged: () -> Unit,
) {
    val view: FrameLayout = glass.frost(FrameLayout(context), CARD_RADIUS, WIDGET_GLASS_TINT).apply { visibility = View.GONE }
    /** Beside the card; the home screen places them. */
    val dots = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        visibility = View.GONE
    }
    private val image = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private var web: WebView? = null
    /** What is on the card. */
    var shown: SideCard? = null
        private set
    /** The card is on the screen or coming in. */
    var up = false
        private set

    init {
        view.addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // No shadow and no rim: the glass alone sets the card off the scene.
        // Like a stack on iOS: a swipe up or down on the card flips to the next widget on that side.
        val flips = android.view.GestureDetector(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            // A plain tap still goes to the room, as before the stack.
            override fun onSingleTapUp(e: MotionEvent): Boolean { onTap(view.x + e.x); return true }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (kotlin.math.abs(vy) < 500f || kotlin.math.abs(vy) < kotlin.math.abs(vx)) return false
                onFlip(if (vy < 0) 1 else -1)
                return true
            }
        })
        // Over the page: widget pages have no buttons, so the card takes the touches for the stack.
        view.addView(View(context).apply {
            elevation = 1f
            setOnTouchListener { _, ev -> flips.onTouchEvent(ev) }
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Above that, the now-playing card: its buttons take their taps, and the rest falls through to the stack.
        view.addView(player.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    /** Puts [what] on the card; null leaves the old one there while the card goes away. */
    fun put(what: SideCard?) {
        shown = what
        if (what != null) load(what)
    }

    private fun load(what: SideCard) {
        player.view.visibility = if (what == SideCard.Player) View.VISIBLE else View.GONE
        when (what) {
            is SideCard.Page -> web = pages.bind(view, image, web, what.widget)
            SideCard.Player -> {
                // Put away the page or picture the card showed before.
                web?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
                image.tag = null
                image.setImageDrawable(null)
                player.bind()
            }
        }
    }

    /** The page is of no use any more. True when it was this card's: [reload] it after a moment. */
    fun letGo(gone: WebView): Boolean {
        if (gone !== web) return false
        web = null
        return true
    }

    fun reload() {
        if (web == null) (shown as? SideCard.Page)?.takeIf { it.widget.html }?.let(::load)
    }

    fun destroy() {
        web?.destroy()
        web = null
    }

    /** Which way the shown widget card came in from, so that it leaves the same way. */
    private var out = 1f
    /** Which way is out for the widget card: +1 for a right widget, -1 for a left one. */
    fun outward(): Float {
        shown?.let { return if (it.right) 1f else -1f }
        val lp = view.layoutParams as FrameLayout.LayoutParams
        val parentW = (view.parent as? View)?.width?.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        return if (lp.leftMargin + lp.width / 2 > parentW / 2) 1f else -1f
    }

    /**
     * Like the talk card, the widget card slides in from its own screen edge as it fades in, and
     * slides back out to that edge as it fades out, with the same timing. The stack dots move with it.
     */
    fun slide(show: Boolean) {
        if (show == up) return
        up = show
        onUpChanged()
        if (show) out = outward()
        val shift = SIDE_CARD_SHIFT_PX * out
        val moving = listOf<View>(view, dots)
        moving.forEach { it.animate().cancel() }
        if (show) {
            moving.forEach { it.translationX = shift }
            // A flip through the stack cut off by the card's going leaves it moved up or down.
            view.translationY = 0f
            view.alpha = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            view.visibility = View.VISIBLE
            val delay = SIDE_CARD_IN_DELAY_MS
            val ease = android.view.animation.DecelerateInterpolator(1.6f)
            dots.animate().translationX(0f).setDuration(SIDE_CARD_IN_MS).setStartDelay(delay).setInterpolator(ease)
                .withEndAction(null).start()
            view.animate().alpha(1f).translationX(0f).setDuration(SIDE_CARD_IN_MS)
                .setStartDelay(delay).setInterpolator(ease).withEndAction(null).start()
        } else {
            val away = android.view.animation.AccelerateDecelerateInterpolator()
            dots.animate().translationX(shift).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L).setInterpolator(away)
                .withEndAction { dots.translationX = 0f }.start()
            view.animate().alpha(0f).translationX(shift).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L)
                .setInterpolator(away)
                .withEndAction { gone() }.start()
        }
    }

    private fun gone() {
        view.visibility = View.GONE
        view.translationX = 0f
        // A hidden page would keep its timers and renderer (tens of MB) alive; drop it.
        web?.let {
            view.removeView(it)
            it.destroy()
            // The same widget coming back (after a drag) must load its page again.
            shown = null
        }
        web = null
    }

    /** Out in the direction of the swipe, [change] what the card shows, and in from the other side. */
    fun flip(dir: Int, change: () -> Unit) {
        val shift = 36f * dir
        view.animate().cancel()
        // To its place from the side, too: it may still be sliding in.
        view.animate().translationX(0f).translationY(-shift).alpha(0f).setStartDelay(0L).setDuration(150L)
            .setInterpolator(android.view.animation.AccelerateInterpolator()).withEndAction {
                change()
                view.translationY = shift
                view.animate().translationY(0f).alpha(1f).setDuration(280L)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).withEndAction(null).start()
            }.start()
    }

    /** Small dots beside the card, one per widget on its side ([list]), when there is more than one. */
    fun updateDots(due: SideCard?, list: List<SideCard>) {
        if (list.size < 2) { dots.visibility = View.GONE; return }
        val lp = view.layoutParams as FrameLayout.LayoutParams
        (dots.layoutParams as FrameLayout.LayoutParams).apply {
            leftMargin = lp.leftMargin + lp.width + 4; topMargin = lp.topMargin; height = lp.height
        }.also { dots.layoutParams = it }
        if (dots.childCount != list.size) {
            dots.removeAllViews()
            repeat(list.size) {
                dots.addView(View(context).apply { background = roundedBg(Color.WHITE, 4f); elevation = 3f },
                    LinearLayout.LayoutParams(8, 8).apply { setMargins(0, 5, 0, 5) })
            }
        }
        val at = list.indexOfFirst { it.name == due?.name }
        for (k in 0 until dots.childCount) dots.getChildAt(k).alpha = if (k == at) 1f else 0.5f
        dots.visibility = if (up) View.VISIBLE else View.GONE
    }
}
