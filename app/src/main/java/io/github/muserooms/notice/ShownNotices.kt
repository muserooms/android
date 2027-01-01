package io.github.muserooms.notice

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.words.SameWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The notices on the home screen: each comes as it arrives and goes after a few seconds, when its source clears it, or when the
 * owner swipes it up. None shows beside a ringing call, and none of Muse's that the open conversation shows itself.
 */
internal class ShownNotices(
    /** What Muse said and wrote in the conversation that is open now; null with none open. */
    private val museLines: () -> List<String>?,
    private val onShown: (Notice) -> Unit = {},
) {
    private val main = Handler(Looper.getMainLooper())
    private val shelf = NoticeShelf()
    private val timers = HashMap<NoticeId, Runnable>()
    /** When each notice on the shelf came, for the ones that came with a call. */
    private val arrived = HashMap<NoticeId, Long>()
    /** Muse's notices that wait for the conversation to show the same. */
    private val waiting = HashSet<NoticeId>()
    /** The phone is ringing: the call has the screen, and its app's own notice is not shown beside it. */
    private var ringing = false

    private val _shown = MutableStateFlow<List<Notice>>(emptyList())
    val shown: StateFlow<List<Notice>> = _shown

    /** A new one; from the main thread. */
    fun add(n: Notice) {
        if (n.fromMuse && museLines() != null) {
            // The conversation may show the same message itself in a moment.
            waiting += n.id
            main.postDelayed({ if (waiting.remove(n.id) && !inConversation(n)) show(n) }, CONVERSATION_WAIT_MS)
        } else show(n)
    }

    private fun inConversation(n: Notice) = n.fromMuse && SameWords.covered(n.body.ifEmpty { n.message }, museLines().orEmpty())

    /** The conversation shows a new message: its card goes. */
    fun dropShownInConversation() {
        main.post { shelf.shown.filter(::inConversation).forEach { remove(it.id) } }
    }

    /** Puts [n] up at once, unless a call has the screen. */
    fun show(n: Notice) {
        if (ringing) return
        Log.i("MuseRoomsNotices", "notice shown")
        shelf.add(n)
        arrived[n.id] = SystemClock.elapsedRealtime()
        timers.remove(n.id)?.let(main::removeCallbacks)
        // One that dropped off the shelf needs no timer.
        timers.keys.filter { k -> shelf.shown.none { it.id == k } }.forEach { main.removeCallbacks(timers.remove(it)!!); arrived.remove(it) }
        val t = Runnable { remove(n.id) }
        timers[n.id] = t
        main.postDelayed(t, SHOW_MS)
        publish()
        onShown(n)
    }

    /** The phone started ringing (or stopped); from any thread. */
    fun setRinging(on: Boolean) {
        main.post {
            ringing = on
            if (!on) return@post
            val now = SystemClock.elapsedRealtime()
            shelf.shown.filter { now - (arrived[it.id] ?: 0L) < WITH_CALL_MS }.forEach { remove(it.id) }
        }
    }

    /** Its source cleared it, its time ran out, or the owner swiped it away. */
    fun remove(id: NoticeId) {
        waiting.remove(id)
        arrived.remove(id)
        timers.remove(id)?.let(main::removeCallbacks)
        if (shelf.remove(id)) publish()
    }

    /** Takes off all that [gone] says, also what waits; from any thread. */
    fun removeAll(gone: (NoticeId) -> Boolean) {
        main.post { (shelf.shown.map { it.id } + waiting).filter(gone).forEach(::remove) }
    }

    /** An app was turned off. */
    fun removeApp(key: String) {
        main.post { shelf.shown.filter { it.app.key == key }.forEach { remove(it.id) } }
    }

    private fun publish() { _shown.value = shelf.shown }

    companion object {
        /** How long a notice stays, like a phone's banner but long enough to read across a room. */
        const val SHOW_MS = 8_000L
        /** A notice this close before the ring is taken as the calling app's own. */
        private const val WITH_CALL_MS = 4_000L
        /** Longer than the conversation takes to show a message. */
        private const val CONVERSATION_WAIT_MS = 6_000L
    }
}
