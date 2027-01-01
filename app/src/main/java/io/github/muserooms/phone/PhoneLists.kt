package io.github.muserooms.phone

import android.content.Context
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.calls.CallHistory
import io.github.muserooms.phone.calls.CallList
import io.github.muserooms.phone.calls.PastCall
import io.github.muserooms.phone.calls.toPastCall
import io.github.muserooms.phone.contacts.ContactList
import io.github.muserooms.phone.contacts.ContactSearch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What Muse is told of the iPhone's call history and contacts, once the owner allowed it ([MuseReadGate]). */
internal object PhoneLists {
    private const val LIST_NOT_HERE = "Not the whole history: only the calls the Echo Show saw in the last week. The iPhone's own list is copied " +
        "when it connects, in a minute or two. If it stays like this, the iPhone is not connected, or Sync Contacts is off for the Echo Show."

    /** The answer to phone.calls. */
    suspend fun calls(gate: MuseReadGate, context: Context?, notices: PhoneNotices, kind: PastCall.Kind?, query: String, limit: Int): JSONObject {
        val ctx = context ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        gate.pass(MuseReads.CALLS)
        return withContext(Dispatchers.IO) {
            val names = ContactList(ctx).names()
            val list = CallList(ctx)
            val copied = list.read()
            val all = CallHistory.merge(copied, notices.calls().map { it.toPastCall() })
                .map { c -> names[ContactSearch.digits(c.number)]?.takeIf { c.number.isNotEmpty() }?.let { c.copy(name = it) } ?: c }
            callsJson(CallHistory.pick(all, kind, query), limit, ZoneId.systemDefault(), System.currentTimeMillis()).apply {
                if (list.allowed && copied.isEmpty()) put("note", LIST_NOT_HERE)
            }
        }
    }

    fun callsJson(calls: List<PastCall>, limit: Int, zone: ZoneId, now: Long): JSONObject {
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        return JSONObject().put("total", calls.size).put("calls", JSONArray().apply {
            calls.take(limit).forEach { c ->
                put(JSONObject().put("time", Instant.ofEpochMilli(c.at).atZone(zone).format(time))
                    .put("minutes_ago", ((now - c.at) / 60_000L).coerceAtLeast(0)).put("kind", c.kind.name.lowercase()).apply {
                        if (c.name.isNotEmpty()) put("name", c.name)
                        if (c.number.isNotEmpty()) put("number", c.number)
                        if (c.app.isNotEmpty()) put("app", c.app)
                        if (c.talkSeconds > 0) put("talk_seconds", c.talkSeconds).put("talked_on", if (c.here) "echo_show" else "iphone")
                    })
            }
        })
    }

    /** The answer to phone.contacts. */
    suspend fun contacts(gate: MuseReadGate, context: Context?, query: String): JSONObject {
        val wanted = query.trim().take(40)
        if (wanted.none(Char::isLetterOrDigit)) throw CommandFailure("invalid_params", "query is a part of a name or a number")
        val list = ContactList(context ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly."))
        if (!list.allowed) throw CommandFailure("unavailable", "This device does not have the iPhone's contacts.")
        gate.pass(MuseReads.CONTACTS, wanted)
        return withContext(Dispatchers.IO) { list.findJson(wanted, 10) }
    }
}
