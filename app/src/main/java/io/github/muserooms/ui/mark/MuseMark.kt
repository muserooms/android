package io.github.muserooms.ui.mark

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.state.MuseBusy
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.MUSE_BLUE

private const val WORK_SWEEP_MS = 1800L
/** Slower than "working": trying to connect is a wait, not Muse at work. */
private const val CONNECT_SWEEP_MS = 2600L

/**
 * Muse's mark at the top left. Online: Muse blue. At work (thinking or waking in a call, or using
 * this device's commands): a light band sweeps across the bars. Offline or reconnecting: grey, with
 * a band while it tries. Suspended: solid white, still. [MarkState] says which; [state] is the app's state now.
 */
internal class MuseMark(context: Context, private val art: MarkArt, private val state: () -> MuseRoomsUiState) {
    val view = ImageView(context).apply {
        setImageBitmap(art.plain(MUSE_BLUE, false))
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = context.getString(R.string.cd_settings)
    }
    private var now: MarkState? = null
    private var shown = false
    private var pulse: ValueAnimator? = null
    /** A sweep left to run off its last pass; cancelled when the mark changes again. */
    private var trail: ValueAnimator? = null
    private val level = MarkLevel()
    private val recheck = Runnable { refresh() }

    /** Shows [st]; hidden in setup and over muse.ai. */
    fun update(st: MuseRoomsUiState, shown: Boolean) {
        this.shown = shown
        view.visibility = if (shown) View.VISIBLE else View.GONE
        val next = MarkState.of(st, MuseBusy.active(), shown)
        view.removeCallbacks(recheck)
        if (next == MarkState.WORKING && MuseBusy.active()) {
            view.postDelayed(recheck, MuseBusy.HOLD_MS - (SystemClock.elapsedRealtime() - MuseBusy.at.value) + 50L)
        }
        if (next == now) return
        val wasWorking = now == MarkState.WORKING
        now = next
        trail?.cancel()
        trail = null
        if (wasWorking && (next == MarkState.ONLINE || next == MarkState.LISTENING) && runOut()) return
        pulse?.cancel()
        pulse = null
        view.animate().cancel()
        turn(next)
    }

    /** Muse began or ended using this device's commands. */
    fun refresh() = update(state(), shown)

    /** The loudness of the room, for the mark while it listens. */
    fun setLevel(micRms: Int) {
        if (now == MarkState.LISTENING && pulse == null && view.visibility == View.VISIBLE) drawLevel(micRms)
    }

    fun release() {
        pulse?.cancel()
        pulse = null
    }

    /** Lets the band run off the end rather than cut it mid-sweep. False when none is on its way. */
    private fun runOut(): Boolean {
        val last = pulse ?: return false
        last.repeatCount = 0
        trail = last
        last.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (trail !== animation) return
                trail = null
                if (now == MarkState.ONLINE) view.setImageBitmap(art.plain(MUSE_BLUE, true))
                if (now == MarkState.LISTENING) drawLevel(0)
            }
        })
        pulse = null
        return true
    }

    private fun turn(to: MarkState) {
        when (to) {
            MarkState.ONLINE -> still(art.plain(MUSE_BLUE, true), 1f, 600L)
            MarkState.LISTENING -> {
                level.reset()
                fade(1f, 300L)
                drawLevel(0)
            }
            MarkState.WORKING -> {
                fade(1f, 300L)
                pulse = sweep(art.sweep(MUSE_BLUE, MARK_GLOW), WORK_SWEEP_MS)
            }
            MarkState.MUTED -> still(art.struck(MARK_MUTED), 1f, 300L)
            // The red light is off on purpose; the mark says it quietly.
            MarkState.MUTED_QUIET -> still(art.struck(MARK_QUIET), 0.8f, 300L)
            MarkState.RESTING -> still(art.plain(Color.WHITE, true), 0.45f, 600L)
            MarkState.SUSPENDED -> still(art.plain(Color.WHITE, true), 1f, 600L)
            MarkState.CONNECTING -> {
                // Grey with a light band running across it, as "working" does in blue: on its way.
                fade(1f, 300L)
                pulse = sweep(art.sweep(MARK_GREY, MARK_GREY_GLOW), CONNECT_SWEEP_MS)
            }
            // Grey, not white: it must read on a light room as well as a dark one. Still: nothing
            // to try until Wi-Fi is back.
            MarkState.OFFLINE -> still(art.plain(MARK_GREY, true), 0.7f, 600L)
        }
    }

    private fun still(picture: Bitmap, alpha: Float, ms: Long) {
        view.setImageBitmap(picture)
        fade(alpha, ms)
    }

    private fun fade(alpha: Float, ms: Long) = view.animate().alpha(alpha).setDuration(ms).start()

    /** While listening, the mark fills with light from the bottom as the room gets louder. */
    private fun drawLevel(micRms: Int) {
        view.setImageBitmap(art.level(level.follow(micRms), SystemClock.uptimeMillis()))
        view.invalidate()
    }

    private fun sweep(frames: Array<Bitmap>, ms: Long): ValueAnimator {
        var at = -1
        return ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val i = ((it.animatedValue as Float) * frames.size).toInt().coerceIn(0, frames.size - 1)
                if (i != at) {
                    at = i
                    view.setImageBitmap(frames[i])
                }
            }
            start()
        }
    }
}
