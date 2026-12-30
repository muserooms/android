package io.github.muserooms.phone

import android.content.Context
import android.util.Log
import io.github.muserooms.admin.PreviewSamples
import io.github.muserooms.command.MuseReadGate
import io.github.muserooms.command.MuseReads
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.service.MuseRoomsRuntime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Calls Muse makes for the owner. Muse finds out whom the owner means: when several match, it gets them to
 * tell apart in the conversation. Then the call card shows that one person, and the owner says yes to every
 * single call: it costs money and reaches someone, so there is no "always".
 */
internal object CallOut {
    /** The one person on the call card: the owner is asked, or has said yes and the call is on its way ([placing]). */
    class Card internal constructor(val callee: Callee, val placing: Boolean = false) {
        internal val answer = CompletableDeferred<Boolean>()
    }

    private const val TAG = "MuseRoomsCall"
    private const val WAIT_MS = 40_000L
    /** The card waits this long for the phone to begin the call. */
    private const val PLACING_MS = 8_000L
    private const val MAX_CHOICES = 8

    private val scope = CoroutineScope(Dispatchers.Default)
    private val _card = MutableStateFlow<Card?>(null)
    val card: StateFlow<Card?> = _card

    /** The owner's answer to [card], and to no other: by the time a PIN is entered another person may show. */
    fun answer(card: Card, yes: Boolean) { card.answer.complete(yes) }

    /** The phone's own call shows from here on. */
    fun begun() { _card.value?.let { if (it.placing) _card.compareAndSet(it, null) } }

    /** Asks the owner about calling [to], a name or a number, and calls. Several people go back to Muse instead. */
    suspend fun call(context: Context?, to: String): JSONObject {
        val ctx = context ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        problem()
        val wanted = to.trim().take(40)
        val found = withContext(Dispatchers.IO) { choices(ctx, wanted) }
        val callee = found.singleOrNull() ?: run {
            MuseReadGate.pass(MuseReads.CONTACTS, wanted)
            return choiceJson(found)
        }
        val digits = Dialing.digits(callee.number) ?: throw CommandFailure("invalid_params", "This number cannot be called.")
        ask(callee)
        // Something may have rung while the question was up.
        problem()
        showPlacing(callee)
        MuseRoomsRuntime.placeCall(digits)
        return JSONObject().put("result", "calling").put("note", "The owner said yes; the conversation ends now and the call begins. Say nothing more.")
    }

    /** Shows the card with a made-up person, to check the screen; calls nobody. */
    suspend fun sample(samples: PreviewSamples) {
        runCatching { ask(Callee(samples.people.first(), samples.number(1), "mobile")) }
    }

    /** Whom Muse has to tell apart. */
    internal fun choiceJson(found: List<Callee>): JSONObject = JSONObject().put("result", "choose")
        .put("people", JSONArray().apply {
            found.forEach { put(JSONObject().put("name", it.name).put("number", it.number).put("kind", it.kind)) }
        })
        .put("note", "Nobody was called yet: these all match. If what the owner said makes clear whom they mean, take that one; else ask them " +
            "aloud, briefly, by name or by kind (mobile, home, work), not by reading out numbers. Then call phone.call again with that number as to.")

    private fun problem() { MuseRoomsRuntime.callOutProblem()?.let { throw CommandFailure("unavailable", it) } }

    private fun choices(ctx: Context, to: String): List<Callee> {
        val list = ContactList(ctx)
        if (to.none(Char::isLetter)) {
            val digits = Dialing.digits(to) ?: throw CommandFailure("invalid_params", "to is a name or a phone number")
            if (Dialing.isEmergency(digits)) throw CommandFailure("unsupported", "Emergency numbers are not called from here. Tell the owner to call from the iPhone at once.")
            // Without the contacts it is a number like any other.
            val known = if (list.allowed) runCatching { Dialing.owner(list.find(to), to) }.getOrNull() else null
            return listOf(known ?: Callee("", CallerNumber.of(to).ifEmpty { to }))
        }
        if (!list.allowed) throw CommandFailure("unavailable", "This device does not have the iPhone's contacts. Ask the owner for the number.")
        val found = Dialing.choices(list.find(to), to)
        if (found.isEmpty()) throw CommandFailure("not_found", "Nobody with that name is in the contacts. Try the reading in kana once, then ask the owner. (If the iPhone connected only a minute or two ago, its contacts may still be on their way.)")
        if (found.size > MAX_CHOICES) throw CommandFailure("ambiguous", "Too many people match. Ask the owner for the full name.")
        return found
    }

    /** On the call card or by voice; returns only after a yes. */
    private suspend fun ask(callee: Callee) {
        val card = Card(callee)
        if (!_card.compareAndSet(null, card)) throw CommandFailure("busy", "The owner is already being asked. Wait for that answer.")
        try {
            val yes = withTimeoutOrNull(WAIT_MS) { card.answer.await() }
            Log.i(TAG, "call out: " + when (yes) { true -> "yes"; false -> "no"; null -> "no answer" })
            if (yes == false) throw CommandFailure("declined", "The owner said no to the call. Do not ask again unless they ask you to.")
            if (yes == null) throw CommandFailure("no_answer", "The owner did not answer the question on the Echo Show, so nobody was called.")
        } finally {
            _card.compareAndSet(card, null)
        }
    }

    private fun showPlacing(callee: Callee) {
        val card = Card(callee, placing = true)
        _card.value = card
        scope.launch { delay(PLACING_MS); _card.compareAndSet(card, null) }
    }
}
