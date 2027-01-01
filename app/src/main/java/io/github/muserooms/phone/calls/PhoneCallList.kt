package io.github.muserooms.phone.calls

import io.github.muserooms.notice.iphone.AncsCalls
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls

/** Together with what the hands-free connection tells, for a phone that does not share its notifications. */
internal fun PhoneCalls.with(line: HandsFreeState) = PhoneCalls(
    ringing = ringing ?: if (line.ringing) PhoneCaller("") else null,
    talking = talking || line.active,
    dialing = line.dialing,
)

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
