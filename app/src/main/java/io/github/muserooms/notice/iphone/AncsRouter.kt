package io.github.muserooms.notice.iphone

import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * What the iPhone's notification events and answers mean, without the Bluetooth: which to ask about,
 * when a call rings, goes on and ends ([AncsCalls]), and which notices to hand on (with their app's name once the phone
 * gave it). [ask] queues a command for the control point; [later] runs a step after a delay (a
 * Handler on the device, a clock in tests). Not thread-safe: call it from one thread.
 */
internal class AncsRouter(
    private val ask: (ByteArray) -> Unit,
    private val later: (Long, () -> Unit) -> Unit,
    private val calls: AncsCalls,
    private val onNews: (PhoneNotice) -> Unit = {},
    private val onGone: (Int) -> Unit = {},
    /** Everything the phone said about a call, to keep. */
    private val onCallSeen: (PhoneNotice) -> Unit = {},
    private val wantsNews: () -> Boolean = { false },
    /** The time as the phone would write it, to tell what came while the link was down. */
    private val clock: () -> LocalDateTime = LocalDateTime::now,
) {
    /** Notifications asked about, by uid, with their category; a removal before the answer drops it. */
    private val pending = HashMap<Int, Int>()
    /** The category of each notice waiting for its app's name. */
    private val categories = HashMap<Int, Int>()
    /** App names the phone gave, by bundle id. */
    private val appNames = HashMap<String, String>()
    /** Notifications waiting for their app's name, by bundle id. */
    private val waiting = HashMap<String, MutableList<Ancs.Attributes>>()
    /** Raised by [reset], so steps scheduled before it do nothing. */
    private var generation = 0
    /** When the link broke that is up again now, or null after a start or a long absence. */
    private var gapSince: LocalDateTime? = null
    /** Notices the phone had already when the link came back, by uid: maybe new to us. */
    private val earlier = HashSet<Int>()
    /** The last notices handed on, without their uid: the phone gives new ones with each link. */
    private val handed = ArrayDeque<Ancs.Attributes>()

    /** One notification of one link: the phone may use a uid again on the next. */
    private data class Id(val link: Int, val uid: Int)
    private fun id(uid: Int) = Id(generation, uid)

    /** Whether [uid] is still waiting for its attributes. */
    fun isPending(uid: Int) = uid in pending

    fun onEvent(e: Ancs.Event) {
        when (e.id) {
            Ancs.EVENT_ADDED -> {
                val old = gapSince != null && earlier.size < CATCH_UP_MAX && Ancs.isEarlierNews(e)
                if (Ancs.mayBeCall(e.category) || ((Ancs.isNews(e) || old) && wantsNews())) {
                    if (old) earlier += e.uid
                    pending[e.uid] = e.category
                    ask(Ancs.askAttributes(e.uid))
                }
            }
            Ancs.EVENT_REMOVED -> {
                pending.remove(e.uid)
                categories.remove(e.uid)
                waiting.values.forEach { list -> list.removeAll { it.uid == e.uid } }
                calls.ended(id(e.uid))
                onGone(e.uid)
            }
        }
    }

    fun onReply(r: Ancs.Reply) {
        when (r) {
            is Ancs.Attributes -> onAttributes(r)
            is Ancs.AppName -> {
                appNames[r.app] = r.name
                waiting.remove(r.app)?.forEach { news(it, r.name) }
            }
        }
    }

    /**
     * The link is gone: forget what was asked. When it [mayReturn] soon, as when the phone moves it to its other radio, a call
     * stays as it was for [HOLD_MS]: the new link tells of it again, and until then it must not look over.
     */
    fun reset(mayReturn: Boolean = false) {
        // A second break before the notices came again: the first one counts.
        val since = gapSince ?: clock()
        generation++
        pending.clear(); categories.clear(); waiting.clear(); earlier.clear()
        if (!mayReturn) {
            gapSince = null
            handed.clear()
            calls.clear()
            return
        }
        gapSince = since
        calls.age()
        val gen = generation
        later(HOLD_MS) { if (gen == generation) calls.dropAged() }
    }

    /** The phone starts to tell its notifications: those it had already come within the next moments. */
    fun begin() {
        if (gapSince?.let { Duration.between(it, clock()).toMillis() > GAP_MAX_MS } == true) gapSince = null
        val gen = generation
        later(CATCH_UP_MS) { if (gen == generation) gapSince = null }
    }

    /** Whether a notice the phone had already came while the link was down. */
    private fun missed(a: Ancs.Attributes): Boolean {
        val since = gapSince ?: return false
        val at = runCatching { LocalDateTime.parse(a.date, PHONE_TIME) }.getOrNull() ?: return false
        return !at.isBefore(since.minusSeconds(CLOCKS_APART_S)) && a.copy(uid = 0) !in handed
    }

    private fun onAttributes(a: Ancs.Attributes) {
        val category = pending.remove(a.uid) ?: return
        if (Ancs.isRinging(category)) {
            calls.rings(id(a.uid), a.title.trim(), a.subtitle.trim())
            onCall(a, category, RING_MAX_MS)
            return
        }
        if (Ancs.isTalking(category, a.app)) {
            calls.talks(id(a.uid))
            onCall(a, category, TALK_MAX_MS)
            return
        }
        if (earlier.remove(a.uid) && !missed(a)) return
        // A category 12 notice from another app is ordinary news.
        if (Ancs.mayBeCall(category) && !wantsNews()) return
        if (a.app.isEmpty() || (a.title.isBlank() && a.message.isBlank())) return
        categories[a.uid] = category
        val name = appNames[a.app]
        if (name != null) { news(a, name); return }
        val list = waiting.getOrPut(a.app) { mutableListOf() }
        list += a
        if (list.size == 1) {
            ask(Ancs.askAppName(a.app))
            // No name in time: show it without one rather than not at all.
            val gen = generation
            later(NAME_WAIT_MS) { if (gen == generation) waiting.remove(a.app)?.forEach { news(it, "") } }
        }
    }

    /** Keeps what the phone said. It always says when a call is over; if that is lost, the call ends after [maxMs]. */
    private fun onCall(a: Ancs.Attributes, category: Int, maxMs: Long) {
        onCallSeen(PhoneNotice(a.uid, a.app, "", a.title.trim(), Ancs.firstLine(a.message), a.message.trim(), a.subtitle.trim(), a.date, category))
        val gen = generation
        val id = id(a.uid)
        later(maxMs) { if (gen == generation) calls.ended(id) }
    }

    private fun news(a: Ancs.Attributes, appName: String) {
        handed.addLast(a.copy(uid = 0))
        while (handed.size > CATCH_UP_MAX) handed.removeFirst()
        onNews(PhoneNotice(a.uid, a.app, appName.trim(), a.title.trim(), Ancs.firstLine(a.message), a.message.trim(),
            a.subtitle.trim(), a.date, categories.remove(a.uid) ?: 0))
    }

    companion object {
        const val NAME_WAIT_MS = 3_000L
        /** How long a call outlives a broken link. Moving to the other radio takes about 3 seconds. */
        const val HOLD_MS = 8_000L
        /** After a longer absence the notices are old news. */
        private const val GAP_MAX_MS = 120_000L
        /** The phone lists what it has within moments of the link coming back. */
        const val CATCH_UP_MS = 15_000L
        /** No more earlier notices are asked about than this, and as many handed on are remembered. */
        const val CATCH_UP_MAX = 40
        /** The clocks of the phone and the Echo Show may differ by a little. */
        private const val CLOCKS_APART_S = 5L
        private val PHONE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        /** Longer than any phone rings before it goes to voicemail. */
        const val RING_MAX_MS = 180_000L
        /** Longer than nearly any call. */
        const val TALK_MAX_MS = 4 * 60 * 60_000L
    }
}
