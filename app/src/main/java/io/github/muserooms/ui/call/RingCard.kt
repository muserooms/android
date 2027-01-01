package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.phone.CallOut
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.phone.contacts.Callee
import io.github.muserooms.phone.contacts.ContactPhotos
import io.github.muserooms.screen.Box
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.ui.common.SIDE_CARD_IN_DELAY_MS
import io.github.muserooms.ui.common.SIDE_CARD_IN_MS
import io.github.muserooms.ui.common.SIDE_CARD_OUT_MS
import io.github.muserooms.ui.common.SIDE_CARD_SHIFT_PX
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.common.roundButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

private const val RING_GONE_MS = 800L

/** What the call card asks of the screen it is on. */
internal interface RingHost {
    /** Somebody uses the screen. */
    fun touched()
    /** Does [action] for the owner only, whom [question] is for. */
    fun withOwner(question: Any, action: () -> Unit)
    /** The screen wakes from rest. */
    fun wake()
    /** A call begins: the screen wakes, and what lies over the card goes. */
    fun callComes()
    fun callEnds()
    /** No call: the screen may go back to the rest it was woken from. */
    fun noCall()
    fun leaveTalkLook()
    /** The card has come or gone: the rest of the screen makes room, or takes it back. */
    fun shownChanged()
}

/**
 * A call, the iPhone's or Muse's: Muse steps aside as for a conversation, and its window shows the call.
 * While the iPhone rings Muse plays its ringing loop if it made one. [still] is Muse's picture.
 */
