package io.github.muserooms.ui.call

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.text.Spanned
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Height of the soft fades that show there are more captions above or below: about a line and a half. */
internal const val CAPTION_FADE_PX = 72
/** How far the lines stand apart, in their own height. */
internal const val CAPTION_SPACING = 1.36f
/** How quickly the captions catch up with a new line (about 90% in 2.3 of these). */
private const val CAPTION_FOLLOW_TAU_MS = 90f
/** Blank space under the newest line when it is at rest. */
private const val CAPTION_REST_PX = 42
private const val CAPTION_TOP_INSET_PX = 18
/** This close to the end counts as showing the newest line. */
private const val CAPTION_AT_LATEST_PX = 12
/** Left alone this long, captions read back follow along again. */
private const val CAPTION_RESUME_MS = 4_000L

/** How far to move in a frame of [dtMs] toward a line [distance] away: ever slower, but never standing still before it. */
internal fun captionStep(distance: Int, dtMs: Long): Int {
    val step = (distance * (1f - exp(-dtMs / CAPTION_FOLLOW_TAU_MS))).toInt()
    return if (step == 0) (if (distance > 0) 1 else -1) else step
}

/**
 * Words that grow at the bottom, as Siri shows them: it glides along with the newest line until the owner
 * scrolls up to read back, and again after a while or once they are back at the end.
 * [onReadingBack] tells when that starts (true) and ends.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class CaptionsView(
    context: Context,
    private val scope: CoroutineScope,
    private val onReadingBack: (Boolean) -> Unit,
) : ScrollView(context) {
    private val words = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 26f)
        setLineSpacing(0f, CAPTION_SPACING)
        letterSpacing = 0.01f
        setTextColor(0xFFFFFFFF.toInt())
        setShadowLayer(12f, 0f, 1f, 0x40000000)
        gravity = Gravity.START
    }
    /** The picture under the finger, for the click that may follow. */
    private var touched: String? = null
    private var readingBack = false
    private var resumeJob: Job? = null
    private var followLastMs = 0L

    /**
     * Eases the captions toward their newest line, frame by frame. Words arrive in many small
     * pieces; restarting an animation for each one moved the text in jerky steps, while this
     * follower simply keeps going toward the latest end and settles there.
     */
    private val follow = object : Runnable {
        override fun run() {
            if (readingBack) return
            val target = bottomY()
            val y = scrollY
            val d = target - y
            if (abs(d) <= 1) {
                scrollTo(0, target)
                followLastMs = 0L
                return
            }
            val now = SystemClock.uptimeMillis()
            val dt = if (followLastMs == 0L) 16L else (now - followLastMs).coerceIn(1L, 64L)
            followLastMs = now
            scrollTo(0, y + captionStep(d, dt))
            postOnAnimation(this)
        }
    }

    /** Draws the words again while a picture among them fades in. */
    private val fadeIn = object : Runnable {
        override fun run() {
            words.invalidate()
            val text = words.text as? Spanned ?: return
            val now = SystemClock.uptimeMillis()
            if (text.getSpans(0, text.length, CaptionPictureSpan::class.java).any { it.item.alpha(now) < 255 }) postOnAnimation(this)
        }
    }

    init {
        // No padding: the fades end at the view's own edges. In padding, words drew unfaded
        // and were cut at the edge.
        isVerticalScrollBarEnabled = false
        // Only a real drag counts as reading back; a tap leaves the captions following along.
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downY = 0f
        var downX = 0f
        setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; touched = pictureAt(downX, downY) }
                MotionEvent.ACTION_MOVE -> if (abs(ev.y - downY) > slop &&
                    bottomY() > wordsTopY() &&  // all of it already shows: nothing to read back
                    bottomY() - scrollY > CAPTION_AT_LATEST_PX
                ) {
                    readingBack = true
                    onReadingBack(true)
                    scheduleResume()
                }
                // A view that scrolls never makes a click of a tap by itself.
                MotionEvent.ACTION_UP -> if (abs(ev.y - downY) <= slop && abs(ev.x - downX) <= slop &&
                    ev.eventTime - ev.downTime < ViewConfiguration.getLongPressTimeout()
                ) performClick()
            }
            false
        }
        // Back at the newest words by hand: follow along again, as the button would.
        setOnScrollChangeListener { _, _, y, _, _ ->
            if (readingBack && bottomY() - y <= CAPTION_AT_LATEST_PX) {
                resumeJob?.cancel()
                readingBack = false
                onReadingBack(false)
                glideToLatest()
            }
        }
        // Words that came before the card was laid out: the follower had stopped at the old end.
        words.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop && !readingBack) glideToLatest()
        }
        addView(words, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(CAPTION_FADE_PX)
        // Like Siri: the newest words sit at the bottom and the conversation grows upward.
        // A blank space one card tall above the words lets even the first line sit at the
        // bottom by scrolling, so every new line moves up the same smooth way.
        addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val h = bottom - top
            if (h != oldBottom - oldTop && words.paddingTop != h) {
                words.setPadding(0, h, 0, CAPTION_REST_PX)
                post { scrollTo(0, bottomY()) }
            }
        }
    }

    /** Calls [onPicture] for a tap on a picture, by its id, and [onTap] for one on anything else. */
    fun onTaps(onPicture: (String) -> Unit, onTap: () -> Unit) = setOnClickListener {
        val picture = touched
        touched = null
        if (picture != null) onPicture(picture) else onTap()
    }

    private fun pictureAt(x: Float, y: Float): String? {
        val text = words.text as? Spanned ?: return null
        val layout = words.layout ?: return null
        val inWords = y.toInt() + scrollY - words.top - words.totalPaddingTop
        if (inWords !in 0 until layout.height) return null
        val line = layout.getLineForVertical(inWords)
        return text.getSpans(layout.getLineStart(line), layout.getLineEnd(line), CaptionPictureSpan::class.java)
            .firstOrNull { x - words.left - words.totalPaddingLeft - layout.getPrimaryHorizontal(text.getSpanStart(it)) in 0f..it.w.toFloat() }?.item?.id
    }

    fun show(text: CharSequence) {
        words.text = text
        removeCallbacks(fadeIn)
        fadeIn.run()
        if (!readingBack) post { glideToLatest() }
    }

    /** Back to the newest words, as the button asks. */
    fun toLatest() {
        readingBack = false
        onReadingBack(false)
        post { glideToLatest() }
    }

    /** Follows along again without a word to [onReadingBack]: for a new conversation. */
    fun reset() { readingBack = false }

    // The words fade to clear toward an edge only while there are more of them past it, over a
    // length that grows with how much is hidden, so a line is never cut by a hard edge.
    override fun getBottomFadingEdgeStrength() =
        ((bottomY() - scrollY).toFloat() / CAPTION_FADE_PX).coerceIn(0f, 1f)

    override fun getTopFadingEdgeStrength() =
        ((scrollY - wordsTopY()).toFloat() / CAPTION_FADE_PX).coerceIn(0f, 1f)

    // Drags and flings stop at the first line instead of running on into the blank space
    // above it. The follower uses scrollTo, so it still glides up through that space.
    override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
        val top = minOf(wordsTopY(), bottomY(), this.scrollY)
        super.onOverScrolled(scrollX, scrollY.coerceAtLeast(top), clampedX, clampedY)
    }

    private fun bottomY(): Int {
        val child = getChildAt(0) ?: return 0
        return (child.height + paddingTop + paddingBottom - height).coerceAtLeast(0)
    }

    /** Where the captions are scrolled to when their first line sits at the top of the card. */
    private fun wordsTopY(): Int = (words.paddingTop - CAPTION_TOP_INSET_PX).coerceAtLeast(0)

    private fun glideToLatest() {
        removeCallbacks(follow)
        followLastMs = 0L
        postOnAnimation(follow)
    }

    private fun scheduleResume() {
        resumeJob?.cancel()
        resumeJob = scope.launch {
            delay(CAPTION_RESUME_MS)
            toLatest()
        }
    }
}
