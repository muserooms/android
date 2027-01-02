package io.github.muserooms.ask

import android.os.Handler
import android.os.Looper

/**
 * The question on the screen (Muse reading the iPhone's notices, a widget reaching a host) and the owner's answer
 * to it: no, yes this time, or yes from now on. While it shows, words said in the conversation answer it too
 * ([answerByVoice]); what they say is for [OwnerAnswers] to tell.
 */
internal class OwnerAsk {
    enum class Answer { ONCE, ALWAYS, DENY }

    /**
     * What takes an answer said aloud. Anyone in the room can speak: all but a [no] counts only while the owner needs no
     * passcode ([trusted]). The question stays on the screen then, for a press.
     */
    class Spoken<A>(private val no: A, private val trusted: () -> Boolean, private val onAnswer: (A) -> Unit) {
        fun take(answer: A) { if (answer == no || trusted()) onAnswer(answer) }
    }

    /** The question on screen, which takes an answer said aloud; null when none shows. */
    @Volatile var voiceTarget: Spoken<Answer>? = null
        set(value) { field = value; if (value != null) timing.asked() }

    /** The question whether to make a phone call, which takes a yes or a no said aloud; null when none shows. */
    @Volatile var callTarget: Spoken<Boolean>? = null
        set(value) { field = value; if (value != null) timing.asked() }

    /** Words from before a question came up do not answer it. */
    val timing = AnswerTiming { System.nanoTime() / 1_000_000 }

    /** An answer said in the conversation while a question shows; true if it was one. */
    fun answerByVoice(said: String): Boolean {
        callTarget?.let { target ->
            val yes = OwnerAnswers.phoneCall(said)?.takeIf { timing.counts() } ?: return false
            Handler(Looper.getMainLooper()).post { target.take(yes) }
            return true
        }
        val target = voiceTarget ?: return false
        val answer = OwnerAnswers.permission(said)?.takeIf { timing.counts() } ?: return false
        Handler(Looper.getMainLooper()).post { target.take(answer) }
        return true
    }
}
