package io.github.muserooms.phone.nearby

import android.content.SharedPreferences
import android.util.Log
import io.github.muserooms.base.oneRound
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The one phone the owner set, whichever others are connected: whether it is here, whether talk needs it ([PhoneGate]),
 * and reaching out to it while it is away. The choice is kept over a restart.
 */
internal class ChosenPhone(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val prefs: () -> SharedPreferences?,
    private val radio: Radio,
    private val room: Room,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** The device's Bluetooth. */
    interface Radio {
        fun isConnected(address: String): Boolean
        /** Asks the phone to connect; false when that is not possible. */
        fun connect(address: String): Boolean
        /** Android lets only a privileged app ask a device to connect. */
        val mayConnect: Boolean
    }

    /** Those who go by the choice. */
    interface Room {
        /** The owner set another phone, or none. */
        fun chosenChanged()
        /** The set phone, and whether it is connected now. */
        fun follow(address: String?, connected: Boolean)
        /** The phone that talk needs has just gone. */
        fun wentAway()
    }

    private val gate = PhoneGate()
    private var reachJob: Job? = null

    val address: String? get() = synchronized(gate) { gate.address }
    val connected: Boolean get() = synchronized(gate) { gate.connected }
    /** The phone the owner set for talk is not connected. */
    val blocksTalk: Boolean get() = synchronized(gate) { gate.blocksTalk }

    /** What the owner chose before the restart. */
    fun restore() {
        val prefs = prefs()
        val address = prefs?.getString("phone_address", null)
        // Before the switch existed, setting a device turned the gate on.
        applyRequired(prefs?.getBoolean("phone_required", address != null) ?: false)
        apply(address, prefs?.getString("phone_name", null))
        applyAutoConnect(prefs?.getBoolean("phone_auto_connect", false) ?: false)
    }

    /** The switch: talk only while the set device is connected. */
    fun setRequired(on: Boolean) {
        prefs()?.edit()?.putBoolean("phone_required", on)?.apply()
        applyRequired(on)
    }

    private fun applyRequired(on: Boolean) {
        synchronized(gate) { gate.enabled = on }
        _state.update { it.copy(phoneRequired = on) }
    }

    /** Reach out to the set device while it is away. Works only for a system (privileged) install. */
    fun setAutoConnect(on: Boolean) {
        prefs()?.edit()?.putBoolean("phone_auto_connect", on)?.apply()
        applyAutoConnect(on)
    }

    private fun applyAutoConnect(on: Boolean) {
        synchronized(gate) { gate.autoConnect = on }
        _state.update { it.copy(phoneAutoConnect = on, phoneCanReach = radio.mayConnect) }
    }

    /** The device the switch waits for; null clears it. */
    fun choose(phone: BondedPhone?) {
        prefs()?.edit()?.apply {
            if (phone == null) remove("phone_address").remove("phone_name")
            else putString("phone_address", phone.address).putString("phone_name", phone.name)
        }?.apply()
        apply(phone?.address, phone?.name)
    }

    private fun apply(address: String?, name: String?) {
        val connected = address != null && radio.isConnected(address)
        synchronized(gate) { gate.choose(address, connected) }
        _state.update { it.copy(phoneName = if (address == null) "" else name ?: address, phoneConnected = connected) }
        room.chosenChanged()
        follow()
    }

    private fun follow() {
        val (address, connected) = synchronized(gate) { gate.address to gate.connected }
        room.follow(address, connected)
    }

    /** Any device connected or left; without an [address], Bluetooth itself went off. */
    fun onConnection(address: String?, connected: Boolean) {
        val away = synchronized(gate) {
            if (address == null) gate.onBluetoothOff() else gate.onConnection(address, connected)
        }
        _state.update { it.copy(phoneConnected = this.connected) }
        follow()
        if (away) {
            Log.i(TAG, "phone disconnected; talk is off until it connects again")
            room.wentAway()
        }
    }

    /**
     * With the owner's "connect automatically" on, the Echo Show asks the set device to connect every
     * so often while it is away. An iPhone that turns Bluetooth back on or comes home does not always
     * connect to the Echo Show by itself. Android allows this only for a privileged (system) install.
     */
    fun ensureReachLoop() {
        if (reachJob?.isActive == true) return
        reachJob = scope.launch {
            var lastTaken: Boolean? = null
            pause(REACH_FIRST_MS)
            while (isActive) {
                oneRound(TAG, "reaching out to the phone") {
                    val target = synchronized(gate) { gate.address?.takeIf { gate.autoConnect && !gate.connected } }
                    if (target != null) {
                        val taken = radio.connect(target)
                        if (taken != lastTaken) Log.i(TAG, "reaching out to the phone: ${if (taken) "asked" else "not possible"}")
                        lastTaken = taken
                    } else {
                        lastTaken = null
                    }
                }
                pause(REACH_EVERY_MS)
            }
        }
    }

    private companion object {
        const val TAG = "MuseRooms"
        const val REACH_FIRST_MS = 5_000L
        const val REACH_EVERY_MS = 30_000L
    }
}
