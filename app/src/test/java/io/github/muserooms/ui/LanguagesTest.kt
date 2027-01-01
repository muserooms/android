package io.github.muserooms.ui

import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.FakeControls
import io.github.muserooms.FakePrefs
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.command.noSensors
import io.github.muserooms.command.noWidgets
import io.github.muserooms.music.FakePlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.room.RoomControls
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.ui.browser.PageDialogs
import io.github.muserooms.ui.browser.PageQuestion
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.settings.AppBadges
import io.github.muserooms.ui.settings.OwnerGate
import io.github.muserooms.ui.settings.OwnerQuestions
import io.github.muserooms.ui.settings.PinPad
import io.github.muserooms.ui.settings.RestTime
import io.github.muserooms.ui.settings.SettingsHost
import io.github.muserooms.ui.settings.SettingsPickers
import io.github.muserooms.ui.settings.SettingsScreen
import io.github.muserooms.ui.settings.TokenDialog
import io.github.muserooms.update.noUpdates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The settings and the longest cards in the other languages: their words are longer or shorter, and must fit all the same. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class LanguagesTest(private val language: String, qualifier: String) {
    init { RuntimeEnvironment.setQualifiers("+$qualifier") }

    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val app = FakeControls(homeState.copy(phoneName = "iPhone", bleName = "MuseGadget",
        linkStatusText = screen.activity.getString(R.string.status_connected, "Muse")))
    private val cards = MuseCards(screen.activity, screen.geo.scale) {}
    private val pin = OwnerPin.of(screen.activity)
    private val pad = PinPad(screen.activity, screen.root, screen.geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
    private val gate = OwnerGate(screen.activity, pin, pad, { app.state.value }) {}

    @After
    fun done() = scope.cancel()

    private fun View.fits(name: String) {
        assertEquals("$language $name", emptyList<String>(), screen.cutOff())
        looksLike("$language/$name")
    }

    @Test
    fun settings() {
        val host = object : SettingsHost {
            override fun touched() = Unit
            override fun close() = Unit
            override fun message(text: String) = Unit
            override fun askRecordCalls() = Unit
        }
        val badges = object : AppBadges {
            override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = FrameLayout(screen.activity)
            override fun fill(badge: FrameLayout, icon: Bitmap) = Unit
        }
        val controls = ScreenControls(app.state, app, app, app, app, ChatPictures(), CallVolume({ null }), PhoneNotices({ null }) { null }, FakePlayer(phone = false), noWidgets(), NoticeControls(), noSensors(), QuickActions(), noUpdates(), SpaceControls(), RoomControls(), MuseReadGate(), OwnerAsk()) {}
        val settings = SettingsScreen(screen.activity, screen.geo, scope, host, controls, cards, SettingsPickers(screen.activity, scope, controls, cards),
            TokenDialog(screen.activity, app, cards), gate, pin, RestTime(FakePrefs()), badges)
        val view = settings.build().also { it.visibility = View.VISIBLE; screen.show(it) }
        settings.render(app.state.value); screen.settle()
        view.fits("settings-talk")
        for ((section, name) in listOf(R.string.settings_section_screen to "screen", R.string.settings_section_phone to "phone", R.string.settings_section_muse to "muse")) {
            screen.tap(screen.activity.getString(section))
            view.fits("settings-$name")
        }
    }

    @Test
    fun questions() {
        val questions = OwnerQuestions(screen.activity, cards, gate, pad, scope, app.state, noWidgets(), app.callOut, OwnerAsk(), { false }) {}
        questions.askMuseReads(MuseReadGate.Question(MuseReads.CONTACTS, "Hanako")); screen.settle()
        screen.dialog!!.fits("ask-contacts")
        questions.askMuseReads(null)
        val leave = PageDialogs(screen.activity, cards).ask(PageQuestion(PageQuestion.Kind.LEAVE, "example.com", "") {}); screen.settle()
        screen.dialog!!.fits("page-leave")
        leave()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages() = listOf(arrayOf("en", "en-rUS"), arrayOf("zh-CN", "zh-rCN"), arrayOf("zh-TW", "zh-rTW"))
    }
}
