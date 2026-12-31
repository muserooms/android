package io.github.muserooms.ui.call

import io.github.muserooms.R
import io.github.muserooms.state.CallFace

/** What the owner can do on the call card. */
internal enum class CallAction { CALL, CANCEL, ANSWER, DECLINE, MUTE, RECORD, MUSE, BACK, HANG_UP, TO_PHONE }

/** What the call card shows, whoever calls: the iPhone or Muse. */
internal data class CallLook(
    val icon: Icon,
    val name: String,
    /** May have bold words. */
    val sub: CharSequence,
    val buttons: List<Button> = emptyList(),
    /** The card can be put away while it rings on elsewhere. */
    val closes: Boolean = false,
    /** Shows in place of [sub] for a moment when the name is tapped; empty when unknown, or already on the card. */
    val number: String = "",
    /** Small, in the top corners: what is seldom needed. */
    val corners: Corners = Corners(),
    /** [sub] is a hint, in smaller letters. */
    val hint: Boolean = false,
) {
    enum class Icon { RINGING, TALKING, ENDED, MUSE }
    enum class Tone { GREEN, RED, PLAIN, LIT, RECORDING }
    data class Corners(val start: Button? = null, val end: Button? = null)
    /** Without an [icon] it has the Muse mark. */
    data class Button(val action: CallAction, val icon: Int?, val label: Int, val tone: Tone)

    companion object {
        private val DECLINE = Button(CallAction.DECLINE, R.drawable.ic_hangup, R.string.cd_ring_decline, Tone.RED)
        private val ANSWER = Button(CallAction.ANSWER, R.drawable.ic_answer, R.string.cd_ring_accept, Tone.GREEN)
        private val HANG_UP = Button(CallAction.HANG_UP, R.drawable.ic_hangup, R.string.call_end, Tone.RED)
        private val TO_PHONE = Button(CallAction.TO_PHONE, R.drawable.ic_smartphone, R.string.call_to_phone, Tone.PLAIN)
        private val MUSE = Button(CallAction.MUSE, null, R.string.call_muse, Tone.PLAIN)
        private val BACK = Button(CallAction.BACK, R.drawable.ic_answer, R.string.call_back_to, Tone.GREEN)
        private val CALL = Button(CallAction.CALL, R.drawable.ic_answer, R.string.dialog_call_out_call, Tone.GREEN)
        private val CANCEL = Button(CallAction.CANCEL, R.drawable.ic_close, R.string.dialog_cancel, Tone.PLAIN)
        private fun mute(on: Boolean) =
            Button(CallAction.MUTE, if (on) R.drawable.ic_muted else R.drawable.ic_mic, R.string.call_mute, if (on) Tone.LIT else Tone.PLAIN)

        private fun record(on: Boolean) =
            Button(CallAction.RECORD, if (on) R.drawable.ic_record_on else R.drawable.ic_record, if (on) R.string.call_record_on else R.string.call_record, if (on) Tone.RECORDING else Tone.PLAIN)

        /** Muse calling the owner. Once answered the buttons go while the conversation connects. */
        fun muse(name: String, sub: CharSequence, answered: Boolean, hint: Boolean = false) =
            CallLook(Icon.MUSE, name, sub, if (answered) emptyList() else listOf(DECLINE, ANSWER), hint = hint)

        /** Whether to call [name] at [number], as the phone would show it; [placing]: the owner said yes, and the phone begins. */
        fun callOut(name: String, number: String, placing: Boolean, text: (id: Int) -> String) = CallLook(
            if (placing) Icon.RINGING else Icon.TALKING, name.ifEmpty { number },
            if (placing) text(R.string.call_calling) else if (name.isEmpty()) text(R.string.dialog_call_out_title) else number,
            if (placing) emptyList() else listOf(CANCEL, CALL))

        /**
         * The phone's call at [now] on its clock. [micOff]: the Echo Show's own mic switch is off.
         * [held]: the call waits while the owner talks to Muse. [recording]: it is being recorded.
         */
        fun of(face: CallFace, now: Long, micOff: Boolean, held: Boolean = false, recording: Boolean = false, text: (id: Int, args: Array<out Any>) -> String): CallLook {
            fun say(id: Int, vararg args: Any) = text(id, args)
            val caller = face.caller
            // The phone's own words for a withheld or unavailable number come as the name.
            val name = caller.name.ifEmpty { caller.number }.ifEmpty { say(R.string.call_unknown) }
            val number = caller.number.takeUnless { caller.name.isEmpty() || sameNumber(it, caller.name) }.orEmpty()
            return when (face) {
                is CallFace.Ringing -> {
                    val from = caller.detail
                    val sub = when {
                        // Whether to answer can hang on the number.
                        face.canAnswer && number.isNotEmpty() -> number
                        face.canAnswer -> if (from.isEmpty()) say(R.string.ring_here) else say(R.string.ring_here_from, from)
                        from.isEmpty() -> say(R.string.ring_on_iphone)
                        else -> say(R.string.ring_on_iphone_from, from)
                    }
                    CallLook(Icon.RINGING, name, sub,
                        if (face.canAnswer) listOf(DECLINE, ANSWER) else emptyList(), closes = true)
                }
                is CallFace.Talking -> if (held) {
                    CallLook(Icon.TALKING, name, say(R.string.call_held), listOf(BACK, HANG_UP), number = number)
                } else {
                    val time = length(now - face.since)
                    val sub = if (micOff) say(R.string.call_mic_off, time) else if (face.muted) say(R.string.call_muted, time) else time
                    CallLook(Icon.TALKING, name, sub, listOf(mute(face.muted), MUSE, HANG_UP), number = number,
                        corners = Corners(record(recording), TO_PHONE))
                }
                is CallFace.Calling ->
                    CallLook(Icon.RINGING, name, say(R.string.call_calling), listOf(HANG_UP), number = number, corners = Corners(end = TO_PHONE))
                is CallFace.Ended ->
                    CallLook(Icon.ENDED, name, if (face.lastedMs == 0L) say(R.string.call_ended_unanswered) else say(R.string.call_ended, length(face.lastedMs)))
            }
        }

        /** The phone gives an unknown caller's number as the name, written its own way: 090… or +81 90…. */
        private fun sameNumber(a: String, b: String): Boolean {
            fun end(s: String) = s.filter(Char::isDigit).takeLast(9)
            return end(a) == end(b)
        }

        /** 0:42, 12:05, 1:02:03. */
        fun length(ms: Long): String {
            val s = ms.coerceAtLeast(0) / 1000
            return if (s < 3600) "%d:%02d".format(java.util.Locale.ROOT, s / 60, s % 60)
            else "%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60)
        }
    }
}
