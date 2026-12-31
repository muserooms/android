package io.github.muserooms.music.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import io.github.muserooms.phone.FakeBluetooth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The phone's music connection on Android's profile, whose connect and disconnect are found by name. */
@RunWith(RobolectricTestRunner::class)
class BluetoothSinkTest {
    @Suppress("unused")
    private class Profile : FakeBluetooth.Profile() {
        val left = mutableListOf<BluetoothDevice>()
        fun disconnect(device: BluetoothDevice): Boolean { up -= device; return left.add(device) }
    }
    private val phone = FakeBluetooth().device(ADDRESS)
    private val profile = Profile()
    private val sink = BluetoothSink(profile)

    @Test
    fun `it closes and opens the music of the phone that is connected`() {
        assertNull(sink.phone())
        profile.up += phone
        assertEquals(ADDRESS, sink.phone())
        assertEquals(BluetoothProfile.STATE_CONNECTED, sink.state(ADDRESS))
        sink.disconnect(ADDRESS)
        assertEquals(BluetoothProfile.STATE_DISCONNECTED, sink.state(ADDRESS))
        sink.connect(ADDRESS)
        assertEquals(listOf(phone) to listOf(phone), profile.left to profile.reachedFor)
    }

    /** Another Android may not have them, or not let an app use them: the music stays as it is. */
    @Test
    fun `what Android does not let it do is left`() {
        val none = BluetoothSink(object : BluetoothProfile {
            override fun getConnectedDevices(): List<BluetoothDevice> = throw SecurityException("not allowed")
            override fun getDevicesMatchingConnectionStates(states: IntArray?): List<BluetoothDevice> = emptyList()
            override fun getConnectionState(device: BluetoothDevice?): Int = throw SecurityException("not allowed")
        })
        none.connect(ADDRESS)
        none.disconnect(ADDRESS)
        assertNull(none.phone())
        assertNull(none.state(ADDRESS))
        assertNull("no address", sink.state("nonsense"))
    }

    private companion object { const val ADDRESS = "00:00:00:00:00:01" }
}
