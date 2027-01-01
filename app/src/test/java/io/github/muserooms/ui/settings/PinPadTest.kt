package io.github.muserooms.ui.settings

import android.graphics.Bitmap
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

/** The PIN pad with the gate behind it, as the finger meets them. */
@RunWith(RobolectricTestRunner::class)
class PinPadTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val pin = OwnerPin.of(screen.activity)
    private val pad = PinPad(screen.activity, screen.root, screen.geo, scope, { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) }, {}, {})
    private var state = homeState
    private var set = 0
    private val gate = OwnerGate(screen.activity, pin, pad, { state }) { set++ }
    private var ran = 0
    private var cancelled = 0

    @After
    fun done() = scope.cancel()

    private fun type(digits: String) = digits.forEach { screen.tap(it.toString()) }
    private fun ask() = gate.withOwner(onCancel = { cancelled++ }) { ran++ }.also { screen.settle() }

    @Test
    fun `only the right PIN lets through`() {
        pin.set("1234")
        assertFalse(ask())
        assertTrue(pad.isOpen)
        screen.root.looksLike("pin-pad")
        type("9999"); screen.tap("OK")
        assertEquals(0, ran)
        assertTrue("wrong: it stays", pad.isOpen)
        type("1234"); screen.tap("OK")
        assertEquals(1, ran)
        assertFalse(pad.isOpen)
        assertEquals("entered, not cancelled", 0, cancelled)
    }

    @Test
    fun `closing the pad is no yes`() {
        pin.set("1234")
        ask()
        screen.tap("キャンセル")
        assertFalse(pad.isOpen)
        assertEquals(0, ran)
        assertEquals(1, cancelled)
    }

    @Test
    fun `without a PIN, or with the phone here, nobody is asked`() {
        assertTrue(ask())
        pin.set("1234")
        state = homeState.copy(phoneName = "iPhone", phoneConnected = true)
        assertTrue(ask())
        assertFalse(pad.isOpen)
        assertEquals(2, ran)
    }

    /** The setup can come up again by itself, with anyone at the screen. */
    @Test
    fun `a PIN is replaced only by who knows it`() {
        pin.set("1234")
        gate.setNewPin(); screen.settle()
        repeat(2) { type("5678"); screen.tap("OK") }
        assertEquals(OwnerPin.Result.Ok, pin.check("1234"))
        type("1234"); screen.tap("OK")
        repeat(2) { type("5678"); screen.tap("OK") }
        assertEquals(OwnerPin.Result.Ok, pin.check("5678"))
        assertFalse(pad.isOpen)
    }

    @Test
    fun `a new PIN is typed twice alike`() {
        gate.setNewPin()
        screen.settle()
        type("1234"); screen.tap("OK")
        type("1235"); screen.tap("OK")
        assertFalse("not alike", pin.isSet)
        type("1234"); screen.tap("OK")
        assertTrue(pin.isSet)
        assertEquals(1, set)
        assertEquals(OwnerPin.Result.Ok, pin.check("1234"))
    }
}
