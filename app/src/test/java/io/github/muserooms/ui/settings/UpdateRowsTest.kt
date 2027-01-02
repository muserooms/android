package io.github.muserooms.ui.settings

import io.github.muserooms.BuildConfig
import io.github.muserooms.FakeControls
import io.github.muserooms.R
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.update.noUpdates
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the settings say about a newer version. This build is a debug one, which never installs by itself. */
@RunWith(RobolectricTestRunner::class)
class UpdateRowsTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val told = mutableListOf<String>()
    private val network = HttpsFiles.connect
    private var latest: String? = null
    private val pane = SettingsPane(screen.activity) {}
    private val cards = MuseCards(screen.activity, screen.geo.scale) {}
    private val updater = noUpdates()
    private val rows = UpdateRows(screen.activity, scope, SettingsPickers(screen.activity, scope, FakeControls(homeState).all, cards),
        WhatsNewCard(screen.activity, cards), updater, { told += "update" }) { told += it }

    /** Sends on to the page [to], or, without one, gives the list of checksums. */
    private class Answer(url: URL, private val to: String?) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = if (to != null) 302 else 200
        override fun getHeaderField(name: String?) = to.takeIf { name == "Location" }
        override fun getInputStream() = ("0".repeat(64) + "  app.apk\n").byteInputStream()
    }

    @Before
    fun start() {
        HttpsFiles.connect = { url ->
            val version = latest ?: throw IOException("no network")
            Answer(url, "https://github.com/${BuildConfig.UPDATE_REPOSITORY}/releases/tag/v$version".takeIf { "$url".endsWith("/latest") })
        }
        pane.section("system", R.drawable.ic_bolt)
        rows.addTo(pane)
        pane.select(0)
        screen.show(pane.scroll)
        rows.render()
    }

    @After
    fun done() {
        HttpsFiles.connect = network
        scope.cancel()
    }

    /** The screen is gone: there is nobody to tell, and nothing to tell it on. */
    @Test
    fun `a check that the screen does not wait for says nothing`() {
        val asked = CountDownLatch(1)
        val answer = CountDownLatch(1)
        HttpsFiles.connect = { asked.countDown(); answer.await(); throw IOException("no network") }
        screen.tap(screen.activity.getString(R.string.settings_action_check))
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        scope.cancel()
        answer.countDown()
        for (i in 1..20) { Thread.sleep(10); screen.settle() }
        assertEquals(emptyList<String>(), told)
    }

    private fun check(): String {
        told.clear()
        screen.tap(screen.activity.getString(R.string.settings_action_check))
        screen.until { told.isNotEmpty() }
        rows.render()
        return told.single()
    }

    @Test
    fun `a newer version is named, and the button to check rests for a minute`() {
        latest = "99.0.0"
        assertTrue("99.0.0" in check())
        assertTrue("${screen.texts()}", screen.texts().any { "99.0.0" in it })
        told.clear()
        screen.tap(screen.activity.getString(R.string.settings_action_check)); screen.pass(1_000)
        assertEquals("pressed too soon", emptyList<String>(), told)
        // This build cannot take a release's place, so there is nothing to press for it either.
        screen.tap(screen.activity.getString(R.string.settings_action_update))
        assertEquals(emptyList<String>(), told)
    }

    @Test
    fun `without a newer version it says so`() {
        latest = BuildConfig.VERSION_NAME
        assertEquals(screen.activity.getString(R.string.settings_update_none), check())
    }

    @Test
    fun `without a network it says that the check did not work`() {
        assertEquals(screen.activity.getString(R.string.settings_update_failed), check())
    }
}
