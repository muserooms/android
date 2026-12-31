package io.github.muserooms.ui.status

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.muserooms.R
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundedBg

internal const val MIC_HINT_W = 260
/**
 * Where the Echo Show 5's top (mic) button sits above the screen, in design units (screen
 * px on its 960x480 panel). Other devices have no such button where this points.
 */
internal const val MIC_BUTTON_X = 305
private const val PILL_COLOR = 0xE61C1F26.toInt()

/** When the hint about the mic button shows: all through a call with the mic off, and for a moment after a tap to talk. Times are uptime. */
internal class MicHintTime {
    private var until = 0L

    /** Somebody wanted to talk. */
    fun ask(now: Long) { until = now + ASKED_MS }

    fun shows(st: MuseRoomsUiState, now: Long): Boolean {
        if (!st.hardwareMicMuted) until = 0L
        return st.hardwareMicMuted && (inCall(st) || now < until)
    }

    /** In how long to look again, while it [shows]; null when only a change of the state ends it. */
    fun lookAgainMs(st: MuseRoomsUiState, now: Long): Long? = if (inCall(st)) null else until - now + 20L

    private fun inCall(st: MuseRoomsUiState) = st.effectiveStage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE

    private companion object {
        const val ASKED_MS = 3_000L
    }
}

/**
 * Points at the device's top (mic) button, like a hardware-button hint on a tablet: shown
 * only when talking is wanted and the mic is off. A small pill under the top edge with a
 * notch pointing up at the button. [state] is the app's state now.
 */
internal class MicHint(context: Context, private val fades: Fades, private val state: () -> MuseRoomsUiState) {
    private val time = MicHintTime()
    private val tick = Runnable { update(state()) }

    val view = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        alpha = 0f
        visibility = View.GONE
        addView(ImageView(context).apply {
            setImageBitmap(Bitmap.createBitmap(18, 9, Bitmap.Config.ARGB_8888).also { b ->
                val path = Path().apply { moveTo(0f, 9f); lineTo(9f, 0f); lineTo(18f, 9f); close() }
                Canvas(b).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PILL_COLOR })
            })
        }, LinearLayout.LayoutParams(18, 9))
        addView(context.label(context.getString(R.string.mic_hint_press), 17, true).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundedBg(PILL_COLOR, 17f, 0, 0)
            setPadding(18, 0, 18, 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 34))
    }

    /** Somebody wants to talk while the mic is off. */
    fun flash() {
        time.ask(SystemClock.uptimeMillis())
        update(state())
    }

    fun update(st: MuseRoomsUiState) {
        val now = SystemClock.uptimeMillis()
        val show = time.shows(st, now)
        view.removeCallbacks(tick)
        if (show) time.lookAgainMs(st, now)?.let { view.postDelayed(tick, it) }
        fades.fade(view, show, ms = 300L)
    }
}
