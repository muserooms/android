package io.github.muserooms.notice

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * The icons of the iPhone's apps, each asked of Apple's App Store lookup by its bundle id once and kept on the device.
 * Only the bundle id and the country leave the Echo Show; Apple's own apps are found there too. They tell which apps the
 * owner has, so they go with the owner ([forget]).
 */
internal class AppIcons(
    private val scope: CoroutineScope,
    /** Null before the app is ready. */
    private val folder: () -> File?,
    private val decode: (ByteArray) -> Bitmap? = { BitmapFactory.decodeByteArray(it, 0, it.size) },
    /** The icon of an app from a store; null when that store does not have the app. */
    private val fetch: (id: String, store: String) -> ByteArray? = ::fromAppStore,
) {
    private val _loaded = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    /** By bundle id; a missing key is not looked up yet. */
    val loaded: StateFlow<Map<String, Bitmap>> = _loaded

    private val failed = ConcurrentHashMap<String, Long>()
    /** Held while something is kept or everything goes. */
    private val lock = Any()
    /** Moves on when the owner goes: what was asked for before is not kept. */
    @Volatile private var owner = 0

    /** Another source's app is never asked about: the store has the iPhone's only, and what else is on the device is not its business. */
    fun load(app: NoticeApp) {
        val id = app.id
        if (app.source != NoticeSource.IPHONE || id.isEmpty() || id in _loaded.value) return
        val dir = folder() ?: return
        val mine = owner
        scope.launch {
            val file = File(dir, "${id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.png")
            val stores = AppStores.near(Locale.getDefault(), TimeZone.getDefault().id)
            // Names the stores that were asked: others may have the app.
            val miss = File(dir, "${file.name}.${stores.joinToString("-")}.miss")
            val bytes = runCatching { file.takeIf(File::exists)?.readBytes() }.getOrNull() ?: run {
                if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < RETRY_MS) return@launch
                if (held(id)) return@launch
                // No answer says nothing about the app: it is asked for again soon, not the next day.
                val fetched = runCatching { stores.firstNotNullOfOrNull { fetch(id, it) } }.getOrElse {
                    Log.i(TAG, "no icon: ${it.javaClass.simpleName}")
                    failed[id] = SystemClock.elapsedRealtime()
                    return@launch
                }
                whileOwner(mine) { keep(dir, file, miss, fetched) }
                fetched ?: return@launch
            }
            val bitmap = decode(bytes) ?: return@launch
            whileOwner(mine) { _loaded.update { it + (id to bitmap) } }
        }
    }

    /** Throws when an icon is still on the disk. */
    fun forget() = synchronized(lock) {
        owner++
        _loaded.value = emptyMap()
        failed.clear()
        if (folder()?.deleteRecursively() == false) throw IOException("icons are still there")
    }

    private fun whileOwner(mine: Int, step: () -> Unit) = synchronized(lock) { if (owner == mine) step() }

    private fun keep(dir: File, file: File, miss: File, fetched: ByteArray?) {
        dir.mkdirs()
        // From before the stores were named.
        File(dir, "${file.name}.miss").delete()
        if (fetched == null) { runCatching { miss.writeText("") }; return }
        miss.delete()
        // Without room to keep it (a full disk) the icon still shows, and no half of it stays behind.
        runCatching { file.writeBytes(fetched) }.onFailure { file.delete(); Log.w(TAG, "icon not kept: ${it.javaClass.simpleName}") }
    }

    private fun held(id: String) = failed[id]?.let { SystemClock.elapsedRealtime() - it < FAILED_MS } == true

    companion object {
        const val FOLDER = "app_icons"
        private const val TAG = "MuseRoomsNotices"
        /** An app that no store has is looked up again after a day. */
        private const val RETRY_MS = 24 * 60 * 60 * 1000L
        private const val FAILED_MS = 5 * 60 * 1000L
    }
}

private fun fromAppStore(id: String, store: String): ByteArray? {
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
        if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > max) throw IOException("too large")
            }
            out.toByteArray()
        }
    } finally {
        c.disconnect()
    }
}
