package io.github.muserooms.phone.nearby

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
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

    private companion object { const val PHONE = "AA:BB:CC:DD:EE:01" }
}
