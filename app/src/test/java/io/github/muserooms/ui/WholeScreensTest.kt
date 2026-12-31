package io.github.muserooms.ui

import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.MuseRoomsUiState
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** The whole screen in its states, with the samples of the documents' pictures: that nothing lies over another. The room is a plain one here. */
@RunWith(WholeApp::class)
class WholeScreensTest {
    init { placeForTheApp() }

    private val running = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val screen = OnScreen.of(running.get())

    @After
    fun close() {
        MuseRoomsRuntime.attachStoreForTest(null, null, MuseRoomsUiState())
        show("reset")
        running.pause().stop().destroy()
    }

    private fun show(vararg modes: String) { for (mode in modes) { MuseRoomsRuntime.applyUiPreview(mode); screen.pass(1_500) } }
    private fun closed(vararg buttons: String) { for (b in buttons) if (b in screen.texts()) screen.tap(b) }

    /** The home screen of a set up Echo Show, at a time of the samples. */
    private fun home() { show("standby"); closed("あとで"); show("clock"); closed("はじめる"); screen.pass(1_500) }

    /** Each of [modes] by itself, from the home screen. */
    private fun each(vararg modes: String) { for (mode in modes) { show("reset"); home(); show(mode); screen.root.looksLike("whole-$mode") } }

    @Test
    fun `the home screen`() { home(); screen.root.looksLike("whole-home"); each("offline", "suspended") }

    /** Not while Muse thinks: its dots and its light never stand still. */
    @Test
    fun `a conversation`() = each("connecting", "conversation", "side_chat", "countdown")

    @Test
    fun `calls`() = each("phone_ringing", "phone_calling", "phone_talking", "muse_calling", "muse_unclear")

    @Test
    fun `the settings`() { home(); screen.tap("設定"); screen.pass(1_000); screen.root.looksLike("whole-settings") }
}
