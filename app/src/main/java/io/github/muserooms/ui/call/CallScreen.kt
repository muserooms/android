package io.github.muserooms.ui.call

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.mint
import io.github.muserooms.ui.common.place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * The conversation with Muse, over the room: Muse stays clear on the left, and the captions float in a
 * window on the right. [beside] is what may show at the left meanwhile. [render] shows the state; [show] brings the screen in and out.
 */
internal class CallScreen(
    context: Context,
    geo: ScreenGeometry,
    scope: CoroutineScope,
    private val fades: Fades,
    private val beside: CallWidget,
    state: StateFlow<MuseRoomsUiState>,
    talk: TalkControls,
    /** The pictures of these ids, as far as they have come. */
    private val pictures: (List<String>) -> List<CaptionPicture> = { emptyList() },
    onPicture: (String) -> Unit = {},
    onTap: () -> Unit,
) {
    val window = ConversationWindow(context, geo.glass, scope, fades, onPicture, onTap)
    private val figure = CallFigure(context, fades, state)

    val view = FrameLayout(context).apply {
        visibility = View.GONE
        window.placeCard(this)
        // The mirror of the conversation card about the centre line.
        geo.glass.let { place(beside.view, geo.designW - it.x - it.w, it.y, it.w, it.h) }
        // In the left pane, centred on the height (30, 30 at 960x480).
        place(figure.view, geo.leftPaneX + 8 + (geo.glass.w - 448) / 2, (geo.designH - 420) / 2, 420, 420)
        window.placeContents(this)
    }

    /**
     * Hang up: a round red button with only the handset, as on a phone. Not in [view] but over it, at the
     * window's corner: the way out shows from the moment a call starts, before the window.
     */
    val hangUp = TextView(context).apply {
        // Clearly the way out without shouting: a clean coral red, slightly translucent.
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xD9F2555A.toInt())
        }
        contentDescription = context.getString(R.string.call_hangup)
        val handset = context.getDrawable(R.drawable.ic_hangup)!!.mutate().apply { setTint(Color.WHITE) }
        foreground = InsetDrawable(handset, 9)
        setOnClickListener { talk.hangUp() }
        visibility = View.GONE
    }

    private val last = LastTalk()
    /** The last conversation's captions, for the talk card. */
    val lastTalk get() = last.words
    private var transcript = ""
    /** The white of a conversation with video is behind the window, not the room. */
    var onWhite = false
        private set

    /** A call begins: nothing is left over from the last one. */
    fun reset() {
        window.reset()
    }

    /** [open]: the conversation is in view. [canHangUp]: a call is on that the button ends. */
    fun show(open: Boolean, canHangUp: Boolean) {
        window.slide(open)
        fades.fade(hangUp, canHangUp, ms = CARD_SLIDE_MS)
        fades.fade(view, open, ms = CARD_SLIDE_MS)
    }

    /** The window is already in place (the talk card's), so the screen is there at once: no slide, no fade in. */
    fun appear() {
        window.appear()
        fades.mark(view, true)
        view.animate().cancel()
        view.alpha = 1f
        view.translationY = 0f
        view.visibility = View.VISIBLE
    }

    /** [still]: Muse's picture, if any. [hasScene]: Muse has a room to stand in. */
    fun render(st: MuseRoomsUiState, still: Bitmap?, hasScene: Boolean) {
        onWhite = st.talkHasVideo
        beside.standOnWhite(onWhite)
        // The edge glow already says listening, thinking or speaking; words only when they help.
        val countdown = st.callPhase == CallPhase.LISTENING && st.hangupSeconds > 0
        window.setStatus(
            if (countdown) view.context.getString(R.string.call_phase_countdown, st.hangupSeconds) else "",
            if (countdown) 0xFFFFB648.toInt() else mint,
        )
        window.setName(st.sideChatName)
        figure.render(st, still, hasScene)
        last.follow(st.pairedOwnerKey, st.transcriptText)
        if (st.transcriptText != transcript) {
            transcript = st.transcriptText
            picturesChanged()
        }
    }

    /** A picture of the conversation has come: its place is there already. */
    fun picturesChanged() = window.setWords(emphasiseLatest(transcript) { addPictures(pictures(it), window.room, CAPTION_SPACING) })

    fun setLevel(rms: Int) = figure.setLevel(rms)
}
