package io.github.muserooms.ui.common

import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator

/** Fades views in and out, once per change of target. It remembers where each view is heading, for the whole screen. */
internal class Fades {
    private val targets = HashMap<View, Boolean>()

    /** Whether [view] is shown or on its way to it; null when nothing has faded or [mark]ed it yet. */
    fun target(view: View): Boolean? = targets[view]

    /** [view] was shown or hidden some other way: the next [fade] starts from there. */
    fun mark(view: View, shown: Boolean) { targets[view] = shown }

    /** Fades [view] in or out once per change of target, like a polished product would. */
    fun fade(view: View, show: Boolean, ms: Long = 420L, rise: Float = 0f) {
        if (settled(view, show)) return
        targets[view] = show
        view.animate().cancel()
        if (show) {
            if (view.visibility != View.VISIBLE) {
                view.alpha = 0f
                view.translationY = rise
                view.visibility = View.VISIBLE
            }
            view.animate().alpha(1f).translationY(0f).setDuration(ms)
                .setInterpolator(DecelerateInterpolator(1.5f)).withEndAction(null).start()
        } else if (view.visibility == View.VISIBLE) {
            view.animate().alpha(0f).translationY(-rise).setDuration(ms * 2 / 3)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction { view.visibility = View.GONE; view.translationY = 0f }.start()
        }
    }

    /** [view] is already as [show] asks, or on its way there. */
    fun settled(view: View, show: Boolean): Boolean =
        targets[view] == show && (view.visibility == View.VISIBLE) == show
}