internal class RingCard(
    private val context: Context,
    box: Box,
    scope: CoroutineScope,
    museMark: Bitmap,
    private val host: RingHost,
    private val state: StateFlow<MuseRoomsUiState>,
    private val talk: TalkControls,
    private val phone: PhoneControls,
    private val still: () -> Bitmap?,
) {
    /** The call card is up (or on its way out): the clock, widgets and notices stay away meanwhile. */
    var shown = false
        private set
    private var goneAt = 0L
    /** The owner closed the call card: it stays away until this call stops ringing. */
    private var dismissed = false
    /** Counts the length of the call on the card. */
    private val tick = Runnable { render(state.value) }
    /** A call wakes the screen once, when it comes; resting again during it is the owner's choice. */
    private val arrival = CallArrival()
    /** Muse calls: to the rest of the screen that is a call like the phone's. */
    private var museRang = false
    /** The question on the card as it is drawn. */
    private var asked: CallOut.Card? = null
    private val photo by lazy { CallerPhoto(scope, ContactPhotos(context)::of) { render(state.value) } }
    /** With its bold words. Read once: each reading makes a new text, which would look like a change. */
    private val unclearText by lazy { context.getText(R.string.ring_muse_unclear) }

    val view: CallCard = run {
        val close = context.roundButton(R.drawable.ic_close, context.getString(R.string.cd_close)) {
            dismissed = true
            render(state.value)
        }
        CallCard(context, box.w, box.h, museMark, close, ::act).apply { visibility = View.GONE }
    }

    /** Its own layer of the screen: ScreenLayer.CALL_CARD. */
    val layer = FrameLayout(context).apply { place(view, box.x, box.y, box.w, box.h) }

    /**
     * The call card has the side of the room: a touch there must not open the talk card behind it, to
     * show when the call ends. A tap meant for the card can land just after it has left, too.
     */
    fun holdsRoom() = shown || SystemClock.elapsedRealtime() - goneAt < RING_GONE_MS

    fun release() {
        view.removeCallbacks(tick)
        view.rest()
    }

    /** Shows the call card while there is a call, and takes it away after. */
    fun render(st: MuseRoomsUiState) {
        if (st.callFace !is CallFace.Ringing) dismissed = false
        when (arrival.follow(st.callFace)) {
            CallArrival.Step.COMES -> host.callComes()
            CallArrival.Step.ENDS -> host.callEnds()
            CallArrival.Step.NONE -> Unit
        }
        if (st.callFace == null) host.noCall()
        val museRings = st.callFace == null && st.museCalling
        if (museRings != museRang) {
            museRang = museRings
            if (museRings) host.callComes() else host.callEnds()
        }
        asked = phone.callOut.card.value
        val look = look(st)
        // The question whether to call, and Muse's own call after the owner had it rest again.
        if (look != null && st.callFace == null && st.resting) host.wake()
        photo.follow(st.callFace?.caller ?: asked?.callee?.let { PhoneCaller(it.name, number = it.number) })
        look?.let { view.show(it, if (it.icon == CallLook.Icon.MUSE) still() else photo.bitmap) }
        view.removeCallbacks(tick)
        (st.callFace as? CallFace.Talking)?.let {
            view.postDelayed(tick, 1_000L - (SystemClock.elapsedRealtime() - it.since) % 1_000L)
        }
        val want = look != null
        if (want == shown) return
        shown = want
        if (want) come() else go()
        host.shownChanged()
    }

    private fun come() {
        host.leaveTalkLook()
        // In from the right as the talk card comes, while Muse slides over to the left.
        view.translationX = SIDE_CARD_SHIFT_PX
        view.alpha = 0f
        view.visibility = View.VISIBLE
        view.animate().translationX(0f).alpha(1f).setDuration(SIDE_CARD_IN_MS).setStartDelay(SIDE_CARD_IN_DELAY_MS)
            .setInterpolator(DecelerateInterpolator(1.6f)).withEndAction(null).start()
        view.arrive(SIDE_CARD_IN_DELAY_MS + 80L)
    }

    private fun go() {
        goneAt = SystemClock.elapsedRealtime()
        view.animate().translationX(SIDE_CARD_SHIFT_PX).alpha(0f).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction { view.visibility = View.GONE; view.rest() }.start()
    }

    /** What the call card shows now, or null. The iPhone comes first, then a call to make, then Muse. */
    private fun look(st: MuseRoomsUiState): CallLook? {
        st.callFace?.let { face ->
            // A held call stays on screen while the owner talks to Muse.
            if (st.effectiveStage != ScreenStage.STANDBY && !st.phoneHeld || face is CallFace.Ringing && dismissed) return null
            return CallLook.of(face, SystemClock.elapsedRealtime(), st.hardwareMicMuted, st.phoneHeld, st.callRecording) { id, args -> context.getString(id, *args) }
        }
        asked?.let { return CallLook.callOut(it.callee.name, numberAndKind(it.callee), it.placing) { id -> context.getString(id) } }
        val connecting = !st.museCalling && st.museConnecting
        if (!st.museCalling && !connecting) return null
        val topic = st.museCallTopic
        // After the message the microphone is open for the answer: the card says so.
        val sub = if (connecting) context.getString(R.string.ring_muse_connecting)
            else if (st.museUnclear) unclearText
            else if (st.callPhase == CallPhase.LISTENING) context.getString(R.string.ring_muse_listening)
            else if (topic.isNullOrEmpty()) context.getString(R.string.ring_muse) else context.getString(R.string.ring_muse_about, topic)
        // The avatar's own name, as the caller.
        return CallLook.muse(st.museName.ifBlank { context.getString(R.string.ring_muse_name) }, sub, answered = connecting, hint = !connecting && st.museUnclear)
    }

    private fun numberAndKind(c: Callee): String {
        val kind = when (c.kind) {
            "mobile" -> R.string.number_mobile
            "home" -> R.string.number_home
            "work" -> R.string.number_work
            else -> return c.number
        }
        return context.getString(R.string.number_with_kind, c.number, context.getString(kind))
    }

    private fun act(action: CallAction) {
        val st = state.value
        host.touched()
        if (st.callFace == null) {
            // The one that was drawn: another may have taken its place the moment before the press.
            asked?.let { card ->
                if (action == CallAction.CALL) host.withOwner(card) { card.answer(true) }
                if (action == CallAction.CANCEL) card.answer(false)
            }
            if (action == CallAction.ANSWER) talk.answerMuse()
            if (action == CallAction.DECLINE) talk.declineMuse()
            return
        }
        val echo = phone.echo ?: return
        when (action) {
            CallAction.ANSWER -> echo.line.answer()
            CallAction.DECLINE -> echo.line.decline()
            CallAction.HANG_UP -> {
                echo.line.hangUp()
                if (st.phoneHeld) talk.hangUp()
            }
            CallAction.BACK -> talk.hangUp()
            CallAction.TO_PHONE -> echo.line.moveToPhone()
            CallAction.MUTE -> echo.muted = !echo.muted
            CallAction.RECORD -> echo.recording = !echo.recording
            CallAction.MUSE -> phone.talkToMuse()
            CallAction.CALL, CallAction.CANCEL -> Unit  // only before a call
        }
    }
}
