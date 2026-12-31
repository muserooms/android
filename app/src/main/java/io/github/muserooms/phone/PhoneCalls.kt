package io.github.muserooms.phone

import io.github.muserooms.notice.AncsCalls

/** Who is calling, as the phone shows it. */
data class PhoneCaller(
    /** Empty when the phone gives no name. */
    val name: String,
    /** What the phone shows under the name, such as the number's area or "mobile"; may be empty. */
    val detail: String = "",
    /** As written for reading; empty where only the notification tells of the call, or when withheld. */
    val number: String = "",
)

/** The set phone's calls at one moment. */
data class PhoneCalls(
    /** The call that rings now, or null. */
    val ringing: PhoneCaller? = null,
    /** A call is going on: answered, or made from the phone. */
    val talking: Boolean = false,
    /** The owner made a call and waits for the other end to pick up. */
    val dialing: Boolean = false,
) {
    /** The owner is busy with the phone. */
    val busy: Boolean get() = ringing != null || talking || dialing

    /** For the log and dumpsys: never a name. */
    internal val forLog: String get() = when { ringing != null -> "call ringing"; talking -> "call going on"; else -> "no call" }

    /** Together with what the hands-free connection tells, for a phone that does not share its notifications. */
    internal fun with(line: HandsFreeState) = PhoneCalls(
        ringing = ringing ?: if (line.ringing) PhoneCaller("") else null,
        talking = talking || line.active,
        dialing = line.dialing,
    )
}

/**
 * Keeps the phone's calls by notification id and tells [onChange] when what they add up to changes.
 * Pure; not thread-safe.
 */
internal class PhoneCallList(private val onChange: (PhoneCalls) -> Unit) : AncsCalls {
    /** Oldest first. */
    private val ringing = LinkedHashMap<Any, PhoneCaller>()
    private val talking = HashSet<Any>()
    /** From before the link broke: they count until the new link tells of a call, or [dropAged]. */
    private val aged = HashSet<Any>()

    var now = PhoneCalls()
        private set

    override fun rings(id: Any, name: String, detail: String) {
        forgetAged()
        ringing.remove(id)
        ringing[id] = PhoneCaller(name, detail)
        update()
    }

    override fun talks(id: Any) {
        forgetAged()
        talking += id
        update()
    }

    override fun ended(id: Any) {
        ringing.remove(id)
        talking.remove(id)
        update()
    }

    override fun age() { aged.addAll(ringing.keys); aged.addAll(talking) }

    override fun dropAged() { forgetAged(); update() }

    private fun forgetAged() {
        ringing.keys.removeAll(aged)
        talking.removeAll(aged)
        aged.clear()
    }

    override fun clear() {
        ringing.clear()
        talking.clear()
        aged.clear()
        update()
    }

    /** With several calls ringing, the newest is the one to show. */
    private fun update() {
        val next = PhoneCalls(ringing.values.lastOrNull(), talking.isNotEmpty())
        if (next == now) return
        now = next
        onChange(next)
    }
}
