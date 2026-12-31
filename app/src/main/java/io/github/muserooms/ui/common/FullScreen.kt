package io.github.muserooms.ui.common

import android.app.Activity
import android.app.KeyguardManager
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.screen.fitScreenGeometry

/** Keeps [activity] on the whole screen: awake, over the lock screen, without Android's bars, and laid out for its size. */
internal class FullScreen(private val activity: Activity) {
    fun wake() {
        activity.setShowWhenLocked(true)
        activity.setTurnScreenOn(true)
        activity.getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(activity, null)
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    fun hideBars() {
        activity.window.insetsController?.let { ctrl ->
            ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /** Once the window has settled at a size [geo] was not made for: makes the activity anew, for that size. */
    fun follow(root: View, geo: ScreenGeometry) {
        val fit = Runnable {
            val bars = root.rootWindowInsets?.isVisible(WindowInsets.Type.systemBars()) ?: true
            if (!activity.isDestroyed && !bars && fitScreenGeometry(activity, root.width, root.height)) activity.recreate()
        }
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            v.removeCallbacks(fit)
            if (geo.misses(v.width, v.height)) v.postDelayed(fit, FIT_SCREEN_MS)
        }
    }

    private companion object {
        /** Bars that come and go change the window for a moment. */
        const val FIT_SCREEN_MS = 700L
    }
}
