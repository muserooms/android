package io.github.muserooms.ui.full

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout

/**
 * Changes what stands in [room]. Going on, the new one pushes the old one out to the left; going back, to the right. What does not
 * follow on the old one is simply there.
 */
internal class PageTurn(private val room: FrameLayout) {
    private var shown: FullContent? = null
    private var slide: ValueAnimator? = null

    fun to(next: FullContent?) {
        val before = shown
        if (before === next) return
        // A quick second step: the one still on its way out goes at once, and the other goes on from where it is.
        val from = before?.view?.translationX ?: 0f
        slide?.end()
        shown = next
        next?.let { room.addView(it.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        val way = way(before?.place, next?.place)
        when {
            before == null -> Unit
            next == null || way == 0 -> remove(before)
            else -> push(before, next, from, way * room.width.toFloat())
        }
    }

    private fun push(old: FullContent, new: FullContent, from: Float, apart: Float) {
        old.leaving()
        fun at(x: Float) { old.view.translationX = x; new.view.translationX = x + apart }
        at(from)
        slide = ValueAnimator.ofFloat(from, -apart).apply {
            duration = MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { at(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    slide = null
                    new.view.translationX = 0f
                    remove(old)
                }
            })
            start()
        }
    }

    private fun remove(old: FullContent) {
        room.removeView(old.view)
        old.gone()
    }

    companion object {
        const val MS = 320L

        /** 1 for on, -1 for back, 0 when neither can be said. */
        fun way(from: FullContent.Place?, to: FullContent.Place?): Int = if (from == null || to == null) 0 else to.at.compareTo(from.at)
    }
}
