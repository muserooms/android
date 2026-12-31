package io.github.muserooms.notice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.SealedFile
import io.github.muserooms.command.MuseReadGate
import io.github.muserooms.command.MuseReads
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.phone.CallRecord
import io.github.muserooms.phone.PastCall
import io.github.muserooms.talk.CallThread
import io.github.muserooms.talk.SameWords
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/** The notices on screen, newest first, and what the owner chose about them. Pure; [PhoneNotices] holds one. */
internal class NoticeShelf(private val max: Int = 2) {
    var shown: List<PhoneNotice> = emptyList()
        private set

    /** Puts [n] on top; the oldest beyond [max] drops off. A notice the phone sent again replaces itself. */
    fun add(n: PhoneNotice) {
        shown = (listOf(n) + shown.filter { it.uid != n.uid }).take(max)
    }

    /** Takes [uid] off; whether it was shown. */
    fun remove(uid: Int): Boolean {
        val before = shown.size
        shown = shown.filter { it.uid != uid }
        return shown.size != before
    }

    fun clear() { shown = emptyList() }
}

/** What the iPhone said lately, kept on the device: newest last, a week and [max] entries at most. Pure. */
internal class NoticeLog(private val max: Int = 500, private val keepMs: Long = 7 * 24 * 60 * 60 * 1000L) {
    /** One notification or phone call, with everything the phone told; [at] in epoch milliseconds. */
    data class Entry(
        val at: Long, val call: Boolean, val app: String, val appName: String, val title: String, val message: String,
        val subtitle: String = "", val phoneTime: String = "", val category: Int = 0,
        val number: String = "",
        /** What came of a call ([CallRecord.Outcome], in lower case); empty for one kept by an older version. */
        val outcome: String = "", val here: Boolean = false, val talkSeconds: Long = 0,
    ) {
        /** Tells of a call: the phone's own, or one in another app, which comes as an ordinary notification. */
        val ofCall: Boolean get() = call || CallNotice.isOne(app, category, title, subtitle, message)
    }

    var entries: List<Entry> = emptyList()
        private set

    fun add(e: Entry, now: Long) { entries = (entries + e).let { prune(it, now) } }

    fun prune(now: Long) { entries = prune(entries, now) }

    private fun prune(list: List<Entry>, now: Long) = list.filter { now - it.at < keepMs }.takeLast(max)

    fun clear() { entries = emptyList() }

    /** The calls. Another app's call can come both as a call and as a notification: once is enough. */
    fun calls(): List<Entry> {
        val known = entries.filter { it.call }
        return entries.filter { e -> e.call || e.ofCall && known.none { it.app == e.app && (it.title == e.title || !CallNotice.byKind(e.app, e.category)) && kotlin.math.abs(it.at - e.at) < 90_000L } }
    }

    fun toJson(): String = org.json.JSONArray().apply {
        entries.forEach { e ->
            put(JSONObject().put("at", e.at).put("call", e.call).put("app", e.app).put("app_name", e.appName)
                .put("title", e.title).put("subtitle", e.subtitle).put("message", e.message)
                .put("phone_time", e.phoneTime).put("category", e.category)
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
                    o.optInt("category"), o.optString("number"), o.optString("outcome"), o.optBoolean("here"), o.optLong("talk_seconds"))
            }.getOrNull()
        }.let { prune(it, now) }
    }

    /** Apple's notification categories, by number. */
    private fun categoryName(c: Int) = when (c) {
        1 -> "incoming_call"; 2 -> "missed_call"; 3 -> "voicemail"; 4 -> "social"; 5 -> "schedule"; 6 -> "email"
        12 -> "active_call"; 7 -> "news"; 8 -> "health_and_fitness"; 9 -> "business_and_finance"; 10 -> "location"; 11 -> "entertainment"
        else -> "other"
    }

    /** The answer to phone.notifications: the notifications, newest first, at most [limit], local times. Calls are in phone.calls. */
    fun listJson(limit: Int, zone: java.time.ZoneId, now: Long): JSONObject {
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val items = org.json.JSONArray()
        entries.asReversed().filter { !it.ofCall }.take(limit).forEach { e ->
            items.put(JSONObject()
                .put("time", java.time.Instant.ofEpochMilli(e.at).atZone(zone).format(fmt))
                .put("minutes_ago", ((now - e.at) / 60_000L).coerceAtLeast(0))
                .put("app", e.appName.ifEmpty { e.app })
                .put("bundle_id", e.app)
                .put("category", categoryName(e.category))
                .put("title", e.title)
                .put("subtitle", e.subtitle)
                .put("message", e.message))
        }
        return JSONObject().put("count", items.length()).put("items", items)
            .put("note", "Calls are left out. For anything about calls use phone.calls; do not answer it from here or from memory.")
    }
}

