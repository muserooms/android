package io.github.muserooms.update

import io.github.muserooms.BuildConfig
import io.github.muserooms.FakeContext
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.kiosk.AppInstaller
import android.content.Context
import android.content.IntentSender
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** An update from the first look to the installer: what stops it, and that nothing of it stays behind. */
class AppUpdateTest {
    @get:Rule val temp = TemporaryFolder()
    private val app by lazy { FakeContext(temp.root) }
    private val apk = ByteArray(10_000) { it.toByte() }
    private val installed = mutableListOf<ByteArray>()
    private var allowed = true
    private var wrong: String? = null
    private var latest = "99.0.0"
    private var reachable = true
    private val network = HttpsFiles.connect
    private val installer = AppUpdater.installer
    private val lastAnswer = AppUpdater::class.java.getDeclaredField("lastAnswer").apply { isAccessible = true }

    private inner class Installer : AppInstaller {
        override val allowed get() = this@AppUpdateTest.allowed
        override fun problem(apk: File) = wrong
        override suspend fun install(apk: File, busy: () -> Boolean, answer: (sessionId: Int) -> IntentSender) { installed += apk.readBytes() }
    }

    private class Answer(url: URL, private val status: Int, private val body: ByteArray, private val to: String? = null) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getHeaderField(name: String?) = to.takeIf { name == "Location" }
        override fun getContentLengthLong() = body.size.toLong()
        override fun getInputStream() = body.inputStream()
    }

    private fun answer(url: URL): HttpURLConnection {
        if (!reachable) throw IOException("no network")
        val home = "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases"
        return when (url.toString()) {
            "$home/latest" -> Answer(url, 302, ByteArray(0), "$home/tag/v$latest")
            "$home/download/v$latest/SHA256SUMS" ->
                Answer(url, 200, (MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) } + "  app.apk\n").toByteArray())
            "$home/download/v$latest/app.apk" -> Answer(url, 200, apk)
            else -> Answer(url, 404, ByteArray(0))
        }
    }

    @Before fun start() {
        AppUpdater.load(app)
        AppUpdater.installer = { _: Context -> Installer() }
        HttpsFiles.connect = ::answer
        lastAnswer.set(null, null)
    }

    @After fun stop() {
        AppUpdater.installer = installer
        HttpsFiles.connect = network
        lastAnswer.set(null, null)
        AppUpdater.load(FakeContext(temp.newFolder()))
    }

    private fun update() = runBlocking { AppUpdater.update { false } }
    private fun nothingIsLeft() = assertFalse(File(temp.root, "cache/update/update.apk").exists())

    @Test fun aNewerReleaseIsInstalled() {
        assertEquals("installing 99.0.0", update())
        assertArrayEquals(apk, installed.single())
        assertFalse(AppUpdater.working.value)
        nothingIsLeft()
    }

    @Test fun theInstalledVersionIsNotInstalledAgain() {
        latest = BuildConfig.VERSION_NAME
        assertEquals("up to date (${BuildConfig.VERSION_NAME})", update())
        assertTrue(installed.isEmpty())
    }

    @Test fun anApkThatIsNotThisAppIsNotInstalled() {
        wrong = "signed with another certificate"
        assertEquals("99.0.0: signed with another certificate", update())
        assertTrue(installed.isEmpty())
        nothingIsLeft()
    }

    /** Android would ask, and nobody may be there to answer. */
    @Test fun withoutBeingAllowedNothingIsEvenLookedFor() {
        allowed = false
        reachable = false
        assertTrue(update().startsWith("skipped"))
    }

    @Test fun theOwnerWhoAskedIsToldWhenItDidNotWork() = runBlocking {
        reachable = false
        val told = async { withTimeout(5_000) { AppUpdater.notInstalled.first() } }
        while (told.isActive && !told.isCompleted) {
            lastAnswer.set(null, null)
            AppUpdater.updateAsked { false }
            kotlinx.coroutines.delay(5)
        }
        told.await()
        assertFalse(AppUpdater.working.value)
    }
}
