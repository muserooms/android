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

/**
 * "Talk only while the device I set is connected": the owner sets one Bluetooth device and turns the
 * gate on; calls then start only while that device holds a Bluetooth connection to the Echo Show.
 * The gate is off when it is turned off or no device is set. The set device is kept while it is off.
 */
internal class PhoneGate {
    var address: String? = null
        private set
    var connected = false
        private set
    /** The owner's switch. Off keeps [address] so turning it on again needs no new choice. */
    var enabled = true
    /** The owner's "connect automatically": reach out to the set device while it is away. */
    var autoConnect = false

    /** True while the gate is on, a device is set and it is not connected. */
    val blocksTalk get() = enabled && address != null && !connected

    fun choose(address: String?, connectedNow: Boolean) {
        this.address = address?.uppercase()
        connected = address != null && connectedNow
    }

    /**
     * A connection change for [device]. Returns true when the set device has just gone away while the
     * gate is on, so a call in progress should end.
     */
    fun onConnection(device: String, isConnected: Boolean): Boolean {
        val chosen = address ?: return false
        if (!device.equals(chosen, ignoreCase = true) || connected == isConnected) return false
        connected = isConnected
        return enabled && !isConnected
    }

    /** Bluetooth itself turned off: nothing is connected. */
    fun onBluetoothOff(): Boolean {
        val wasConnected = address != null && connected
        connected = false
        return enabled && wasConnected
    }
}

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
    private val request: (BluetoothAdapter, BluetoothProfile.ServiceListener, Int) -> Boolean = { adapter, listener, profile ->
        adapter.getProfileProxy(context, listener, profile)
    },
    private val onEvent: (address: String?, connected: Boolean) -> Unit,
) {
    private var registered = false
    private val profiles = ConnectedProfiles()

    private fun update(address: String, profile: Int, connected: Boolean) =
        onEvent(address.uppercase(), profiles.update(address, profile, connected))

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            @Suppress("DEPRECATION")
            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            val state = intent.getIntExtra(android.bluetooth.BluetoothProfile.EXTRA_STATE, -1)
            when (intent.action) {
                ACTION_SINK_STATE -> device?.let { update(it.address, A2DP_SINK, state == android.bluetooth.BluetoothProfile.STATE_CONNECTED) }
                ACTION_AVRCP_STATE -> device?.let { update(it.address, AVRCP_CONTROLLER, state == android.bluetooth.BluetoothProfile.STATE_CONNECTED) }
                ACTION_HFP_STATE -> device?.let { update(it.address, HEADSET_CLIENT, state == android.bluetooth.BluetoothProfile.STATE_CONNECTED) }
                // One link of the phone went down. A BLE link (a notification reader, say) can drop
                // while music stays up over classic Bluetooth, so ask the profiles what is still up.
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> device?.let {
                    val key = it.address.uppercase()
                    onEvent(key, profiles.replace(key, connectedProfiles(key)))
                }
                BluetoothAdapter.ACTION_STATE_CHANGED ->
                    if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_OFF) {
                        profiles.clear()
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
        if (profiles.clear()) onEvent(null, false)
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
        ensureSink()
        ensureAvrcp()
        ensureHandsFree()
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
     * Whether [address] has its audio or media control profile connected now. Broadcasts keep it
     * current after this; a profile that is not ready yet reports its devices when it is.
     */
    @SuppressLint("MissingPermission")
    fun isConnected(address: String): Boolean = try {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val device = adapter?.takeIf { it.isEnabled }?.getRemoteDevice(address.uppercase())
        device != null && listOfNotNull(sink, avrcp, handsFree).any {
            it.getConnectionState(device) == android.bluetooth.BluetoothProfile.STATE_CONNECTED
        }
    } catch (e: Exception) {
        Log.w(TAG, "cannot read the phone's connection: ${e.javaClass.simpleName}")
        false
    }

    /** The profiles that report [address] connected now, read from the profile proxies. */
    @SuppressLint("MissingPermission")
    internal fun connectedProfiles(address: String): Set<Int> = try {
        val device = BluetoothAdapter.getDefaultAdapter()?.takeIf { it.isEnabled }?.getRemoteDevice(address)
        if (device == null) emptySet()
        else listOf(A2DP_SINK to sink, AVRCP_CONTROLLER to avrcp, HEADSET_CLIENT to handsFree)
            .filter { (_, proxy) -> proxy?.getConnectionState(device) == android.bluetooth.BluetoothProfile.STATE_CONNECTED }
            .map { it.first }.toSet()
    } catch (e: Exception) {
        Log.w(TAG, "cannot read the phone's profiles: ${e.javaClass.simpleName}")
        emptySet()
    }

    /** The profiles asked for. */
    private val asked = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    /**
     * Asks for [profile] once. Android connects it again by itself when Bluetooth restarts. One that is off, as HFP
     * is on LineageOS 18.1, never comes, and each request for it would stay registered until the app ends.
     */
    private fun ask(profile: Int, listener: android.bluetooth.BluetoothProfile.ServiceListener) {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        if (asked.add(profile) && !request(adapter, listener, profile)) asked.remove(profile)
    }

    @Volatile private var avrcp: android.bluetooth.BluetoothProfile? = null

    private fun ensureAvrcp() {
        ask(AVRCP_CONTROLLER, object : android.bluetooth.BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: android.bluetooth.BluetoothProfile) {
                avrcp = proxy
                reportConnected(proxy, AVRCP_CONTROLLER)
            }
            override fun onServiceDisconnected(profile: Int) { avrcp = null }
        })
    }

    /** A profile just became ready: report the devices it already has. */
    @SuppressLint("MissingPermission")
    private fun reportConnected(proxy: android.bluetooth.BluetoothProfile, profile: Int) {
        runCatching { proxy.connectedDevices }.getOrNull()?.forEach { update(it.address, profile, true) }
    }

    @Volatile private var sink: android.bluetooth.BluetoothProfile? = null
    @Volatile private var lastFailure: String? = null
    /** Android refused the call itself (hidden API or permission); it will not change until a restart. */
    @Volatile private var refused = false

    /** Ask for the A2DP sink profile once; [connect] uses it when it is ready. */
    private fun ensureSink() {
        ask(A2DP_SINK, object : android.bluetooth.BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: android.bluetooth.BluetoothProfile) {
                sink = proxy
                reportConnected(proxy, A2DP_SINK)
            }
            override fun onServiceDisconnected(profile: Int) { sink = null; bluetoothGone() }
        })
    }

    @Volatile private var handsFree: android.bluetooth.BluetoothProfile? = null

    /** Ask for the HFP client profile once. It never comes where HFP is off, as on LineageOS 18.1. */
    private fun ensureHandsFree() {
        ask(HEADSET_CLIENT, object : android.bluetooth.BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: android.bluetooth.BluetoothProfile) {
                handsFree = proxy
                reportConnected(proxy, HEADSET_CLIENT)
            }
            override fun onServiceDisconnected(profile: Int) { handsFree = null }
        })
    }

    /**
     * Reach out to the phone: an iPhone does not always come back to the Echo Show on its own. Asks for
     * music (the A2DP sink profile) and, where HFP is on, phone calls (the HFP client profile), each by
     * its own connect(), which Android 11 keeps out of the public SDK. Not every enabled profile, as
     * Settings does: that would also join the phone's Bluetooth tethering (PAN), which then takes over
     * from Wi-Fi. Returns whether the music request was taken; the connection itself shows up later as
     * the profile's state change.
     */
    @SuppressLint("MissingPermission")
    fun connect(address: String): Boolean {
        if (refused) return false
        ensureSink()
        ensureHandsFree()
        val proxy = sink ?: return false
        return try {
            val adapter = BluetoothAdapter.getDefaultAdapter()?.takeIf { it.isEnabled } ?: return false
            val device = adapter.getRemoteDevice(address.uppercase())
            val taken = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java).invoke(proxy, device) == true
            // Phone calls are extra: music works without them, so a refusal here changes nothing.
            handsFree?.let { hf ->
                runCatching { hf.javaClass.getMethod("connect", BluetoothDevice::class.java).invoke(hf, device) }
                    .onFailure { Log.w(TAG, "cannot ask for phone calls: ${it.javaClass.simpleName}") }
            }
            taken.also { lastFailure = null }
        } catch (e: Exception) {
            val cause = (e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
            val why = "${cause.javaClass.simpleName}: ${cause.message}"
            // Every 30 s while the phone is away: say it once, not every time.
            if (why != lastFailure) Log.w(TAG, "cannot reach out to the phone: $why")
            lastFailure = why
            if (cause is NoSuchMethodException || cause is SecurityException) {
                refused = true
                Log.i(TAG, "reaching out needs a privileged install; the phone has to connect by itself")
            }
            false
        }
    }

    private companion object {
        const val TAG = "MuseRoomsPhone"
        /** BluetoothProfile.A2DP_SINK and AVRCP_CONTROLLER, hidden in the public SDK. */
        const val A2DP_SINK = 11
        const val AVRCP_CONTROLLER = 12
        /** BluetoothProfile.HEADSET_CLIENT, hidden too: the Echo Show as the phone's hands-free. */
        const val HEADSET_CLIENT = 16
        const val ACTION_SINK_STATE = "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED"
        const val ACTION_AVRCP_STATE = "android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED"
        const val ACTION_HFP_STATE = "android.bluetooth.headsetclient.profile.action.CONNECTION_STATE_CHANGED"
    }
}
