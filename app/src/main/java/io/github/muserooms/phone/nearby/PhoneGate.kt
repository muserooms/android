package io.github.muserooms.phone.nearby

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
