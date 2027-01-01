package io.github.muserooms.ask

import android.os.Handler
import android.os.Looper

/**
 * The question on the screen (Muse reading the iPhone's notices, a widget reaching a host) and the owner's answer
 * to it: no, yes this time, or yes from now on. While it shows, words said in the conversation answer it too
 * ([answerByVoice]); what they say is for [OwnerAnswers] to tell.
 */
object OwnerAsk {
    enum class Answer { ONCE, ALWAYS, DENY }

    /** The question on screen, which takes an answer said aloud; null when none shows. */
    @Volatile var voiceTarget: ((Answer) -> Unit)? = null
        set(value) { field = value; if (value != null) timing.asked() }

    /** The question whether to make a phone call, which takes a yes or a no said aloud; null when none shows. */
    @Volatile var callTarget: ((Boolean) -> Unit)? = null
        set(value) { field = value; if (value != null) timing.asked() }

    /** Words from before a question came up do not answer it. */
    internal val timing = AnswerTiming { System.nanoTime() / 1_000_000 }

    /** An answer said in the conversation while a question shows; true if it was one. */
    fun answerByVoice(said: String): Boolean {
        callTarget?.let { target ->
            val yes = OwnerAnswers.phoneCall(said)?.takeIf { timing.counts() } ?: return false
            Handler(Looper.getMainLooper()).post { target(yes) }
            return true
        }
        val target = voiceTarget ?: return false
        val answer = OwnerAnswers.permission(said)?.takeIf { timing.counts() } ?: return false
        Handler(Looper.getMainLooper()).post { target(answer) }
        return true
    }
}
