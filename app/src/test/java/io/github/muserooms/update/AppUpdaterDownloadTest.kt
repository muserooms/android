package io.github.muserooms.update

import io.github.muserooms.base.HttpsFiles
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** An update is taken only from https, whole, and when it is the file its checksum names. */
class AppUpdaterDownloadTest {
    @get:Rule val temp = TemporaryFolder()

    private class Answer(url: URL, private val status: Int, private val body: ByteArray, private val to: String?, private val length: Long) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getHeaderField(name: String?) = to.takeIf { name == "Location" }
        override fun getContentLengthLong() = length
        override fun getInputStream() = body.inputStream()
    }

    private val network = HttpsFiles.connect
    private val site = HashMap<String, (URL) -> HttpURLConnection>()
    private val asked = mutableListOf<String>()
    private val base = "https://github.com/x/y/releases/download/v99.0.0"
    private val release = Releases.Release("99.0.0", "$base/app.apk", "app.apk", "$base/SHA256SUMS")
    private val good = ByteArray(200_000) { (it * 7).toByte() }
    private val apk by lazy { File(temp.root, "update/update.apk") }

    private fun page(url: String, body: ByteArray = ByteArray(0), status: Int = 200, to: String? = null, length: Long = body.size.toLong()) {
        site[url] = { Answer(it, status, body, to, length) }
    }

    private fun sums(of: ByteArray, name: String = "app.apk") =
        (MessageDigest.getInstance("SHA-256").digest(of).joinToString("") { "%02x".format(it) } + "  $name\n").toByteArray()

    @Before fun answer() {
        HttpsFiles.connect = { url -> asked += url.toString(); site[url.toString()]?.invoke(url) ?: Answer(url, 404, ByteArray(0), null, 0) }
        page(release.sumsUrl, sums(good))
        page(release.apkUrl, good)
    }

    @After fun network() { HttpsFiles.connect = network }

    @Test fun theRightFileIsTaken() {
        // GitHub keeps the files elsewhere.
        page(release.apkUrl, status = 302, to = "https://files.example.com/app")
        page("https://files.example.com/app", good)
        assertNull(Releases.fetch(release, apk))
        assertArrayEquals(good, apk.readBytes())
    }

    @Test fun aChangedOrCutOffFileIsNot() {
        page(release.apkUrl, good.copyOf().also { it[100_000]++ })
        assertEquals("checksum does not match", Releases.fetch(release, apk))
        page(release.apkUrl, good.copyOf(100_000), length = good.size.toLong())
        assertEquals("checksum does not match", Releases.fetch(release, apk))
    }

    @Test fun withoutAChecksumNothingIsDownloaded() {
        page(release.sumsUrl, sums(good, "other.apk"))
        assertEquals("no checksum for app.apk", Releases.fetch(release, apk))
        assertFalse(release.apkUrl in asked)
    }

    @Test fun aHalfDownloadOfBeforeIsGone() {
        apk.parentFile!!.mkdirs()
        val old = File(apk.parentFile, "old.apk").apply { writeText("half") }
        assertNull(Releases.fetch(release, apk))
        assertFalse(old.exists())
    }

    @Test fun itNeverLeavesHttps() {
        page(release.apkUrl, status = 302, to = "http://files.example.com/app")
        page("http://files.example.com/app", good)
        assertThrows(IOException::class.java) { Releases.fetch(release, apk) }
        assertFalse("http://files.example.com/app" in asked)
    }

    @Test fun endlessRedirectsErrorsAndHugeFilesStopIt() {
        page(release.apkUrl, status = 302, to = "app.apk")
        assertThrows(IOException::class.java) { Releases.fetch(release, apk) }
        page(release.apkUrl, status = 500)
        assertThrows(IOException::class.java) { Releases.fetch(release, apk) }
        page(release.apkUrl, good, length = 1L shl 30)
        assertThrows(IOException::class.java) { Releases.fetch(release, apk) }
        page(release.sumsUrl, ByteArray(100_000))
        assertThrows(IOException::class.java) { Releases.fetch(release, apk) }
    }

    @Test fun aNewReleaseIsFoundAndAskedForOnce() = runBlocking {
        val updater = noUpdates()
        val home = "https://github.com/${io.github.muserooms.BuildConfig.UPDATE_REPOSITORY}/releases"
        page("$home/latest", status = 302, to = "$home/tag/v99.0.0")
        page("$home/download/v99.0.0/SHA256SUMS", sums(good))
        assertEquals("$home/download/v99.0.0/app.apk", updater.check()?.apkUrl)
        assertEquals("99.0.0", updater.available.value?.version)
        assertFalse("the page itself is not read", "$home/tag/v99.0.0" in asked)
        val times = asked.size
        assertEquals("99.0.0", updater.check()?.version)
        assertEquals(times, asked.size)
    }
}
