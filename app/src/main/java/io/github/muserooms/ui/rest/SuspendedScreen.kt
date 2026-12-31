package io.github.muserooms.ui.rest

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.place

private const val TIP_MS = 5_000L

/** Muse's VM is suspended: a calm page, or only Muse's own sleeping clip, with the words at a tap. */
internal class SuspendedScreen(context: Context, geo: ScreenGeometry) {
    // The lake and its veil, used when Muse has not saved a "sleeping" clip of its own.
    private val backdrop = FrameLayout(context).apply {
        addView(ImageView(context).apply {
            setImageResource(R.drawable.lake)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, MATCH_PARENT, MATCH_PARENT)
        addView(View(context).apply { setBackgroundColor(0xC209152D.toInt()) }, MATCH_PARENT, MATCH_PARENT)
    }
    // A calm status page: one clear line and a short hint; the mark at top left shows the state.
    private val title = context.label(context.getString(R.string.suspended_title), 34, true).apply { letterSpacing = 0.01f }
    private val hint = context.label(context.getString(R.string.suspended_hint), 20).apply { alpha = 0.65f }

    // Over Muse's sleeping clip the words stay away until a tap, then leave on their own.
    // The tip: the whole screen greys over and the words fade in, then it all fades away.
    private val tip = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(0xC22A2C31.toInt())
        setPadding(0, 32, 0, 0)
        alpha = 0f
        // A soft white title over a light grey hint, a little below the middle.
        addView(context.label(context.getString(R.string.suspended_title), 30).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xFFF4F5F7.toInt())
            letterSpacing = 0.02f
        }, LinearLayout.LayoutParams(MATCH_PARENT, 44))
        addView(context.label(context.getString(R.string.suspended_hint), 18).apply {
            setTextColor(0xFFD9DCE2.toInt())
            letterSpacing = 0.02f
        }, LinearLayout.LayoutParams(MATCH_PARENT, 28).apply { topMargin = 14 })
    }
    private val hideTip = Runnable { tip.animate().alpha(0f).setDuration(700L).start() }
    private var clipShows = false

    val view = FrameLayout(context).apply {
        visibility = View.GONE
        addView(backdrop, MATCH_PARENT, MATCH_PARENT)
        // A little below the middle, as at 960x480.
        val mid = (geo.designH - ScreenGeometry.DESIGN_H) / 2
        place(title, 0, mid + 186, geo.designW, 50)
        place(hint, 0, mid + 244, geo.designW, 32)
        addView(tip, MATCH_PARENT, MATCH_PARENT)
        setOnClickListener {
            if (!clipShows) return@setOnClickListener
            removeCallbacks(hideTip)
            tip.animate().alpha(1f).setDuration(450L).start()
            postDelayed(hideTip, TIP_MS)
        }
    }

    /** With Muse's own sleeping clip the room alone says it: no lake, no words, just the faint mark. */
    fun setSleepClip(on: Boolean) {
        if (on == clipShows) return
        clipShows = on
        val v = if (on) View.GONE else View.VISIBLE
        listOf(backdrop, title, hint).forEach { it.visibility = v }
        view.removeCallbacks(hideTip)
        tip.alpha = 0f
    }
}
