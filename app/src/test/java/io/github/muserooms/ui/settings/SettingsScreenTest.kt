package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.FakeControls
import io.github.muserooms.FakePrefs
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.command.noSensors
import io.github.muserooms.command.noWidgets
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.room.RoomControls
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import io.github.muserooms.update.noUpdates
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val app = FakeControls(homeState.copy(phoneName = "iPhone", bleName = "MuseGadget"))
    /** The owner's phone, once one is set. */
    private var phoneSet: String? = null
    private var reaches = true
    private val phone = object : PhoneControls by app {
        override val address get() = phoneSet
        override fun canReach() = reaches
    }
    private val controls = ScreenControls(app.state, app, phone, app, app, ChatPictures(), CallVolume({ null }), PhoneNotices({ null }) { null }, FakePlayer(phone = false), noWidgets(), NoticeControls(), noSensors(), QuickActions(), noUpdates(), SpaceControls(), RoomControls(), MuseReadGate(), OwnerAsk()) {}
    private val pin = OwnerPin.of(screen.activity)
    private var closed = 0
    private val rest = RestTime(FakePrefs())
    private val host = object : SettingsHost {
        override fun touched() = Unit
        override fun close() { closed++ }
        override fun message(text: String) { app.asked += text }
        override fun askRecordCalls() { app.asked += "ask to record" }
    }
    private val badges = object : AppBadges {
        override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = FrameLayout(screen.activity)
        override fun fill(badge: FrameLayout, icon: Bitmap) = Unit
    }
    private val settings: SettingsScreen = with(screen) {
        val cards = MuseCards(activity, geo.scale) {}
        val pad = PinPad(activity, root, geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
        SettingsScreen(activity, geo, scope, host, controls, cards, SettingsPickers(activity, scope, controls, cards), TokenDialog(activity, app, cards),
            OwnerGate(activity, pin, pad, { app.state.value }) {}, pin, rest, badges)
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

    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } }).orEmpty()
    private fun switch(id: Int) = all(view).filterIsInstance<CompoundButton>().single { it.contentDescription == screen.activity.getString(id) }
    private fun press(id: Int) { switch(id).performClick(); screen.settle() }

    @Test
    fun `with a phone set its switches go to the app`() {
        screen.tap("スマホ連携")
        phoneSet = "AA:BB:CC:DD:EE:01"
        press(R.string.settings_row_phone_auto); press(R.string.settings_row_phone_required)
        assertEquals(listOf("phone by itself true", "phone required true"), app.asked)
    }

    @Test
    fun `without a phone they stay off and ask for one`() {
        screen.tap("スマホ連携")
        for (id in listOf(R.string.settings_row_phone_auto, R.string.settings_row_phone_required)) {
            press(id)
            assertFalse(switch(id).isChecked)
            assertNotNull("the list of phones shows", screen.dialog)
            ShadowDialog.getLatestDialog().dismiss()
        }
        assertTrue(app.asked.toString(), app.asked.isEmpty())
    }

    @Test
    fun `a device that cannot reach for the phone says so`() {
        screen.tap("スマホ連携")
        phoneSet = "AA:BB:CC:DD:EE:01"; reaches = false
        press(R.string.settings_row_phone_auto)
        assertFalse(switch(R.string.settings_row_phone_auto).isChecked)
        assertEquals(listOf(screen.activity.getString(R.string.settings_phone_auto_unavailable)), app.asked)
    }

    @Test
    fun `pairing anew closes the settings and opens its step`() {
        screen.tap(screen.activity.getString(R.string.settings_section_muse))
        screen.tap(screen.activity.getString(R.string.settings_action_repair))
        assertEquals(1, closed)
        assertEquals(listOf("setup 2"), app.asked)
    }

    /** GitHub is asked once a minute at most. */
    @Test
    fun `a check that fails is told, and can be made again a minute later`() {
        val network = HttpsFiles.connect
        HttpsFiles.connect = { throw IOException("no network") }
        try {
            screen.tap("システム")
            val check = all(view).filterIsInstance<TextView>().single { it.text == screen.activity.getString(R.string.settings_action_check) }
            // Another test may have checked just before.
            screen.pass(61_000); render()
            assertTrue(check.isEnabled)
            check.performClick()
            screen.until { app.asked.isNotEmpty() }
            assertEquals(listOf(screen.activity.getString(R.string.settings_update_failed)), app.asked)
            render()
            assertFalse(check.isEnabled)
            screen.pass(61_000)
            assertTrue("by itself", check.isEnabled)
        } finally { HttpsFiles.connect = network }
    }

    @Test
    fun `when Muse goes to sleep is chosen in minutes`() {
        screen.tap(screen.activity.getString(R.string.settings_section_screen))
        screen.tap(screen.activity.getString(R.string.settings_minutes, 30))
        assertTrue(rest.enabled); assertEquals(30, rest.minutes)
        view.looksLike("settings-screen")
        screen.tap(screen.activity.getString(R.string.settings_auto_sleep_off))
        assertFalse(rest.enabled)
    }

    @Test
    fun `a new token is asked for over the room`() {
        screen.tap(screen.activity.getString(R.string.settings_section_muse))
        view.looksLike("settings-muse")
        val change = screen.activity.getString(R.string.settings_action_change)
        all(view).filterIsInstance<TextView>().single { it.text == change && it.isShown }.performClick()
        screen.settle()
        assertEquals(1, closed)
        assertNotNull(screen.dialog)
    }

    @Test
    fun `closing goes back to the room`() {
        screen.tap("閉じる")
        assertEquals(1, closed)
    }
}