/**
 * The set iPhone's notifications on the home screen: shown as they come, each gone after a few
 * seconds, when the phone clears it, or when the owner swipes it up. The owner can turn off all of
 * them or any app that has sent one; what is off is neither shown nor kept. What shows, and each
 * ringing call, is kept on the device ([NoticeLog]) for Muse to read if the owner allows it. App names
 * and icons are kept too.
 */
internal object PhoneNotices {
    private const val TAG = "MuseRoomsNotices"
    /** How long a notice stays, like a phone's banner but long enough to read across a room. */
    const val SHOW_MS = 8_000L
    private const val PREFS = "phone_notices"
    private const val ICON_DIR = "app_icons"
    /** A failed icon lookup is tried again after a day. */
    private const val ICON_RETRY_MS = 24 * 60 * 60 * 1000L
    private const val ICON_FAILED_MS = 5 * 60 * 1000L

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One writer for the log file, so writes and the owner's "clear" happen in order. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)
    private var context: Context? = null
    private val shelf = NoticeShelf()
    private val timers = HashMap<Int, Runnable>()
    /** When each notice on the shelf came, for the ones that came with a call. */
    private val arrived = HashMap<Int, Long>()
    /** The phone is ringing: the call has the screen, and its app's own notice is not shown beside it. */
    private var ringing = false
    /** A notice this close before the ring is taken as the calling app's own. */
    private const val WITH_CALL_MS = 4_000L

    private val _shown = MutableStateFlow<List<PhoneNotice>>(emptyList())
    val shown: StateFlow<List<PhoneNotice>> = _shown

    /** An app that has sent a notice: its bundle id, its name, and whether the owner lets it show. */
    data class App(val id: String, val name: String, val on: Boolean)

    private val _apps = MutableStateFlow<List<App>>(emptyList())
    val apps: StateFlow<List<App>> = _apps

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled

    private val log = NoticeLog()
    /** Its messages and callers are the owner's: encrypted, as the device's storage is not. */
    @Volatile private var logFile: SealedFile? = null
    /** The Muse app on the iPhone. */
    private const val MUSE_APP = "com.facebook.hatch"
    /** Longer than [CallThread] takes to show a message. */
    private const val CONVERSATION_WAIT_MS = 6_000L
    private const val READ_AGAIN_MS = 30_000L
    const val LOG_FILE = "phone_notices.sealed"
    /** From before it was encrypted. */
    const val PLAIN_LOG_FILE = "phone_notices.json"

    /** Icons loaded so far, by bundle id; a missing key is not looked up yet. */
    private val _icons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val icons: StateFlow<Map<String, Bitmap>> = _icons

    /** What Muse said and wrote in the conversation that is open now; null with none open. */
    @Volatile private var museLines: () -> List<String>? = { null }

