package io.github.muserooms.phone.calls

import io.github.muserooms.phone.contacts.ContactSearch
import kotlin.math.abs

/** One call of the history. [name] and [number] are empty when not known. */
internal data class PastCall(
    /** When it began, in epoch milliseconds. */
    val at: Long,
    val kind: Kind,
    val number: String,
    val name: String = "",
    /** The app that carried it, when not the phone itself. */
    val app: String = "",
    val talkSeconds: Long = 0,
    val here: Boolean = false,
) {
    enum class Kind { ANSWERED, MISSED, OUTGOING, UNKNOWN }
}

/**
 * The phone's calls from two sources: the phone's own list ([phone]), copied when it connects, and what the
 * Echo Show saw ([seen]). The phone's list is right about every call it is old enough for; the Echo Show adds
 * the calls since, the length of the talk, and calls in other apps. Pure.
 */
internal object CallHistory {
    /** The phone and the Echo Show put the start of one call this far apart at most. */
    private const val SAME_MS = 90_000L

    /** Newest first, each call once. */
    fun merge(phone: List<PastCall>, seen: List<PastCall>): List<PastCall> {
        val left = seen.toMutableList()
        val both = phone.map { p ->
            val s = left.filter { same(p, it) }.minByOrNull { abs(it.at - p.at) } ?: return@map p
            left -= s
            p.copy(name = p.name.ifEmpty { s.name }, app = s.app, talkSeconds = s.talkSeconds, here = s.here)
        }
        val newest = phone.maxOfOrNull { it.at } ?: Long.MIN_VALUE
        val oldest = phone.minOfOrNull { it.at } ?: Long.MIN_VALUE
        // One the phone's list should have, but has not, was seen wrongly or deleted on the phone.
        return (both + left.filter { it.app.isNotEmpty() || it.at > newest || it.at < oldest }).sortedByDescending { it.at }
    }

    /** Those of [kind] (any when null) with someone whose name or number matches [query] (anyone when empty). */
    fun pick(calls: List<PastCall>, kind: PastCall.Kind?, query: String): List<PastCall> = calls.filter { c ->
        (kind == null || c.kind == kind) && (query.isEmpty() || ContactSearch.matches(query, listOf(c.name), listOf(c.number)))
    }

    /** Whether answered or made is not compared: the Echo Show can take one for the other. */
    private fun same(phone: PastCall, seen: PastCall) = abs(phone.at - seen.at) <= SAME_MS &&
        (seen.number.isEmpty() || phone.number.isEmpty() || ContactSearch.digits(seen.number) == ContactSearch.digits(phone.number))
}
