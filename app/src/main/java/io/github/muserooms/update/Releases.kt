package io.github.muserooms.update

import io.github.muserooms.BuildConfig
import io.github.muserooms.base.HttpsFiles
import java.io.File

/** The app's releases on GitHub: whether one is newer than this app, and its APK with the checksum it must have. */
internal object Releases {
    /** Leads to the page of the latest release. Not GitHub's API: that takes 60 requests an hour from all devices of a network together. */
    private const val LATEST = "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases/latest"
    private const val SUMS = "SHA256SUMS"
    private const val MAX_SUMS = 64 * 1024

    data class Release(val version: String, val apkUrl: String, val apkName: String, val sumsUrl: String, val date: String = "")

    /** The latest release when it is newer than this app and has what an update needs, else null. */
    fun latest(): Release? {
        val page = HttpsFiles.follow(LATEST) { TAG_PAGE.matches(it) } ?: return null
        val version = versionOf(page) ?: return null
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return null
        val sumsUrl = page.replace("/releases/tag/", "/releases/download/") + "/$SUMS"
        val c = HttpsFiles.open(sumsUrl)
        val day = c.lastModified
        return releaseFrom(version, sumsUrl, HttpsFiles.read(c, MAX_SUMS).toString(Charsets.UTF_8), day)
    }

    /** Downloads [release] to [apk], in a folder made anew. Null when it is the file its checksum is for, else what is wrong. */
    fun fetch(release: Release, apk: File): String? {
        val sums = HttpsFiles.get(release.sumsUrl, MAX_SUMS).toString(Charsets.UTF_8)
        val want = checksumFor(sums, release.apkName) ?: return "no checksum for ${release.apkName}"
        val dir = apk.parentFile!!.apply { deleteRecursively(); mkdirs() }
        return if (HttpsFiles.download(release.apkUrl, apk, dir).equals(want, ignoreCase = true)) null else "checksum does not match"
    }

    private val TAG_PAGE = Regex("https://github\\.com/[^/?#]+/[^/?#]+/releases/tag/[^/?#]+")

    /** The version a release's page is for (".../releases/tag/v1.2.3"), or null for any other address. */
    fun versionOf(page: String): String? =
        page.takeIf { TAG_PAGE.matches(it) }?.substringAfterLast('/')?.removePrefix("v")?.takeIf { parseVersion(it) != null }

    /** The release from its list of checksums, which names the APK; null when it lists none. [publishedMs]: 0 when unknown. */
    fun releaseFrom(version: String, sumsUrl: String, sums: String, publishedMs: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Release? {
        val apk = Regex("^[0-9a-fA-F]{64} [ *]([A-Za-z0-9._-]+\\.apk)$", RegexOption.MULTILINE).find(sums.replace("\r", ""))?.groupValues?.get(1) ?: return null
        // The day is the device's (a release at 0:30 in Tokyo is that day).
        val date = if (publishedMs > 0) java.time.Instant.ofEpochMilli(publishedMs).atZone(zone).toLocalDate().toString() else ""
        return Release(version, sumsUrl.substringBeforeLast('/') + "/" + apk, apk, sumsUrl, date)
    }

    /** "1.2.3" as numbers; null for anything else. */
    fun parseVersion(v: String): List<Int>? {
        val parts = v.split('.')
        if (parts.size != 3) return null
        return parts.map { p -> p.toIntOrNull()?.takeIf { it >= 0 && p == it.toString() } ?: return null }
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parseVersion(candidate) ?: return false
        val b = parseVersion(current) ?: return false
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    /** The SHA-256 for [name] in a sha256sum listing ("<hex>  <name>" or "<hex> *<name>"). */
    fun checksumFor(sums: String, name: String): String? = sums.lineSequence().mapNotNull { line ->
        val m = Regex("^([0-9a-fA-F]{64}) [ *](.+)$").find(line.trim()) ?: return@mapNotNull null
        m.groupValues[1].takeIf { m.groupValues[2] == name }
    }.firstOrNull()
}
