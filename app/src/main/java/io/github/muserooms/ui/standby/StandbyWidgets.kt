package io.github.muserooms.ui.standby

import android.os.SystemClock
import io.github.muserooms.state.ScreenStage

/** Puts the widget due now on [card], and lets the owner flip through its stack. */
internal class StandbyWidgets(
    private val home: HomeScreen,
    private val chrome: HomeChrome,
    private val look: HomeLook,
    private val stack: WidgetStack,
    private val music: MusicFront,
    private val card: WidgetCard,
) {
    /**
     * Shows the widget due now (one Muse asked for, else one in its daily window) on the
     * home screen only, and moves Muse over to the right on the scene to make room.
     */
    fun update() {
        val st = home.state
        val waitingCall = st.effectiveStage == ScreenStage.CALL && !home.callEngaged
        val onHome = (st.effectiveStage == ScreenStage.STANDBY || waitingCall) && st.suspendedVmId == null && st.isPaired &&
            home.clear
        val nowMs = System.currentTimeMillis()
        val now = java.time.LocalTime.now()
        if (look.side != null && (!onHome || untouched())) look.side = null
        if (look.centre && (!onHome || untouched())) look.centre = false
        if (home.talkLook && (!onHome || untouched())) home.leaveTalkLook()
        val base = stack.base(look, onHome, home.talkLook || home.ringShown, nowMs, now)
        if (look.pick != null && untouched()) look.pick = null
        val due = stack.picked(base, look.pick)
        val was = card.shown
        val same = due?.name == was?.name && due?.stamp == was?.stamp
        if (!same) {
            // Debug builds only: why the card changed, to follow a flicker.
            if (io.github.muserooms.BuildConfig.DEBUG) android.util.Log.d("MuseRoomsWidget",
                "show ${due?.name} (was ${was?.name}) home=$onHome stage=${st.effectiveStage} engaged=${home.callEngaged} " +
                    "centre=${look.centre} side=${look.side} talk=${home.talkLook} ${music.trace} ${home.pillTrace}")
            card.put(due)
            home.render(st)
        }
        if (due != null) chrome.move(due.right, due.full) else if (!card.up) chrome.move(false, false)
        card.slide(due != null && !chrome.dragging)
        card.updateDots(due, due?.let { stack.onSide(it.right) } ?: emptyList())
        chrome.applyClockVisibility()
    }

    private fun untouched() = SystemClock.elapsedRealtime() - home.lastInteractionMs > SIDE_LOOK_MS

    /** Flips the shown widget to the next (1) or previous (-1) one on its side, with a short slide. */
    fun flip(dir: Int) {
        val cur = card.shown ?: return
        val next = stack.neighbour(cur, dir) ?: return
        look.pick = next.name
        home.lastInteractionMs = SystemClock.elapsedRealtime()
        card.flip(dir) { home.updateWidget() }
    }
}
