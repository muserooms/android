package io.github.muserooms.music.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import io.github.muserooms.music.FakeSteps
import org.junit.Assert.assertEquals
import org.junit.Test

/** Whether a phone counts as connected for its music. */
class MusicPhoneTest {
    private class Sink(private val devices: () -> List<BluetoothDevice>) : BluetoothProfile {
        override fun getConnectedDevices() = devices()
        override fun getDevicesMatchingConnectionStates(states: IntArray?) = emptyList<BluetoothDevice>()
        override fun getConnectionState(device: BluetoothDevice?) = BluetoothProfile.STATE_DISCONNECTED
    }

    private val steps = FakeSteps()
    private val told = mutableListOf<String>()
    private val phone: MusicPhone = MusicPhone(steps, object : MusicPhone.Room {
        override fun ready() { told += "ready" }
        override fun changed() { told += "changed" }
        override fun phone(connected: Boolean) { told += "phone $connected" }
        override fun bluetoothOn() { told += "on" }
    })

    private fun counts(vararg playback: String) = playback.filter { phone.connected(it).connected }

    @Test fun beforeBluetoothAnswersMusicThatGoesOnMeansAPhone() =
        assertEquals(listOf("playing", "paused", "buffering"), counts("playing", "paused", "buffering", "stopped", "error", "unknown"))

    @Test fun thenOnlyAConnectedOneCounts() {
        phone.listener.onServiceConnected(11, Sink { emptyList() })
        steps.pass()
        assertEquals(listOf("ready", "changed"), told)
        assertEquals(emptyList<String>(), counts("playing", "paused"))
        phone.listener.onServiceDisconnected(11)
        steps.pass()
        assertEquals(listOf("playing"), counts("playing"))
    }

    @Test fun whenBluetoothCannotTellTheMusicDoes() {
        phone.listener.onServiceConnected(11, Sink { throw SecurityException() })
        steps.pass()
        assertEquals(listOf("playing", "paused", "buffering"), counts("playing", "paused", "buffering", "stopped"))
    }
}
