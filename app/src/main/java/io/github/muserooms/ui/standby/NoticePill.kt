package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.INK
import io.github.muserooms.ui.common.icon
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.mint
import io.github.muserooms.ui.common.roundedBg

private const val MAX_W = 840

/**
 * How far the notice's margins push it from the middle of the screen: 0 without a widget, else into the
 * middle of the free side. [outward] is where the widget stands: -1 left, 1 right, null for no widget.
 */
internal fun noticeMargins(geo: ScreenGeometry, outward: Float?): Pair<Int, Int> {
    // Centred, so a margin moves it by its whole width: from the screen's middle to the pane's.
    val aside = geo.rightPaneX + geo.paneW / 2 - geo.designW / 2
    return when {
        outward == null -> 0 to 0
        outward > 0f -> 0 to aside
        else -> aside to 0
    }
}

/** The pill at the bottom centre of the home screen with the [StandbyNotice]; only as wide as its words. */
internal class NoticePill(context: Context, private val geo: ScreenGeometry, private val fades: Fades) {
    private val view = context.label("", 19, true).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        // Room for a long notice on its one line: the screen less the margins of the mark and clock.
        maxWidth = MAX_W
        visibility = View.GONE
    }
    private var last: StandbyNotice? = null
    /** The one whose words and colours the pill has. */
    private var dressed: StandbyNotice? = null

    /** A notice that needs attention is on the screen: the widgets stay away. */
    val holdsWidgets: Boolean get() = view.visibility == View.VISIBLE && last?.real == true

    /** For the debug log. */
    val trace: String
        get() = "pill=${view.visibility == View.VISIBLE}/music=${last?.kind == StandbyNotice.Kind.TRACK}/real=${last?.real == true}"

    /** At the bottom centre, away from the clock. */
    fun addTo(layer: FrameLayout) = layer.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, 52,
        Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = 28 })

    /** Shows [notice], or goes when it has nothing to say; [outward] as in [noticeMargins]. */
    fun show(notice: StandbyNotice, outward: Float?, onTap: () -> Unit, onHold: () -> Unit) {
        val was = dressed
        last = notice
        // Going away, the pill keeps its words and colours while it fades: emptied, it would shrink
        // to a white dot first.
        if (notice.text.isNotEmpty() && (was == null || was.text != notice.text || was.calm != notice.calm || was.icon != notice.icon)) dress(notice)
        place(outward)
        fades.fade(view, notice.text.isNotEmpty(), rise = 8f)
        view.setOnClickListener { onTap() }
        view.setOnLongClickListener(if (notice.wifiOnHold) View.OnLongClickListener { onHold(); true } else null)
    }

    /** The home screen's hints (how to get a room, tap to talk) are not for a call. */
    fun hide() = fades.fade(view, false, rise = 8f)

    private fun dress(notice: StandbyNotice) {
        dressed = notice
        val calm = notice.calm
        view.text = notice.text
        view.setPadding(24, 0, 24, 0)
        // Deep enough to read on the white empty room as well as on Muse's rooms.
        view.background = roundedBg(if (calm) 0xA61B2338.toInt() else mint, 26f, if (calm) 0x33FFFFFF else 0, if (calm) 1 else 0)
        view.setTextColor(if (calm) Color.WHITE else INK)
        when (notice.icon) {
            StandbyNotice.Icon.TRACK -> view.icon(R.drawable.ic_music_note, 24, Color.WHITE)
            StandbyNotice.Icon.UPDATE -> view.icon(R.drawable.ic_update, 24, Color.WHITE)
            StandbyNotice.Icon.MIC -> view.icon(R.drawable.ic_mic, 28, INK)
            null -> view.setCompoundDrawables(null, null, null, null)
        }
    }

    /** At the bottom centre; beside a widget in the middle of the free side, not under the card. */
    fun place(outward: Float?) {
        val lp = view.layoutParams as FrameLayout.LayoutParams
        val (left, right) = noticeMargins(geo, outward)
        if (lp.leftMargin == left && lp.rightMargin == right) return
        lp.leftMargin = left
        lp.rightMargin = right
        view.layoutParams = lp
        view.maxWidth = if (outward != null) geo.paneW else MAX_W
        // On the screen already: it fades in at its new place.
        if (fades.target(view) == true && view.visibility == View.VISIBLE) {
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(420L).start()
        }
    }
}
