package io.github.muserooms.ui.common

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.TextView

/**
 * One line of text too long for its view: it rests at the start, glides to the end, rests there,
 * then fades back to the start and rests again. Text that fits stays still. Nothing moves while the
 * view is off screen.
 */
internal class TextScroller(private val view: TextView) {
    private var animator: Animator? = null
    private val glideNext = Runnable { glide() }

    init {
        view.setSingleLine(true)
        view.ellipsize = null
        view.setHorizontallyScrolling(true)
        // The edges fade where text runs on: the right one at the start, the left one at the end.
        view.isHorizontalFadingEdgeEnabled = true
        view.setFadingEdgeLength(FADE_EDGE)
        view.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ -> if (r - l != oldR - oldL) restart() }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = restart()
            override fun onViewDetachedFromWindow(v: View) = stop()
        })
    }

    /** Back to the start; call it after the text changes. */
    fun restart() {
        stop()
        view.scrollTo(0, 0)
        view.alpha = 1f
        view.postDelayed(glideNext, REST_START_MS)
    }

    private fun stop() {
        view.removeCallbacks(glideNext)
        animator?.cancel()
        animator = null
    }

    private fun overflow(): Int {
        val layout = view.layout ?: return 0
        val room = view.width - view.totalPaddingLeft - view.totalPaddingRight
        return (layout.getLineWidth(0) - room).toInt().coerceAtLeast(0)
    }

    private fun glide() {
        val over = overflow()
        if (over <= 0) return
        if (!view.isShown) {
            view.postDelayed(glideNext, REST_START_MS)
            return
        }
        animator = ObjectAnimator.ofInt(view, "scrollX", 0, over).apply {
            duration = (over * 1000L / SPEED_PX_PER_S).coerceIn(MIN_GLIDE_MS, MAX_GLIDE_MS)
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) { if (!cancelled) fadeBack() }
            })
            start()
        }
    }

    /** Rests at the end, fades out, jumps to the start and fades in. */
    private fun fadeBack() {
        animator = ObjectAnimator.ofFloat(view, "alpha", 1f, 0f).apply {
            startDelay = REST_END_MS
            duration = FADE_MS
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    view.scrollTo(0, 0)
                    view.animate().alpha(1f).setDuration(FADE_MS).start()
                    view.postDelayed(glideNext, REST_START_MS + FADE_MS)
                }
            })
            start()
        }
    }

    private companion object {
        const val FADE_EDGE = 24
        const val SPEED_PX_PER_S = 45L
        const val MIN_GLIDE_MS = 1_200L
        const val MAX_GLIDE_MS = 12_000L
        const val REST_START_MS = 3_000L
        const val REST_END_MS = 1_500L
        const val FADE_MS = 280L
    }
}
