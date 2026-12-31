package io.github.muserooms.phone.nearby

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import io.github.muserooms.base.MainSteps
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How strong the set phone's signal is. The link that carries its sound and notices only says 0 for "good", so this
 * keeps a Bluetooth LE link of its own. An iPhone answers on LE only now and then, mostly while it is used; once made,
 * the link stays when the screen goes off.
 *
 * Until then it waits, which is easy on the radio but listens for only about 2% of the time and misses most of what the
 * phone sends. So once in a while, and when somebody [reach]es for the phone, it calls: it listens for half of the time,
 * for a few seconds.
 */
internal class PhoneSignal(
    private val radio: Radio,
    private val main: MainSteps,
    /** Whether the radio is needed for sound now: then it only waits. */
    private val busy: () -> Boolean,
    /** The LE link came up or went down; on the main thread. */
    private val onLink: () -> Unit = {},
) {
    interface Radio {
        /** Opens a link to [phone], by calling it or else by waiting for it; null when that is not possible now. */
        fun open(phone: String, call: Boolean, events: Events): Link?
    }

    interface Link {
        /** Asks how strong the signal is; false when that cannot be asked. */
        fun ask(): Boolean
        fun close()
    }

    /** What the radio tells of one link; from any thread. */
    interface Events {
        fun changed(up: Boolean, status: Int)
        fun strength(dbm: Int?)
    }

    private var address: String? = null
    private var link: Link? = null
    /** What is told about [link]; about an earlier one nothing counts. */
    private var events: Events? = null
    /** Whether the iPhone is on LE now. */
    @Volatile var up = false
        private set
    /** Whether [link] calls the phone, rather than waits for it. */
    private var calling = false
    private val reaches = mutableListOf<CompletableDeferred<Unit>>()
    private val asks = mutableListOf<CompletableDeferred<Int?>>()

    /** For the service's dumpsys. */
    fun dump(): String = "signal link " + when {
        up -> "up"
        link == null -> "idle"
        calling -> "calling the phone"
        else -> "waiting for the phone"
    }

    /** The set phone and whether it is connected now; from any thread. */
    fun follow(phone: String?, connected: Boolean) {
        main.post {
            val target = phone?.uppercase()?.takeIf { connected }
            if (target == address && (link != null || target == null)) return@post
            close()
            address = target
            open(call = !busy())
        }
    }

    /** Calls the phone now if there is no link, and waits a few seconds for it to answer. */
    suspend fun reach() {
        if (up) return
        val reached = CompletableDeferred<Unit>()
        main.post {
            when {
                up || address == null -> reached.complete(Unit)
                else -> { reaches.add(reached); if (!calling) { close(); open(call = true) } }
            }
        }
        try { withTimeoutOrNull(CALL_MS) { reached.await() } } finally { main.post { reaches.remove(reached) } }
    }

    /** In dBm, nearer is closer to 0; null while the phone does not answer on LE. */
    suspend fun read(): Int? {
        val asked = CompletableDeferred<Int?>()
        main.post {
            asks.add(asked)
            // One reading answers everyone who waits.
            if (!up || (asks.size == 1 && link?.ask() != true)) tell(null)
        }
        return try { withTimeoutOrNull(READ_WAIT_MS) { asked.await() } } finally { main.post { asks.remove(asked) } }
    }

    private fun tell(dbm: Int?) {
        asks.forEach { it.complete(dbm) }
        asks.clear()
    }

    private val reopen = Runnable { if (link == null) open(call = false) }
    /** From waiting to calling, and back. */
    private val turn = Runnable {
        if (up || link == null) return@Runnable
        val call = !calling && !busy()
        if (call == calling) { nextTurn(); return@Runnable }
        close()
        open(call)
    }

    private fun nextTurn() { main.after(if (calling) CALL_MS else REST_MS, turn) }

    private fun open(call: Boolean) {
        val phone = address ?: return
        calling = call
        val mine = Told()
        events = mine
        link = radio.open(phone, call, mine)
        if (link == null) main.after(REOPEN_MS, reopen) else nextTurn()
    }

    private fun close() {
        main.cancel(reopen)
        main.cancel(turn)
        calling = false
        up = false
        tell(null)
        events = null
        link?.close()
        link = null
    }

    private inner class Told : Events {
        override fun changed(up: Boolean, status: Int) = main.post {
            if (events !== this) return@post
            this@PhoneSignal.up = up
            Log.i(TAG, if (up) "signal link up" else "signal link down ($status)")
            if (up) {
                main.cancel(turn)
                reaches.forEach { it.complete(Unit) }
                reaches.clear()
            } else { close(); main.after(REOPEN_MS, reopen) }
            onLink()
        }

        override fun strength(dbm: Int?) = main.post { if (events === this) tell(dbm) }
    }

    private companion object {
        const val TAG = "MuseRoomsSignal"
        const val READ_WAIT_MS = 3_000L
        const val REOPEN_MS = 3_000L
        const val CALL_MS = 8_000L
        /** Between two calls. */
        const val REST_MS = 50_000L
    }
}

/** [PhoneSignal.Radio] on Android's Bluetooth LE. */
@SuppressLint("MissingPermission")
internal class LeRadio(private val context: Context) : PhoneSignal.Radio {
    override fun open(phone: String, call: Boolean, events: PhoneSignal.Events): PhoneSignal.Link? {
        val device = runCatching { BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(phone) }.getOrNull() ?: return null
        val gatt = device.connectGatt(context.applicationContext, !call, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) =
                events.changed(newState == BluetoothProfile.STATE_CONNECTED, status)
            override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) =
                events.strength(rssi.takeIf { status == BluetoothGatt.GATT_SUCCESS })
        }, BluetoothDevice.TRANSPORT_LE) ?: return null
        return object : PhoneSignal.Link {
            override fun ask() = gatt.readRemoteRssi()
            override fun close() { gatt.disconnect(); gatt.close() }
        }
    }
}
