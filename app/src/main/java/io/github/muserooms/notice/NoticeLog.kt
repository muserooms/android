package io.github.muserooms.notice

import org.json.JSONObject

/** What the sources told lately, kept on the device: newest last, a week and [max] entries at most. Pure. */
internal class NoticeLog(private val max: Int = 500, private val keepMs: Long = 7 * 24 * 60 * 60 * 1000L) {
    /** One notification or phone call, with everything the source told; [at] in epoch milliseconds. */
    data class Entry(
        val at: Long, val call: Boolean, val app: String, val appName: String, val title: String, val message: String,
        val subtitle: String = "", val phoneTime: String = "", val kind: NoticeKind = NoticeKind.OTHER,
        val number: String = "",
        /** What came of a call, in a word of the phone's part of the app; empty for one kept by an older version. */
        val outcome: String = "", val here: Boolean = false, val talkSeconds: Long = 0,
        val source: NoticeSource = NoticeSource.IPHONE,
    ) {
        /** Tells of a call: the phone's own, or one in another app, which comes as an ordinary notification. */
        val ofCall: Boolean get() = call || CallNotice.isOne(app, kind, title, subtitle, message)
    }

    var entries: List<Entry> = emptyList()
        private set

    fun add(e: Entry, now: Long) { entries = (entries + e).let { prune(it, now) } }

    fun prune(now: Long) { entries = prune(entries, now) }

    private fun prune(list: List<Entry>, now: Long) = list.filter { now - it.at < keepMs }.takeLast(max)

    fun clear() { entries = emptyList() }

    /** An entry of an older version has Apple's number instead. */
    private fun kind(o: JSONObject) = NoticeKind.of(o.optString("kind")) ?: NoticeKind.ofApple(o.optInt("category"))

    /** What Muse may ask about: the owner allows it to read their iPhone's notices, and no other source's. */
    private val ofPhone get() = entries.filter { it.source == NoticeSource.IPHONE }

    /** The calls. Another app's call can come both as a call and as a notification: once is enough. */
    fun calls(): List<Entry> {
        val known = ofPhone.filter { it.call }
        return ofPhone.filter { e -> e.call || e.ofCall && known.none { it.app == e.app && (it.title == e.title || !CallNotice.byKind(e.app, e.kind)) && kotlin.math.abs(it.at - e.at) < 90_000L } }
    }

    fun toJson(): String = org.json.JSONArray().apply {
        entries.forEach { e ->
            put(JSONObject().put("at", e.at).put("call", e.call).put("app", e.app).put("app_name", e.appName)
                .put("title", e.title).put("subtitle", e.subtitle).put("message", e.message)
                .put("phone_time", e.phoneTime).put("kind", e.kind.word).put("source", e.source.name)
                .put("number", e.number).put("outcome", e.outcome).put("here", e.here).put("talk_seconds", e.talkSeconds))
        }
    }.toString()

    /** Puts [json], read late, before what came in the meantime. */
    fun addEarlier(json: String, now: Long) {
        val since = entries
        load(json, now)
        entries = prune(entries + since, now)
    }

    /** Reads what [toJson] wrote; an entry that does not read is skipped, the rest are kept. */
    fun load(json: String, now: Long) {
        val a = runCatching { org.json.JSONArray(json) }.getOrNull()
        entries = (0 until (a?.length() ?: 0)).mapNotNull { i ->
            runCatching {
                val o = a!!.getJSONObject(i)
                Entry(o.getLong("at"), o.optBoolean("call"), o.optString("app"), o.optString("app_name"),
                    o.optString("title"), o.optString("message"), o.optString("subtitle"), o.optString("phone_time"),
                    kind(o), o.optString("number"), o.optString("outcome"), o.optBoolean("here"), o.optLong("talk_seconds"),
                    NoticeSource(o.optString("source", NoticeSource.IPHONE.name)))
            }.getOrNull()
        }.let { prune(it, now) }
    }

    /** The answer to phone.notifications: the notifications, newest first, at most [limit], local times. Calls are in phone.calls. */
    fun listJson(limit: Int, zone: java.time.ZoneId, now: Long): JSONObject {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val items = org.json.JSONArray()
        ofPhone.asReversed().filter { !it.ofCall }.take(limit).forEach { e ->
            items.put(JSONObject()
                .put("time", java.time.Instant.ofEpochMilli(e.at).atZone(zone).format(fmt))
                .put("minutes_ago", ((now - e.at) / 60_000L).coerceAtLeast(0))
                .put("app", e.appName.ifEmpty { e.app })
                .put("bundle_id", e.app)
                .put("category", e.kind.word)
                .put("title", e.title)
                .put("subtitle", e.subtitle)
                .put("message", e.message))
        }
        return JSONObject().put("count", items.length()).put("items", items)
            .put("note", "Calls are left out. For anything about calls use phone.calls; do not answer it from here or from memory.")
    }
}
