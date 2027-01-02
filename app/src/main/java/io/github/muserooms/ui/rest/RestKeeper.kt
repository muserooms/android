package io.github.muserooms.ui.rest

import android.util.Log
import io.github.muserooms.notice.NoticeId
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage

private const val TAG = "MuseRoomsRest"

/** What the rest reads from the screen, and does to it. */
internal interface RestHost {
    val state: MuseRoomsUiState
    /** The card asks whether to call someone. */
    val callAsked: Boolean
    /** The settings, the passcode pad or a question covers the home screen. */
    val covered: Boolean
    val pageOpen: Boolean
    /** The open page plays something. */
    val pagePlays: Boolean
    /** The owner records their wake word. */
    val recordingVoice: Boolean
    /** After how many idle minutes it rests by itself; null for never. */
    val restMinutes: Int?
    fun setResting(on: Boolean, listens: Boolean = false)
    fun closePage()
    fun closeCovers()
}

/**
 * When the screen goes to rest and what wakes it: a while untouched, the top button, a touch, and what the
 * phone or Muse has to show. [clock] is elapsedRealtime.
 */
internal class RestKeeper(private val host: RestHost, private val clock: () -> Long) {
    /** When somebody last used the screen. */
    var lastUsedMs = clock()
    /** It rests by itself, after a while untouched; not from the top button. */
    private var idleRest = false
    /** The notices on screen, so only a new one wakes the screen. */
    private var noticesSeen = emptySet<NoticeId>()
    /** A notice, a ringing iPhone or a question woke the screen from rest: whether that rest listened for "Hey Muse", and when. */
    private var wokenRest: Boolean? = null
    private var wokenAt = 0L

    /** Somebody, or Muse, uses the screen. */
    fun used() { lastUsedMs = clock() }

    /** Used by something that shows on the screen: an idle rest ends too. */
    fun usedAwake() {
        used()
        if (idleRest) endIdleRest()
    }

    /** Something that showed on the screen goes. With nothing new to see, a rest goes on. */
    fun gone() { if (!host.state.resting) used() }

    /** A finger comes down. True when it only wakes the screen, and must do nothing else. */
    fun touched(): Boolean {
        if (host.state.resting) {
            idleRest = false
            host.setResting(false)
            used()
            return true
        }
        used()
        if (!idleRest) return false
        endIdleRest()
        return true
    }

    /** The top button: the home screen goes to rest, or wakes. */
    fun toggle() {
        val st = host.state
        idleRest = false
        used()
        if (st.resting) host.setResting(false)
        else if (st.effectiveStage == ScreenStage.STANDBY && st.callPhase == CallPhase.IDLE) host.setResting(true)
    }

    /** The phone has something to show: the screen wakes from rest. */
    fun wakeForPhone() {
        val st = host.state
        if (!st.resting) return
        wokenRest = st.restListens
        idleRest = false
        used()
        wokenAt = lastUsedMs
        host.setResting(false)
    }

    /** The same for a question to the owner, once it shows. One that comes while a notice has the screen awake does not end that rest either. */
    fun wakeForQuestion() {
        if (host.state.resting) return wakeForPhone()
        val untouched = wokenRest != null && lastUsedMs == wokenAt
        used()
        if (untouched) wokenAt = lastUsedMs
    }

    /** The phone's notices are now those with these [ids]: a new one wakes the screen from rest, once. */
    fun notices(ids: Set<NoticeId>) {
        val fresh = !noticesSeen.containsAll(ids)
        noticesSeen = ids
        if (fresh) wakeForPhone() else if (ids.isEmpty()) restAgain()
    }

    /**
     * Once the notices and the questions are gone and nobody rings any more, the screen goes back to the
     * rest it was in, unless somebody touched it since.
     */
    fun restAgain() {
        val listens = wokenRest ?: return
        val st = host.state
        if (noticesSeen.isNotEmpty() || st.callFace != null || st.museCalling || st.museConnecting || host.callAsked || host.covered) return
        wokenRest = null
        if (lastUsedMs == wokenAt && !st.resting &&
            st.effectiveStage == ScreenStage.STANDBY && st.callPhase == CallPhase.IDLE) {
            idleRest = listens
            host.setResting(true, listens = listens)
        }
    }

    /** Called every second: does what [IdleScreen] says for the time nobody touched the screen. */
    fun tick() {
        restAgain()
        val st = host.state
        val now = clock()
        // Not while something goes on that needs no touch: a conversation, the setup, pairing, recording the wake word.
        val idle = st.effectiveStage == ScreenStage.STANDBY && !st.pairingWindowOpen && !host.recordingVoice
        if (!idle) {
            if (now - lastUsedMs > 5_000L) Log.i(TAG, "idle timer reset: busy (${st.effectiveStage} ${st.callPhase})")
            lastUsedMs = now
            if (idleRest) endIdleRest()
            return
        }
        val minutes = if (!st.resting && !idleRest && st.callFace == null) host.restMinutes else null
        when (IdleScreen.step(now - lastUsedMs, minutes?.let { it * 60_000L }, host.pageOpen, host.pagePlays, host.covered)) {
            IdleScreen.Step.NONE -> Unit
            IdleScreen.Step.CLOSE_PAGE -> host.closePage()
            IdleScreen.Step.CLOSE_COVERS -> {
                Log.i(TAG, "closing what was left open")
                host.closeCovers()
            }
            IdleScreen.Step.REST -> {
                // After a while untouched Muse goes to sleep, as with the top button, but still hears its name.
                idleRest = true
                Log.i(TAG, "resting after $minutes idle minutes")
                host.setResting(true, listens = true)
            }
        }
    }

    /** Wakes from an idle rest; a rest from the top button is left to the button or a touch. */
    private fun endIdleRest() {
        idleRest = false
        used()
        if (host.state.restListens) host.setResting(false)
    }
}
