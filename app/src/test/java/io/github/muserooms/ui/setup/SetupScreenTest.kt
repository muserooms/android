package io.github.muserooms.ui.setup

import android.graphics.Bitmap
import android.view.View
import io.github.muserooms.FakeControls
import io.github.muserooms.R
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import io.github.muserooms.ui.room.StillPicture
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
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SetupScreenTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val app = FakeControls(MuseRoomsUiState(bleName = "MuseGadget"))
    private val host = object : SetupHost {
        override var pinIsSet = false
        override fun touched() = Unit
        override fun enterToken() { app.asked += "enter the token" }
        override fun setNewPin(onSet: () -> Unit) { pinIsSet = true; onSet() }
    }
    private val setup = SetupScreen(screen.activity, screen.geo, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888), StillPicture(scope) {}, host, app.state, app)
        .also { it.view.visibility = View.VISIBLE; screen.show(it.view) }

    @After
    fun done() = scope.cancel()

    private fun shows(state: MuseRoomsUiState) { app.state.value = state; setup.render(state); screen.settle() }

    @Test
    fun `a new device begins with the token, and cannot leave the setup`() {
        shows(app.state.value)
        setup.view.looksLike("setup-token")
        assertTrue(runCatching { screen.tap("待機へ戻る") }.isFailure)
        screen.tap("画面で入力")
        assertEquals(listOf("enter the token"), app.asked)
    }

    @Test
    fun `pairing starts and stops on the owner's press`() {
        val ready = app.state.value.copy(hasSdkToken = true)
        shows(ready)
        setup.view.looksLike("setup-pairing")
        screen.tap("開始")
        shows(ready.copy(pairingWindowOpen = true, pairingRemainingSec = 65))
        assertTrue(screen.texts().toString(), screen.texts().any { "1:05" in it })
        screen.tap("停止")
        assertEquals(listOf("pair", "stop pairing"), app.asked)
    }

    @Test
    fun `the passcode can wait`() {
        shows(app.state.value.copy(hasSdkToken = true, isPaired = true, setupOverrideStep = 3))
        screen.tap("あとで")
        assertEquals(listOf("setup 4"), app.asked)
        assertFalse(host.pinIsSet)
    }

    @Test
    fun `a passcode is set here, and can be changed before going on`() {
        val step = app.state.value.copy(hasSdkToken = true, isPaired = true, setupOverrideStep = 3)
        shows(step)
        screen.tap("パスコードを設定")
        assertEquals(listOf("setup 4"), app.asked)
        shows(step)
        assertTrue(screen.texts().toString(), "変更" in screen.texts())
        screen.tap("変更")
        screen.tap(screen.activity.getString(R.string.setup_next))
        assertEquals(listOf("setup 4", "setup 4"), app.asked)
    }

    @Test
    fun `back from the pairing goes to the token, and stops it`() {
        shows(app.state.value.copy(hasSdkToken = true))
        screen.tap("戻る")
        assertEquals(listOf("stop pairing", "setup 1"), app.asked)
    }

    @Test
    fun `the last screen names Muse and goes to the room`() {
        shows(app.state.value.copy(hasSdkToken = true, isPaired = true, setupOverrideStep = 4))
        setup.view.looksLike("setup-done")
        screen.tap("はじめる")
        assertEquals(listOf("setup null"), app.asked)
    }

    @Test
    fun `in no language is a text cut off`() {
        val start = MuseRoomsUiState(bleName = "MuseGadget")
        val ready = start.copy(hasSdkToken = true, isPaired = true)
        val steps = listOf(start, start.copy(hasSdkToken = true), start.copy(hasSdkToken = true, needsPairingRepair = true),
            ready.copy(setupOverrideStep = 3), ready.copy(setupOverrideStep = 4))
        for (language in listOf("ja-rJP", "en-rUS", "zh-rCN", "zh-rTW")) {
            RuntimeEnvironment.setQualifiers("+$language")
            val there = OnScreen()
            val setup = SetupScreen(there.activity, there.geo, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888), StillPicture(scope) {}, host, app.state, app)
            setup.view.visibility = View.VISIBLE
            there.show(setup.view)
            for (step in steps) {
                setup.render(step)
                there.settle()
                assertEquals(language, emptyList<String>(), there.cutOff())
            }
        }
    }
}
