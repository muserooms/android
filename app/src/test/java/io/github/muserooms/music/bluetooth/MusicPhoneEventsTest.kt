package io.github.muserooms.music.bluetooth

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.os.Looper
import io.github.muserooms.music.FakeSteps
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The phone's coming and going, as Android's Bluetooth tells of it. */
@RunWith(RobolectricTestRunner::class)
class MusicPhoneEventsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val told = mutableListOf<String>()

    init {
        MusicPhone(FakeSteps(), object : MusicPhone.Room {
            override fun ready() { told += "ready" }
            override fun changed() { told += "changed" }
            override fun phone(connected: Boolean) { told += "phone $connected" }
            override fun bluetoothOn() { told += "on" }
        }).registerReceiver(app)
    }

    private fun says(action: String, extra: String, state: Int): List<String> {
        told.clear()
        app.sendBroadcast(Intent(action).putExtra(extra, state))
        shadowOf(Looper.getMainLooper()).idle()
        return told.toList()
    }

    @Test
    fun `its sound and its remote control both count, and only once they are connected`() {
        for (what in listOf("a2dp-sink", "avrcp-controller")) {
            fun state(now: Int) = says("android.bluetooth.$what.profile.action.CONNECTION_STATE_CHANGED", BluetoothProfile.EXTRA_STATE, now)
            assertEquals(listOf("phone true", "changed"), state(BluetoothProfile.STATE_CONNECTED))
            assertEquals(listOf("phone false", "changed"), state(BluetoothProfile.STATE_CONNECTING))
            assertEquals(listOf("phone false", "changed"), state(BluetoothProfile.STATE_DISCONNECTED))
        }
    }

    @Test
    fun `Bluetooth switched on is told, on its way there or off it is not`() {
        fun state(now: Int) = says(BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothAdapter.EXTRA_STATE, now)
        assertEquals(emptyList<String>(), state(BluetoothAdapter.STATE_TURNING_ON))
        assertEquals(listOf("on"), state(BluetoothAdapter.STATE_ON))
        assertEquals(emptyList<String>(), state(BluetoothAdapter.STATE_OFF))
    }
}
