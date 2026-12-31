package io.github.muserooms.ui.status

import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.ui.common.roundedBg

internal const val VOLUME_HUD_W = 300
private const val SHOWN_MS = 1_600L
private const val TRACK_X = 62
private const val TRACK_W = VOLUME_HUD_W - TRACK_X - 22

/** Our own volume display: a pill with a bar, for a moment after each change. */
internal class VolumeHud(context: Context) {
    private val fill = View(context).apply { background = roundedBg(0xFFFFFFFF.toInt(), 3f, 0, 0) }
    val view = FrameLayout(context).apply {
        alpha = 0f
        background = roundedBg(0xD11C1F26.toInt(), 24f, 0x1FFFFFFF, 1)
        elevation = 12f
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_volume)
            alpha = 0.92f
        }, FrameLayout.LayoutParams(26, 26).apply { leftMargin = 18; topMargin = 11 })
        addView(View(context).apply { background = roundedBg(0x38FFFFFF, 3f, 0, 0) },
            FrameLayout.LayoutParams(TRACK_W, 6).apply { leftMargin = TRACK_X; topMargin = 21 })
        addView(fill, FrameLayout.LayoutParams(0, 6).apply { leftMargin = TRACK_X; topMargin = 21 })
    }
    private val hide = Runnable { view.animate().alpha(0f).setDuration(360L).start() }

    /** [level] from 0 to 1. The bar glides there while the pill is up already. */
    fun show(level: Float) {
        val target = (TRACK_W * level).toInt()
        val lp = fill.layoutParams as FrameLayout.LayoutParams
        if (view.alpha < 0.05f) {
            lp.width = target
            fill.layoutParams = lp
        } else {
            ValueAnimator.ofInt(lp.width, target).apply {
                duration = 160L
                addUpdateListener { lp.width = it.animatedValue as Int; fill.layoutParams = lp }
                start()
            }
        }
        view.removeCallbacks(hide)
        view.animate().alpha(1f).setDuration(200L).start()
        view.postDelayed(hide, SHOWN_MS)
    }
}
