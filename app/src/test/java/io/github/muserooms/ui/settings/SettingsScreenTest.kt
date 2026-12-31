package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.FakeControls
import io.github.muserooms.FakePrefs
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val app = FakeControls(homeState.copy(phoneName = "iPhone", bleName = "MuseGadget"))
    private val pin = OwnerPin.of(screen.activity)
    private var closed = 0
    private val host = object : SettingsHost {
        override fun touched() = Unit
        override fun close() { closed++ }
        override fun message(text: String) = Unit
        override fun askRecordCalls() { app.asked += "ask to record" }
    }
    private val badges = object : AppBadges {
        override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = FrameLayout(screen.activity)
        override fun fill(badge: FrameLayout, icon: Bitmap) = Unit
    }
    private val settings: SettingsScreen = with(screen) {
        val cards = MuseCards(activity, geo.scale) {}
        val pad = PinPad(activity, root, geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
        SettingsScreen(activity, geo, scope, host, app.all, cards, SettingsPickers(activity, scope, app.all), TokenDialog(activity, app),
            OwnerGate(activity, pin, pad, { app.state.value }) {}, pin, RestTime(FakePrefs()), badges)
    }
    private val view = settings.build().also { it.visibility = View.VISIBLE; screen.show(it); render() }

    private fun render() { settings.render(app.state.value); screen.settle() }

    @After
    fun done() = scope.cancel()

    @Test
    fun `it opens at the talk settings, and a choice goes to the app`() {
        view.looksLike("settings-talk")
        screen.tap("映像")
        screen.tap("短め")
        screen.tap("高")
        assertEquals(listOf("video", "silence 0", "sensitivity HIGH"), app.asked)
        render()
        screen.tap("映像")
        assertEquals("on already: nothing changes", 3, app.asked.size)
    }

    @Test
    fun `a PIN can be taken off only when there is one`() {
        screen.tap("システム")
        assertFalse(screen.texts().toString(), "解除" in screen.texts())
        pin.set("1234")
        render()
        screen.tap("解除")
        assertFalse(pin.isSet)
        assertFalse("解除" in screen.texts())
    }

    @Test
    fun `the phone's row tells whether it is here`() {
        screen.tap("スマホ連携")
        val away = screen.texts()
        app.state.value = app.state.value.copy(phoneConnected = true)
        render()
        val here = screen.texts()
        assertTrue(away.toString(), away.any { "iPhone" in it } && away != here)
        view.looksLike("settings-phone")
    }

    @Test
    fun `closing goes back to the room`() {
        screen.tap("閉じる")
        assertEquals(1, closed)
    }
}