    fun initialize(ctx: Context, museLines: () -> List<String>?) {
        if (context != null) return
        this.museLines = museLines
        context = ctx.applicationContext
        val p = prefs() ?: return
        _enabled.value = p.getBoolean("enabled", true)
        MuseReadGate.load(p)
        _apps.value = readApps()
        logFile = SealedFile(File(ctx.filesDir, LOG_FILE), File(ctx.filesDir, PLAIN_LOG_FILE), AndroidKeystoreSealer("muserooms-notices"))
        // Android Keystore can fail once and work the next time.
        val read = runCatching { logFile?.read() }.recoverCatching { logFile?.read() }
            .onFailure { Log.w(TAG, "log not read: ${it.javaClass.simpleName}") }
        read.getOrNull()?.let { text -> synchronized(log) { log.load(text, System.currentTimeMillis()) } }
        if (logFile?.waiting == true) scope.launch { delay(READ_AGAIN_MS); save() }
    }

    private fun prefs() = context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Writes the log as it is when the writer gets to it; the latest state always wins. */
    private fun save() {
        val f = logFile ?: return
        scope.launch(writer) {
            if (f.waiting) runCatching { f.read() }.onSuccess { if (it != null) synchronized(log) { log.addEarlier(it, System.currentTimeMillis()) } }
            // Still not: what is there stays, and the next save tries again.
            if (f.waiting) return@launch
            val json = synchronized(log) { if (log.entries.isEmpty()) null else log.toJson() }
            if (json == null) { f.delete(); return@launch }
            runCatching { f.write(json) }.onFailure { Log.w(TAG, "log not saved: ${it.javaClass.simpleName}") }
        }
    }

    private fun readApps(): List<App> {
        val p = prefs() ?: return emptyList()
        val off = p.getStringSet("off", emptySet()).orEmpty()
        val names = runCatching { JSONObject(p.getString("names", "{}") ?: "{}") }.getOrElse { JSONObject() }
        return names.keys().asSequence().map { App(it, names.optString(it), it !in off) }.sortedBy { it.name.lowercase() }.toList()
    }

    /** The owner's switch for every iPhone notice. */
    fun setEnabled(on: Boolean) {
        prefs()?.edit()?.putBoolean("enabled", on)?.apply()
        _enabled.value = on
        if (!on) clear()
    }

    /** How many are kept now. */
    fun logSize(): Int = synchronized(log) { log.prune(System.currentTimeMillis()); log.entries.size }

    /** Drops what was kept: the owner's button, or a new owner. */
    fun forgetLog() {
        synchronized(log) { log.clear() }
        // First, so that a text not read yet does not come back.
        logFile?.let { f -> scope.launch(writer) { f.delete() } }
        save()
    }

    /** A new owner: nothing of the last one's is kept, their iPhone's apps included, and Muse may not read until they allow it. */
    fun forgetOwner() {
        forgetLog()
        prefs()?.edit()?.remove("names")?.remove("off")?.apply()
        _apps.value = readApps()
        MuseReadGate.forgetOwner()
    }

    /** A call that is over, with all the phone said about it, for the log. */
    fun recordCall(call: CallRecord) {
        val n = call.notice
        keep(NoticeLog.Entry(call.at, true, n?.app.orEmpty(), n?.appName.orEmpty(), n?.title.orEmpty(), n?.body.orEmpty(),
            n?.subtitle.orEmpty(), n?.date.orEmpty(), n?.category ?: 0, call.number, call.outcome.name.lowercase(), call.here,
            call.talkMs / 1000))
    }

    private fun keep(e: NoticeLog.Entry) {
        synchronized(log) { log.add(e, System.currentTimeMillis()) }
        save()
    }

    /** The calls kept on the device, for the call history. */
    internal fun calls(): List<PastCall> = synchronized(log) { log.prune(System.currentTimeMillis()); log.calls() }.map { e ->
        PastCall(e.at, when (e.outcome) {
            "answered" -> PastCall.Kind.ANSWERED
            "not_answered" -> PastCall.Kind.MISSED
            "outgoing" -> PastCall.Kind.OUTGOING
            else -> PastCall.Kind.UNKNOWN
        }, e.number, e.title.ifEmpty { e.message }, if (e.app.isEmpty() || e.app == Ancs.PHONE_APP) "" else e.appName.ifEmpty { e.app }, e.talkSeconds, e.here)
    }

