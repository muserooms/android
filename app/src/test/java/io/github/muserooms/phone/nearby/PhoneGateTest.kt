package io.github.muserooms.phone.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGateTest {
    private val phone = "AA:BB:CC:DD:EE:01"

    @Test fun noPhoneChosenNeverBlocks() {
        val gate = PhoneGate()
        assertFalse(gate.blocksTalk)
        assertFalse(gate.onConnection(phone, false))
        assertFalse(gate.onBluetoothOff())
        assertFalse(gate.blocksTalk)
    }

    @Test fun blocksUntilTheChosenPhoneConnects() {
        val gate = PhoneGate()
        gate.choose(phone, connectedNow = false)
        assertTrue(gate.blocksTalk)
        assertFalse(gate.onConnection("AA:BB:CC:DD:EE:99", true))
        assertTrue(gate.blocksTalk)
        assertFalse(gate.onConnection(phone.lowercase(), true))
        assertFalse(gate.blocksTalk)
    }

    @Test fun losingThePhoneEndsTalkOnce() {
        val gate = PhoneGate()
        gate.choose(phone, connectedNow = true)
        assertFalse(gate.blocksTalk)
        assertTrue(gate.onConnection(phone, false))
        assertFalse(gate.onConnection(phone, false))
        assertTrue(gate.blocksTalk)
    }

    @Test fun bluetoothOffCountsAsAway() {
        val gate = PhoneGate()
        gate.choose(phone, connectedNow = true)
        assertTrue(gate.onBluetoothOff())
        assertTrue(gate.blocksTalk)
        assertFalse(gate.onBluetoothOff())
    }

    @Test fun theSwitchOffKeepsTheDeviceButNeverBlocks() {
        val gate = PhoneGate()
        gate.choose(phone, connectedNow = true)
        gate.enabled = false
        assertFalse(gate.onConnection(phone, false)) // no call to end
        assertFalse(gate.blocksTalk)
        assertFalse(gate.onBluetoothOff())
        assertEquals(phone, gate.address)
        gate.enabled = true
        assertTrue(gate.blocksTalk) // still away, and now it counts
    }

    @Test fun clearingTheChoiceAllowsTalk() {
        val gate = PhoneGate()
        gate.choose(phone, connectedNow = false)
        gate.choose(null, connectedNow = false)
        assertFalse(gate.blocksTalk)
    }
}
