package io.github.muserooms.ui.input

import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage

/** What a tap on the room does. */
internal sealed interface RoomTap {
    data object Nothing : RoomTap
    /** The microphone is off while Muse speaks, so a tap on the screen is how to cut in. */
    data object Interrupt : RoomTap
    /** The conversation comes into view at once. */
    data object OpenCall : RoomTap
    /** On Muse: talk, see [TalkTap]. */
    data object Muse : RoomTap
    /** The talk card comes, or goes. */
    data class TalkCard(val show: Boolean) : RoomTap
    /** The camera pans to this side's widget (true: right); null for the usual view. */
    data class Side(val right: Boolean?) : RoomTap

    companion object {
        /**
         * A tap on Muse starts a call; a tap to either side pans the camera to that side's
         * widget, and a second tap there (or a minute untouched) brings the view back.
         *
         * [x]: where, with Muse standing in [muse]. [cardUp]: the call card holds the room. [side]: the
         * side looked at now. [hasWidget]: whether there is one to show on a side (true: right).
         */
        fun of(
            st: MuseRoomsUiState, callOpen: Boolean, x: Float, muse: () -> Pair<Float, Float>, cardUp: () -> Boolean,
            talkCard: Boolean, side: Boolean?, hasWidget: (right: Boolean) -> Boolean,
        ): RoomTap {
            if (st.effectiveStage == ScreenStage.CALL) return if (callOpen) Interrupt else OpenCall
            if (st.effectiveStage != ScreenStage.STANDBY) return Nothing
            val (left, right) = muse()
            if (x in left..right) return Muse
            if (cardUp()) return Nothing
            val onRight = x > right
            // The right is the talk card unless a right widget is up; a tap on the other side leaves it.
            if (talkCard) return TalkCard(show = false)
            if (onRight && !hasWidget(true)) return TalkCard(show = true)
            return Side(when {
                side == onRight -> null // a second tap on the same side brings the view back
                onRight || hasWidget(false) -> onRight
                else -> side
            })
        }
    }
}

/** What a tap to talk does, on Muse or on the talk card. */
internal enum class TalkTap {
    START,
    /** The mic is off: a hint points at its button. */
    MIC_HINT,
    NOTHING;

    companion object {
        fun of(st: MuseRoomsUiState): TalkTap = when {
            st.effectiveStage != ScreenStage.STANDBY -> NOTHING
            st.hardwareMicMuted -> MIC_HINT
            st.errorSeverity == ErrorSeverity.NONE -> START
            else -> NOTHING
        }
    }
}

/** Where a swipe left the scene: beside a side's widgets, in the centre, or with the talk card beside it. */
internal data class SwipeLook(
    /** The left side's widgets show (false), or no side was chosen (null). */
    val side: Boolean?,
    val centre: Boolean,
    val talkCard: Boolean,
) {
    companion object {
        /** The scene's offsets a drag on the home screen rests at. */
        fun stops(widgetShift: Float, callShift: Float): List<Float> = buildList {
            // The left stop is always there: with no widget yet, a widget says how to get one.
            add(widgetShift)
            add(0f)
            add(-callShift) // the talk card, where a call's captions go
        }

        fun at(offset: Float) = SwipeLook(side = if (offset > 0f) false else null, centre = offset == 0f, talkCard = offset < 0f)
    }
}