    /** The answer to Muse's phone.notifications. */
    suspend fun listForMuse(limit: Int): JSONObject {
        MuseReadGate.pass(MuseReads.NOTICES)
        val now = System.currentTimeMillis()
        return synchronized(log) { log.prune(now); log.listJson(limit, java.time.ZoneId.systemDefault(), now) }
    }

    /** The owner's switch for one app. */
    fun setAppOn(id: String, on: Boolean) {
        val p = prefs() ?: return
        val off = p.getStringSet("off", emptySet()).orEmpty().toMutableSet()
        if (on) off.remove(id) else off.add(id)
        p.edit().putStringSet("off", off).apply()
        _apps.value = readApps()
        if (!on) main.post { shelf.shown.filter { it.app == id }.forEach { remove(it.uid) } }
    }

    /** Whether the phone should be asked about new notices at all. */
    fun wanted(): Boolean = _enabled.value

    /**
     * A new notification on the phone; from the main thread. Its app joins the list either way; one
     * the owner turned off (all, or its app) is neither kept nor shown. While the phone rings it is
     * kept but not shown.
     */
    fun add(n: PhoneNotice) {
        remember(n.app, n.appName)
        if (!_enabled.value || _apps.value.any { it.id == n.app && !it.on }) return
        keep(NoticeLog.Entry(System.currentTimeMillis(), false, n.app, n.appName, n.title, n.body.ifEmpty { n.message },
            n.subtitle, n.date, n.category))
        if (n.app == MUSE_APP && museLines() != null) {
            // The conversation may show the same message itself in a moment.
            waiting += n.uid
            main.postDelayed({ if (waiting.remove(n.uid) && !inConversation(n)) show(n) }, CONVERSATION_WAIT_MS)
        } else show(n)
    }

    /** Shows a made-up one, to check the screen: it is not kept, and Muse never reads it. */
    fun sample(n: PhoneNotice) = show(n)

    /** Muse's notifications that wait for the conversation to show the same. */
    private val waiting = HashSet<Int>()

    private fun inConversation(n: PhoneNotice) = n.app == MUSE_APP &&
        SameWords.covered(n.body.ifEmpty { n.message }, museLines().orEmpty())

    /** The conversation shows a new message: its card goes. */
    fun dropShownInConversation() {
        main.post { shelf.shown.filter(::inConversation).forEach { remove(it.uid) } }
    }

    private fun show(n: PhoneNotice) {
        if (ringing) return
        Log.i(TAG, "notice shown")
        shelf.add(n)
        arrived[n.uid] = android.os.SystemClock.elapsedRealtime()
        timers.remove(n.uid)?.let(main::removeCallbacks)
        // One that dropped off the shelf needs no timer.
        timers.keys.filter { k -> shelf.shown.none { it.uid == k } }.forEach { main.removeCallbacks(timers.remove(it)!!); arrived.remove(it) }
        val t = Runnable { remove(n.uid) }
        timers[n.uid] = t
        main.postDelayed(t, SHOW_MS)
        publish()
        loadIcon(n.app)
    }

    /** The phone started ringing (or stopped); from any thread. */
    fun setRinging(on: Boolean) {
        main.post {
            ringing = on
            if (!on) return@post
            val now = android.os.SystemClock.elapsedRealtime()
            shelf.shown.filter { now - (arrived[it.uid] ?: 0L) < WITH_CALL_MS }.forEach { remove(it.uid) }
        }
    }

    /** The phone cleared it, its time ran out, or the owner swiped it away. */
    fun remove(uid: Int) {
        waiting.remove(uid)
        arrived.remove(uid)
        timers.remove(uid)?.let(main::removeCallbacks)
        if (shelf.remove(uid)) publish()
    }

    /** The phone went away: nothing it said stays on screen. */
    fun clear() {
        main.post {
            timers.values.forEach(main::removeCallbacks)
            timers.clear()
            arrived.clear()
            waiting.clear()
            shelf.clear()
            publish()
        }
    }

