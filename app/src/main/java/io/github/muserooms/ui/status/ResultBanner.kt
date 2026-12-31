package io.github.muserooms.ui.status

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.INK
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.mint
import io.github.muserooms.ui.common.roundedBg

/** What came of a command, in words at the bottom for a few seconds. */
internal class ResultBanner(private val context: Context, private val geo: ScreenGeometry) {
    /** On top of everything, in design units. Takes no touches itself. */
    val layer = FrameLayout(context)
    private var shown: TextView? = null

    fun show(message: String) {
        shown?.let { layer.removeView(it) }
        val banner = context.label(message, 23, true).apply {
            setTextColor(INK)
            background = roundedBg(mint, 25f)
            setPadding(24, 12, 24, 12)
            maxWidth = geo.designW - 96
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        shown = banner
        val layout = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        layout.bottomMargin = 32
        layer.addView(banner, layout)
        banner.postDelayed({
            if (shown === banner) {
                layer.removeView(banner)
                shown = null
            }
        }, 5_000L)
    }
}
