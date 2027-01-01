package io.github.muserooms.phone.nearby

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log

/** A device the owner can pick: bonded to the Echo Show. */
data class BondedPhone(val address: String, val name: String)

/**
 * Watches Bluetooth connections for [PhoneGate] and lists bonded devices.
 *
 * A device counts as connected only while its audio (A2DP), media control (AVRCP) or phone call (HFP)
 * profile is connected. All of them need the bond's key. A bare Bluetooth link (ACL) does not count: it comes up before
 * any authentication, so another device that copies the phone's address could raise it.
 */
internal class PhoneWatcher(
    private val context: Context,
    /** Asks Android for a profile; false when it has none. */
    request: (BluetoothAdapter, BluetoothProfile.ServiceListener, Int) -> Boolean = { adapter, listener, profile ->
        adapter.getProfileProxy(context, listener, profile)
    },
    private val onEvent: (address: String?, connected: Boolean) -> Unit,
) {
    private var registered = false
    private val connected = ConnectedProfiles()
    private val profiles = PhoneProfiles(request, ready = { profile, devices -> devices.forEach { update(it, profile, true) } },
        gone = { profile -> if (profile == PhoneProfiles.A2DP_SINK) bluetoothGone() })
    private val reach = PhoneReach(profiles)

    private fun update(address: String, profile: Int, up: Boolean) =
        onEvent(address.uppercase(), connected.update(address, profile, up))

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            @Suppress("DEPRECATION")
            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
            when (intent.action) {
                ACTION_SINK_STATE -> device?.let { update(it.address, PhoneProfiles.A2DP_SINK, state == BluetoothProfile.STATE_CONNECTED) }
                ACTION_AVRCP_STATE -> device?.let { update(it.address, PhoneProfiles.AVRCP_CONTROLLER, state == BluetoothProfile.STATE_CONNECTED) }
                ACTION_HFP_STATE -> device?.let { update(it.address, PhoneProfiles.HEADSET_CLIENT, state == BluetoothProfile.STATE_CONNECTED) }
                // One link of the phone went down. A BLE link (a notification reader, say) can drop
                // while music stays up over classic Bluetooth, so ask the profiles what is still up.
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> device?.let {
                    val key = it.address.uppercase()
                    onEvent(key, connected.replace(key, profiles.connected(key)))
                }
                BluetoothAdapter.ACTION_STATE_CHANGED ->
                    if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_OFF) {
                        connected.clear()
                        onEvent(null, false)
                    }
            }
        }
    }

    /**
     * The Bluetooth app stopped (it crashed or was restarted): its profiles dropped every connection,
     * and no disconnect broadcast says so. Without this the set phone would stay "connected" and
     * "Connect automatically" would never reach out again.
     */
    private fun bluetoothGone() {
        if (connected.clear()) onEvent(null, false)
    }

    fun start() {
        if (registered) return
        context.registerReceiver(receiver, IntentFilter().apply {
            addAction(ACTION_SINK_STATE)
            addAction(ACTION_AVRCP_STATE)
            addAction(ACTION_HFP_STATE)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        })
        registered = true
        profiles.askForAll()
    }

    @SuppressLint("MissingPermission")
    fun bonded(): List<BondedPhone> = try {
        BluetoothAdapter.getDefaultAdapter()?.bondedDevices.orEmpty()
            .map { BondedPhone(it.address, it.name?.takeIf(String::isNotBlank) ?: it.address) }
            .sortedBy { it.name.lowercase() }
    } catch (e: SecurityException) {
        Log.w(TAG, "cannot list bonded devices: ${e.javaClass.simpleName}")
        emptyList()
    }

    /**
     * Whether [address] has one of the profiles that count connected now. Broadcasts keep it
     * current after this; a profile that is not ready yet reports its devices when it is.
     */
    fun isConnected(address: String): Boolean = profiles.connected(address).isNotEmpty()

    /** Reaches out to the phone, see [PhoneReach.connect]. */
    fun connect(address: String): Boolean = reach.connect(address)

    private companion object {
        const val TAG = "MuseRoomsPhone"
        const val ACTION_SINK_STATE = "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED"
        const val ACTION_AVRCP_STATE = "android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED"
        const val ACTION_HFP_STATE = "android.bluetooth.headsetclient.profile.action.CONNECTION_STATE_CHANGED"
    }
}
