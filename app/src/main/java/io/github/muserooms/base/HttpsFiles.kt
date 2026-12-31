package io.github.muserooms.base

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What a public address answers, over https only and never more than expected. */
internal object HttpsFiles {
    private const val MAX_APK = 64L * 1024 * 1024
    private const val FREE_MARGIN = 32L * 1024 * 1024
    private const val TIMEOUT_MS = 30_000

    /** The first address [url] leads to that is [wanted], without reading it; null when it leads elsewhere. */
    fun follow(url: String, wanted: (String) -> Boolean): String? {
        var found: String? = null
        val c = open(url) { next -> wanted(next).also { if (it) found = next } }
        c?.disconnect()
        return found
    }

    fun open(url: String): HttpURLConnection = open(url) { false }!!

    /** How an address is reached; tests answer in place of the network. */
    var connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }

    /** Opens [url] over https, through its redirects; null when [stop] says so for one of them. */
    private fun open(url: String, stop: (String) -> Boolean): HttpURLConnection? {
        var target = URL(url)
        repeat(5) {
            if (target.protocol != "https") throw IOException("not https: ${target.host}")
            val c = connect(target)
            c.instanceFollowRedirects = false
            c.connectTimeout = TIMEOUT_MS
            c.readTimeout = TIMEOUT_MS
            c.setRequestProperty("User-Agent", "muse-rooms-updater")
            c.setRequestProperty("Accept", "*/*")
            when (c.responseCode) {
                in 200..299 -> return c
                301, 302, 303, 307, 308 -> {
                    val next = c.getHeaderField("Location") ?: throw IOException("redirect without a location")
                    c.disconnect()
                    target = URL(target, next)
                    if (stop(target.toString())) return null
                }
                else -> { c.disconnect(); throw IOException("HTTP ${c.responseCode} from ${target.host}") }
            }
        }
        throw IOException("too many redirects")
    }

    /** What [url] answers over https, up to [max] bytes. */
    fun get(url: String, max: Int): ByteArray = read(open(url), max)

    fun read(c: HttpURLConnection, max: Int): ByteArray {
        try {
            c.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > max) throw IOException("response too large")
                }
                return out.toByteArray()
            }
        } finally { c.disconnect() }
    }

    /** Saves [url] to [dest] and returns its SHA-256 in hex. */
    fun download(url: String, dest: File, dir: File): String {
        val c = open(url)
        try {
            val length = c.contentLengthLong
            if (length > MAX_APK) throw IOException("APK too large")
            if (dir.usableSpace < maxOf(length, 0L) + FREE_MARGIN) throw IOException("not enough free space")
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            c.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_APK) throw IOException("APK too large")
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                    }
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        } finally { c.disconnect() }
    }
}
