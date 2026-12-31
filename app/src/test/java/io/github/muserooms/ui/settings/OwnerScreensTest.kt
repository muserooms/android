package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.view.View
import io.github.muserooms.FakeControls
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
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

/** The settings and the passcode pad together, as the owner opens and leaves them. */
@RunWith(RobolectricTestRunner::class)
class OwnerScreensTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val controls = FakeControls(homeState)
    private val pin = OwnerPin.of(screen.activity)
    private val told = mutableListOf<String>()
    private val host = object : OwnerHost {
        override fun touched() = Unit
        override fun wake() { told += "wake" }
        override fun closePage() { told += "close page" }
        override fun message(text: String) { told += text }
        override fun changed() { told += "changed" }
    }
    private val owners = OwnerScreens(screen.activity, screen.root, screen.geo, scope, controls.all, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, host)

    init {
        screen.show(owners.overlay)
        owners.overlay.visibility = View.GONE
    }

    @After
    fun done() {
        owners.release()
        scope.cancel()
    }

    private fun enter(digits: String) { digits.forEach { screen.tap(it.toString()) }; screen.tap("OK") }

    @Test
    fun `without a PIN the settings open at once, and the room is told`() {
        owners.openSettings()
        assertTrue(owners.settingsOpen)
        assertTrue(owners.cover)
        assertEquals(listOf("changed"), told)
    }

    @Test
    fun `with a PIN they open once it is entered`() {
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        assertTrue(owners.pinOpen)
        assertFalse(owners.settingsOpen)
        enter("1234")
        assertFalse(owners.pinOpen)
        assertTrue(owners.settingsOpen)
    }

    @Test
    fun `leaving the settings locks them again`() {
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        enter("1234")
        assertTrue(owners.gate.unlocked)
        owners.closeSettings()
        assertFalse(owners.gate.unlocked)
        owners.openSettings()
        screen.settle()
        assertTrue("asked anew", owners.pinOpen)
    }

    /** They also go when a conversation begins or the pairing is lost. */
    @Test
    fun `settings hidden by the screen are locked with the next render`() {
        owners.openSettings()
        owners.hideSettings()
        owners.render(controls.state.value)
        assertFalse(owners.gate.unlocked)
    }

    @Test
    fun `an incoming call clears everything off its card`() {
        owners.openSettings()
        owners.closeAll()
        assertFalse(owners.cover)
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        owners.closeAll()
        screen.settle()
        assertFalse(owners.cover)
    }

    @Test
    fun `a conversation takes the PIN pad away, and the settings stay shut`() {
        pin.set("1234")
        owners.openSettings()
        screen.settle()
        owners.conversationBegins()
        screen.settle()
        assertFalse(owners.pinOpen)
        assertFalse(owners.settingsOpen)
    }
}
