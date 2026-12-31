package io.github.muserooms.phone

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Bluetooth as an app sees it, with the profiles [profile] puts there. */
internal class FakeBluetooth {
    val app: Application = RuntimeEnvironment.getApplication()
    val adapter: BluetoothAdapter = BluetoothAdapter.getDefaultAdapter().also { shadowOf(it).setEnabled(true) }

    fun device(address: String, name: String = ""): BluetoothDevice =
        adapter.getRemoteDevice(address).also { if (name.isNotEmpty()) shadowOf(it).setName(name) }

    fun <T : BluetoothProfile> profile(number: Int, proxy: T): T = proxy.also { shadowOf(adapter).setProfileProxy(number, it) }

    /** A profile and the devices connected with it. The app finds connect() by its name, as in Android. */
    @Suppress("unused")
    open class Profile : BluetoothProfile {
        val up = mutableListOf<BluetoothDevice>()
        val reachedFor = mutableListOf<BluetoothDevice>()
        override fun getConnectedDevices(): List<BluetoothDevice> = synchronized(up) { up.toList() }
        override fun getDevicesMatchingConnectionStates(states: IntArray?): List<BluetoothDevice> = connectedDevices
        override fun getConnectionState(device: BluetoothDevice?): Int =
            if (device in connectedDevices) BluetoothProfile.STATE_CONNECTED else BluetoothProfile.STATE_DISCONNECTED
        fun connect(device: BluetoothDevice): Boolean = reachedFor.add(device)
    }

    companion object {
        /** Hidden in the public SDK: A2DP_SINK, AVRCP_CONTROLLER and HEADSET_CLIENT. */
        const val MUSIC = 11
        const val REMOTE = 12
        const val CALLS = 16
    }
}
