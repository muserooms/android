package io.github.muserooms.phone.nearby

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.os.Looper
import io.github.muserooms.phone.FakeBluetooth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBluetoothAdapter

/** Which connections count for "talk only while my phone is connected". */
@RunWith(RobolectricTestRunner::class)
class PhoneWatcherTest {
    private val bluetooth = FakeBluetooth()
    private val music = bluetooth.profile(FakeBluetooth.MUSIC, FakeBluetooth.Profile())
    private val remote = bluetooth.profile(FakeBluetooth.REMOTE, FakeBluetooth.Profile())
    private val calls = bluetooth.profile(FakeBluetooth.CALLS, FakeBluetooth.Profile())
    private val events = mutableListOf<Pair<String?, Boolean>>()
    private val watcher = PhoneWatcher(bluetooth.app) { address, on -> events += address to on }
    private val phone = bluetooth.device(PHONE, "Test phone")

    private fun start() { watcher.start(); settle() }
    private fun settle() = shadowOf(Looper.getMainLooper()).idle()
    private fun tell(action: String, fill: Intent.() -> Unit) { bluetooth.app.sendBroadcast(Intent(action).apply(fill)); settle() }
    private fun changed(profile: String, on: Boolean) = tell("android.bluetooth.$profile.profile.action.CONNECTION_STATE_CHANGED") {
        putExtra(BluetoothDevice.EXTRA_DEVICE, phone)
        putExtra(BluetoothProfile.EXTRA_STATE, if (on) BluetoothProfile.STATE_CONNECTED else BluetoothProfile.STATE_DISCONNECTED)
    }

    @Test
    fun `a phone that is there already is told at the start`() {
        music.up += phone
        start()
        assertTrue(events.toString(), PHONE to true in events)
        assertTrue(watcher.isConnected(PHONE.lowercase()))
    }

    @Test
    fun `each profile counts, and the phone is there until the last one goes`() {
        start()
        changed("a2dp-sink", true)
        changed("avrcp-controller", true)
        changed("a2dp-sink", false)
        assertEquals(PHONE to true, events.last())
        changed("avrcp-controller", false)
        assertEquals(PHONE to false, events.last())
        changed("headsetclient", true)
        assertEquals(PHONE to true, events.last())
    }

    /** It comes up before any authentication: a device with a copied address could raise it. */
    @Test
    fun `a bare link counts for nothing`() {
        start()
        tell(BluetoothDevice.ACTION_ACL_CONNECTED) { putExtra(BluetoothDevice.EXTRA_DEVICE, phone) }
        assertTrue(events.isEmpty())
        assertFalse(watcher.isConnected(PHONE))
    }

    @Test
    fun `when one link drops, the profiles say what is still up`() {
        start()
        changed("a2dp-sink", true)
        music.up += phone
        fun drop() = tell(BluetoothDevice.ACTION_ACL_DISCONNECTED) { putExtra(BluetoothDevice.EXTRA_DEVICE, phone) }
        drop()
        assertEquals(PHONE to true, events.last())
        music.up.clear()
        drop()
        assertEquals(PHONE to false, events.last())
    }

    @Test
    fun `with Bluetooth off nothing is connected`() {
        start()
        changed("a2dp-sink", true)
        tell(BluetoothAdapter.ACTION_STATE_CHANGED) { putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF) }
        assertEquals(null to false, events.last())
    }

    @Test
    fun `reaching out asks for music and calls, never for the remote alone`() {
        start()
        assertTrue(watcher.connect(PHONE))
        assertEquals(listOf(phone), music.reachedFor)
        assertEquals(listOf(phone), calls.reachedFor)
        assertTrue(remote.reachedFor.isEmpty())
    }

    @Test
    fun `the owner picks from the paired ones, by name`() {
        val other = bluetooth.device("AA:BB:CC:DD:EE:02", "another phone")
        shadowOf(bluetooth.adapter).setBondedDevices(setOf(phone, other))
        assertEquals(listOf("another phone", "Test phone"), watcher.bonded().map { it.name })
    }

    /** The Bluetooth app crashed: no broadcast says that the phone went, and talk must not stay open for it. */
    @Test
    @Config(shadows = [StoppingBluetooth::class])
    fun `when Android's Bluetooth stops the phone is gone`() {
        start()
        changed("a2dp-sink", true)
        changed("avrcp-controller", true)
        music.up += phone
        assertTrue(watcher.isConnected(PHONE))
        val stopping = Shadow.extract<StoppingBluetooth>(bluetooth.adapter)
        stopping.stop()
        assertEquals(null to false, events.last())
        assertFalse(watcher.isConnected(PHONE))
        assertFalse("nothing to reach out with", watcher.connect(PHONE))
        val told = events.size
        stopping.stop()
        assertEquals("told once", told, events.size)
    }

    /** An app without the rights of the system: it asks once and leaves it to the phone. */
    @Test
    fun `where Android refuses to reach out it is not asked again`() {
        var asked = 0
        @Suppress("unused")
        class Refusing : BluetoothProfile {
            override fun getConnectedDevices() = emptyList<BluetoothDevice>()
            override fun getDevicesMatchingConnectionStates(states: IntArray?) = emptyList<BluetoothDevice>()
            override fun getConnectionState(device: BluetoothDevice?) = BluetoothProfile.STATE_DISCONNECTED
            fun connect(device: BluetoothDevice): Boolean { asked++; throw SecurityException("for the system only: $device") }
        }
        bluetooth.profile(FakeBluetooth.MUSIC, Refusing())
        start()
        repeat(3) { assertFalse(watcher.connect(PHONE)) }
        assertEquals(1, asked)
    }

    @Test
    fun `with Bluetooth off nothing is reached for`() {
        start()
        music.up += phone
        shadowOf(bluetooth.adapter).setEnabled(false)
        assertFalse(watcher.connect(PHONE))
        assertTrue(music.reachedFor.isEmpty())
        assertFalse(watcher.isConnected(PHONE))
        shadowOf(bluetooth.adapter).setEnabled(true)
        assertTrue(watcher.connect(PHONE))
    }

    /** Remembers who waits for the profiles, as Android does, and tells them when its Bluetooth app is gone. */
    @Implements(BluetoothAdapter::class)
    class StoppingBluetooth : ShadowBluetoothAdapter() {
        private val waiting = mutableListOf<Pair<Int, BluetoothProfile.ServiceListener>>()

        @Implementation
        public override fun getProfileProxy(context: Context, listener: BluetoothProfile.ServiceListener, profile: Int): Boolean =
            super.getProfileProxy(context, listener, profile).also { if (it) waiting += profile to listener }

        fun stop() = waiting.forEach { (profile, listener) -> listener.onServiceDisconnected(profile) }
    }

    private companion object { const val PHONE = "AA:BB:CC:DD:EE:01" }
}
