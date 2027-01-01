package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Bitmap
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.muserooms.R
import io.github.muserooms.notice.Notice
import io.github.muserooms.notice.NoticeId
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.CARD_RADIUS
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.glass.CardGlass

/** The notices that come: up to two cards where the clock stands, over the widget's column, newest below. */
internal class PhoneNoticeCards(
    private val context: Context,
    private val geo: ScreenGeometry,
    private val glass: CardGlass,
    /** A touch on a card. */
    private val onTouched: () -> Unit,
    /** The owner swiped this notice away. */
    private val onDismiss: (NoticeId) -> Unit,
    /** A card was let go: [show] them again. */
    private val onReleased: () -> Unit,
    /** The first notice came, or the last one went. */
    private val onUpChanged: () -> Unit,
) {
    val layer = FrameLayout(context)
    // A window over the clock that clips: a card rises into it at its lower edge and leaves at the top.
    private val stack = FrameLayout(context)
    private val cards = LinkedHashMap<NoticeId, FrameLayout>()
    /** At least one notice shows. */
    var up = false
        private set

    init {
        layer.place(stack, geo.leftPaneX, 0, geo.paneW, TOP + 2 * CARD_H + GAP + 2)
    }

    /** Shows [list], newest first, over the [right] or left column; [columnFree] when no widget stands there. */
    fun show(list: List<Notice>, icons: Map<String, Bitmap>, right: Boolean, columnFree: Boolean) {
        val x = if (right) geo.designW - geo.leftPaneX - geo.paneW else geo.leftPaneX
        (stack.layoutParams as FrameLayout.LayoutParams).let { lp ->
            if (lp.leftMargin != x) { lp.leftMargin = x; stack.layoutParams = lp }
        }
        val step = (CARD_H + GAP).toFloat()
        // The first notice over an empty column waits for the scene to pan aside first.
        val panFirst = !up && list.isNotEmpty() && columnFree
        val delay = if (panFirst) PAN_WAIT_MS else 0L
        // Every card moves as one list scrolling up a row: the same time and the same curve, all at once.
        // Gone from the list: up a row and out. A swiped card has already left.
        cards.keys.filter { id -> list.none { it.id == id } }.forEach { id ->
            val card = cards.remove(id)!!
            card.setOnTouchListener(null)
            card.animate().cancel()
            card.animate().translationY(card.translationY - step).alpha(0f).noticeMotion()
                .withEndAction { drop(card) }.start()
        }
        // Oldest on top, the newest under it, nearest the widget; a third pushes the top one out.
        list.reversed().forEachIndexed { i, n -> showOne(n, icons[n.app.key], i * step, step, delay) }
        val nowUp = list.isNotEmpty()
        if (up != nowUp) {
            up = nowUp
            onUpChanged()
        }
    }

    private fun showOne(n: Notice, icon: Bitmap?, y: Float, step: Float, delay: Long) {
        val card = cards[n.id]
        if (card == null) {
            // In from a row below, rising out of the window's lower edge.
            val fresh = build(n, icon)
            stack.place(fresh, 0, TOP, geo.paneW, CARD_H)
            fresh.translationY = y + step
            fresh.alpha = 0f
            fresh.animate().translationY(y).alpha(1f).noticeMotion().setStartDelay(delay).start()
            cards[n.id] = fresh
        } else {
            if (card.translationY != y && card.tag != DRAGGING) {
                card.animate().translationY(y).alpha(1f).noticeMotion().start()
            }
            icon?.let { bmp -> (card.findViewWithTag<ImageView>(NOTICE_ICON))?.let { if (it.drawable == null) showNoticeIcon(it, bmp) } }
        }
    }

    /** The one motion every notice card shares. */
    private fun android.view.ViewPropertyAnimator.noticeMotion() =
        setDuration(MOVE_MS).setStartDelay(0L).setInterpolator(EASE)

    private fun drop(card: FrameLayout) {
        stack.removeView(card)
        glass.forget(card)
    }

    /** One notice: the app's icon (or its initial), the title, the first line of the message, and "now". */
    private fun build(n: Notice, icon: Bitmap?): FrameLayout {
        val card = glass.frost(FrameLayout(context), CARD_RADIUS, GLASS_TINT)
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding((CARD_H - 44) / 2, 0, 20, 0)
        }
        val name = n.appName.ifEmpty { n.app.id.substringAfterLast('.') }
        row.addView(context.appBadge(n.app.key, name, icon, 22, 10f), LinearLayout.LayoutParams(44, 44))
        val text = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        // On one baseline, so the small "now" sits level with the title's letters.
        val top = LinearLayout(context)
        val title = n.title.ifEmpty { name }
        top.addView(context.label(title, 18, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        top.addView(context.label(context.getString(R.string.notice_now), 14).apply {
            setTextColor(0x8CFFFFFF.toInt())
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = 10 })
        text.addView(top, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        if (n.message.isNotEmpty()) {
            text.addView(context.label(n.message, 16).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(0xD9FFFFFF.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = 3 })
        }
        // The icon has the same space on all four sides: above and below it, before it, and up to the text.
        row.addView(text, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (CARD_H - 44) / 2 })
        card.addView(row, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        card.setOnTouchListener(swipe(n.id))
        return card
    }

    /** A swipe up puts a notice away, as on a phone; a short or downward drag springs back. A tap does nothing. */
    private fun swipe(id: NoticeId): View.OnTouchListener {
        var startY = 0f
        var baseY = 0f
        var tracker: android.view.VelocityTracker? = null
        return View.OnTouchListener { v, ev ->
            onTouched()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.tag = DRAGGING
                    startY = ev.rawY
                    baseY = v.translationY
                    tracker = android.view.VelocityTracker.obtain().apply { addMovement(ev) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    // Upward only; a pull down barely moves, so it reads as held in place.
                    val dy = (ev.rawY - startY) / geo.scale
                    v.translationY = baseY + if (dy < 0) dy else dy * 0.15f
                    if (dy < 0) v.alpha = (1f + dy / (CARD_H * 1.5f)).coerceIn(0.2f, 1f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(ev)
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle(); tracker = null
                    v.tag = null
                    val dy = (ev.rawY - startY) / geo.scale
                    if (ev.actionMasked == MotionEvent.ACTION_UP && swipedAway(dy, vy)) {
                        cards.remove(id)
                        v.setOnTouchListener(null)
                        // On up and out from where the finger let go; a quick flick leaves sooner.
                        v.animate().translationY(-(TOP + CARD_H).toFloat()).alpha(0f)
                            .setDuration(if (vy < -1500f) 180L else 260L).setStartDelay(0L)
                            .setInterpolator(android.view.animation.DecelerateInterpolator(1.2f))
                            .withEndAction { drop(v as FrameLayout) }.start()
                        onDismiss(id)
                    } else {
                        v.animate().translationY(baseY).alpha(1f).noticeMotion().start()
                        // A notice that came while it was held moved the others: this one goes to its place now.
                        onReleased()
                    }
                }
            }
            true
        }
    }

    companion object {
        /** Where the first stands, their height and the space between two. */
        private const val TOP = 16
        private const val CARD_H = 72
        private const val GAP = 8
        /** One row's move: the stack scrolling, a card coming in or going out. */
        private const val MOVE_MS = 460L
        /** The scene's pan takes 1.1 s, most of it at the start: the first card comes in as it settles. */
        private const val PAN_WAIT_MS = 450L
        private const val GLASS_TINT = 0xA0141822.toInt()
        private const val DRAGGING = "notice-dragging"
        /** Quick off the mark and a long, soft settle (Material's emphasized decelerate). */
        private val EASE by lazy { android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f) }

        /** Whether a card let go after moving [dy] (design units) at [vy] px a second leaves: far enough up, or flicked. */
        internal fun swipedAway(dy: Float, vy: Float): Boolean = dy < -CARD_H * 0.35f || (dy < -12f && vy < -600f)
    }
}