    private fun publish() { _shown.value = shelf.shown }

    private fun remember(id: String, name: String) {
        if (id.isEmpty()) return
        val p = prefs() ?: return
        val names = runCatching { JSONObject(p.getString("names", "{}") ?: "{}") }.getOrElse { JSONObject() }
        if (names.optString(id, "") == name || (name.isEmpty() && names.has(id))) return
        names.put(id, name.ifEmpty { id })
        p.edit().putString("names", names.toString()).apply()
        _apps.value = readApps()
    }

    /** The icons of the apps in the list, for the settings: from the device, asked for once when missing. */
    fun loadIcons(ids: List<String>) = ids.forEach(::loadIcon)

    /** The iPhone has shared its notifications at least once: the "turn on sharing" hint is no longer needed. */
    fun markShared() {
        val p = prefs() ?: return
        if (!p.getBoolean("shared", false)) p.edit().putBoolean("shared", true).apply()
    }

    fun everShared(): Boolean = prefs()?.getBoolean("shared", false) ?: false

    /**
     * The app's icon, asked of Apple's App Store lookup by its bundle id once and kept on the device.
     * Only the bundle id and the country leave the Echo Show; Apple's own apps are found there too.
     */
    private fun loadIcon(id: String) {
        if (id.isEmpty() || id in _icons.value) return
        val ctx = context ?: return
        scope.launch {
            val dir = File(ctx.filesDir, ICON_DIR).apply { mkdirs() }
            val file = File(dir, "${id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.png")
            val stores = AppStores.near(Locale.getDefault(), TimeZone.getDefault().id)
            // Names the stores that were asked: others may have the app.
            val miss = File(dir, "${file.name}.${stores.joinToString("-")}.miss")
            val bitmap = if (file.exists()) BitmapFactory.decodeFile(file.path) else {
                if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < ICON_RETRY_MS) return@launch
                if (iconHeld(id)) return@launch
                // No answer says nothing about the app: it is asked for again soon, not the next day.
                val fetched = runCatching { stores.firstNotNullOfOrNull { fetchIcon(id, it) } }.getOrElse {
                    Log.i(TAG, "no icon: ${it.javaClass.simpleName}")
                    iconFailed[id] = SystemClock.elapsedRealtime()
                    return@launch
                }
                // From before the stores were named.
                File(dir, "${file.name}.miss").delete()
                if (fetched == null) { runCatching { miss.writeText("") }; return@launch }
                miss.delete()
                // Without room to keep it (a full disk) the icon still shows, and no half of it stays behind.
                runCatching { file.writeBytes(fetched) }.onFailure { file.delete(); Log.w(TAG, "icon not kept: ${it.javaClass.simpleName}") }
                BitmapFactory.decodeByteArray(fetched, 0, fetched.size)
            } ?: return@launch
            _icons.update { it + (id to bitmap) }
        }
    }

    private val iconFailed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private fun iconHeld(id: String) = iconFailed[id]?.let { SystemClock.elapsedRealtime() - it < ICON_FAILED_MS } == true

    private fun fetchIcon(id: String, store: String): ByteArray? {
        val lookup = "https://itunes.apple.com/lookup?bundleId=" + URLEncoder.encode(id, "UTF-8") + "&country=$store"
        val json = JSONObject(String(get(lookup, 256 * 1024), Charsets.UTF_8))
        val result = json.optJSONArray("results")?.optJSONObject(0) ?: return null
        val art = result.optString("artworkUrl100").ifEmpty { result.optString("artworkUrl60") }
        if (!art.startsWith("https://")) return null
        // 100 px is enough for a card on a 960 x 480 screen.
        return get(art, 512 * 1024)
    }

    private fun get(url: String, max: Int): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "muse-rooms")
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > max) throw java.io.IOException("too large")
                }
                out.toByteArray()
            }
        } finally {
            c.disconnect()
        }
    }
}
