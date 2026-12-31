package io.github.muserooms.ask

import android.content.SharedPreferences
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

/** What of the owner's phone and surroundings Muse may read only when the owner says yes. It goes to Muse's servers then. */
enum class MuseReads(internal val key: String, internal val refusal: String) {
    /** The notifications kept on the device. */
    NOTICES("muse_reads", "The owner said no to reading the iPhone's notifications this time. Do not ask again unless they ask you to."),
    /** The phone's calls, made and received. */
    CALLS("muse_reads_calls", "The owner said no to looking in the iPhone's call history this time. Do not ask again unless they ask you to."),
    /** The phone's contacts, as Bluetooth copied them here. */
    CONTACTS("muse_reads_contacts", "The owner said no to looking in the iPhone's contacts this time. Do not ask again unless they ask you to."),
    /** Whether the owner is near the Echo Show, going by their phone: now and over the last day. */
    NEARBY("muse_reads_nearby", "The owner said no to telling whether they are nearby this time. Do not ask again unless they ask you to."),
    /** The light around the Echo Show and its screen's brightness: now and over the last day. */
    LIGHT("muse_reads_light", "The owner said no to telling the light this time. Do not ask again unless they ask you to."),
    /** The recording of a phone call taken here. */
    RECORDINGS("muse_reads_recordings", "The owner said no to sending the recording of the call this time. Do not ask again unless they ask you to."),
}

/**
 * Asks the owner before Muse reads something of the phone: no, yes this time, or yes from now on, which is
 * remembered for each [MuseReads] and can be taken back. One question at a time.
 */
object MuseReadGate {
    /** A question that waits for the owner. [detail]: what Muse looks for, to show with it; may be empty. */
    class Question internal constructor(val what: MuseReads, val detail: String) {
        internal val answer = CompletableDeferred<OwnerAsk.Answer>()
    }

    /** Shared with the phone's notifications, which were the first to be asked for. */
    const val PREFS = "phone_notices"
    private const val WAIT_MS = 40_000L

    @Volatile private var prefs: SharedPreferences? = null
    private val _always = MutableStateFlow(emptySet<MuseReads>())
    /** What the owner allowed from now on. */
    val always: StateFlow<Set<MuseReads>> = _always
    private val _question = MutableStateFlow<Question?>(null)
    val question: StateFlow<Question?> = _question

    fun load(p: SharedPreferences) {
        prefs = p
        _always.value = MuseReads.entries.filter { p.getBoolean(it.key, false) }.toSet()
    }

    fun setAlways(what: MuseReads, on: Boolean) {
        prefs?.edit()?.putBoolean(what.key, on)?.apply()
        _always.value = if (on) _always.value + what else _always.value - what
    }

    /** A new owner: Muse may read nothing until they allow it. */
    fun forgetOwner() = MuseReads.entries.forEach { setAlways(it, false) }

    /** The owner's answer to [q], and to no other: by the time a PIN is entered another question may show. */
    fun answer(q: Question, answer: OwnerAsk.Answer) { q.answer.complete(answer) }

    /** Returns once Muse may read [what]; throws what to tell Muse when it may not. */
    suspend fun pass(what: MuseReads, detail: String = "") {
        if (what in _always.value) return told(what, "allowed from now on")
        val answer = ask(Question(what, detail))
        told(what, "asked, " + (answer?.name?.lowercase() ?: "no answer"))
        when (answer) {
            OwnerAsk.Answer.ALWAYS -> setAlways(what, true)
            OwnerAsk.Answer.ONCE -> Unit
            OwnerAsk.Answer.DENY -> throw CommandFailure("declined", what.refusal)
            null -> throw CommandFailure("no_answer",
                "The owner did not answer the question on the Echo Show. Tell them it is waiting for their answer, then try again only if they want.")
        }
    }

    /** Kept with the call events (dumpsys), so it can be seen later what Muse read and why it could; not what for. */
    private fun told(what: MuseReads, how: String) = CallDiagnostics.note("muse reads ${what.name.lowercase()}: $how")

    /** On the screen or by voice; null when nobody answers. */
    private suspend fun ask(q: Question): OwnerAsk.Answer? {
        if (!_question.compareAndSet(null, q)) throw CommandFailure("busy", "The owner is already being asked. Wait for that answer.")
        return try {
            withTimeoutOrNull(WAIT_MS) { q.answer.await() }
        } finally {
            _question.compareAndSet(q, null)
        }
    }
}
