package io.github.muserooms.phone.nearby

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/** Android's Bluetooth profiles that an iPhone connects to: music (A2DP), its remote control (AVRCP) and phone calls (HFP). */
internal class PhoneProfiles(
    /** Asks Android for a profile; false when it has none. */
    private val request: (BluetoothAdapter, BluetoothProfile.ServiceListener, Int) -> Boolean,
    /** A profile just became ready, with the devices it already has. */
    private val ready: (profile: Int, devices: List<String>) -> Unit,
    /** Android took a profile away. */
    private val gone: (profile: Int) -> Unit,
) {
    /** The profiles asked for. */
    private val asked = ConcurrentHashMap.newKeySet<Int>()
    private val proxies = ConcurrentHashMap<Int, BluetoothProfile>()

    fun askForAll() = ALL.forEach(::ask)

    /**
     * Asks for [profile] once. Android connects it again by itself when Bluetooth restarts. One that is off, as HFP
     * is on LineageOS 18.1, never comes, and each request for it would stay registered until the app ends.
     */
    fun ask(profile: Int) {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        if (asked.add(profile) && !request(adapter, listener, profile)) asked.remove(profile)
    }

    private val listener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            proxies[profile] = proxy
            ready(profile, runCatching { proxy.connectedDevices.map { it.address } }.getOrDefault(emptyList()))
        }
        override fun onServiceDisconnected(profile: Int) {
            proxies.remove(profile)
            gone(profile)
        }
    }

    /** What Android gave for [profile]; null until it is ready, and where it is off. */
    operator fun get(profile: Int): BluetoothProfile? = proxies[profile]

    /** The profiles that have [address] connected now. */
    @SuppressLint("MissingPermission")
    fun connected(address: String): Set<Int> = try {
        val device = BluetoothAdapter.getDefaultAdapter()?.takeIf { it.isEnabled }?.getRemoteDevice(address.uppercase())
        if (device == null) emptySet()
        else ALL.filter { proxies[it]?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED }.toSet()
    } catch (e: Exception) {
        Log.w(TAG, "cannot read the phone's profiles: ${e.javaClass.simpleName}")
        emptySet()
    }

    companion object {
        private const val TAG = "MuseRoomsPhone"
        /** BluetoothProfile.A2DP_SINK and AVRCP_CONTROLLER, hidden in the public SDK. */
        const val A2DP_SINK = 11
        const val AVRCP_CONTROLLER = 12
        /** BluetoothProfile.HEADSET_CLIENT, hidden too: the Echo Show as the phone's hands-free. */
        const val HEADSET_CLIENT = 16
        private val ALL = listOf(A2DP_SINK, AVRCP_CONTROLLER, HEADSET_CLIENT)
    }
}
