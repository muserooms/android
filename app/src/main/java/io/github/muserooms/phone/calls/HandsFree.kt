package io.github.muserooms.phone.calls

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import io.github.muserooms.phone.contacts.CallerNumber
import io.github.muserooms.phone.contacts.PhoneBook
import java.lang.reflect.InvocationTargetException

/** The phone's call as its hands-free device sees it. */
internal data class HandsFreeState(
    /** The phone is connected for calls, so they can be answered here. */
    val connected: Boolean = false,
    val ringing: Boolean = false,
    /** Answered, or made from the phone and picked up at the other end. Also while the phone has it on hold, with no other call. */
    val active: Boolean = false,
    /** The owner made a call and the other end has not picked up yet. */
    val dialing: Boolean = false,
    /** That call was made here, not on the phone. */
    val placedHere: Boolean = false,
    /** The call's sound is here and not on the phone. */
    val soundHere: Boolean = false,
    /** The call going on was made by the owner. */
    val outgoing: Boolean = false,
    /** The other end's number, as written for reading; empty when withheld or unavailable. */
    val number: String = "",
    /** The name the phone's contacts have for [number]; for the screen only. */
    val name: String = "",
) {
    val inCall: Boolean get() = ringing || dialing || active

    /** For the log, which must not hold anyone's number. */
    override fun toString() =
        "connected=$connected ringing=$ringing dialing=$dialing active=$active soundHere=$soundHere number=${if (number.isEmpty()) "no" else "yes"}"
}

/** The calls of the phone by their state, where one can wait or be on hold beside another. Pure. */
internal class CallsNow<T>(calls: List<T>, state: (T) -> Int) {
    private val by = calls.associateBy(state)
    /** Being made, or ringing at the other end. */
    val dialing: T? = by[HandsFree.DIALING] ?: by[HandsFree.ALERTING]
    val incoming: T? = by[HandsFree.INCOMING]
    /** One on hold goes on too, as long as there is no other: it is not over, and what the owner chose for it stays. */
    val active: T? = by[HandsFree.ACTIVE] ?: by[HandsFree.HELD].takeIf { dialing == null && incoming == null }
    /** The one the screen names. */
    val shown: T? = active ?: dialing ?: incoming
    /** Those that are not over. */
    val count = calls.count { state(it) != HandsFree.ENDED }
}

/**
 * The Echo Show as the phone's Bluetooth hands-free: answers and ends calls. Android 11 has all of it
 * (BluetoothHeadsetClient) but not in the public SDK; MuseRooms may call it as a system app.
 * Works on its own thread, as the Bluetooth service can take its time. [onChange] comes from there too.
 */
@SuppressLint("MissingPermission")
internal class HandsFree(
    private val context: Context,
    /** The address of the phone the owner set, or null. */
    private val chosen: () -> String?,
    private val onChange: (HandsFreeState) -> Unit,
) {
    private val worker by lazy { Handler(HandlerThread("hands-free").apply { start() }.looper) }
    private val book by lazy { PhoneBook(context, worker) { if (state.inCall && state.name.isEmpty()) look() } }
    private var client: BluetoothProfile? = null
    @Volatile private var state = HandsFreeState()
    /** A call was dialled here and has not ended yet. */
    private var placed = false
    /** Asks for the sound of a call dialled here, if the phone keeps it. */
    private val fetchSound = Runnable { if ((state.dialing || state.active) && !state.soundHere) moveHere() }

    /** The phone can be called through. */
    val connected: Boolean get() = state.connected
    /** A call rings, is being made or goes on. */
    val inCall: Boolean get() = state.inCall
    /** How many calls there are now, with those on hold or waiting. */
    @Volatile var count = 0
        private set
    /** Rings here and waits for an answer; no other call goes on. */
    val ringing: Boolean get() = state.ringing && !state.active && !state.dialing

    fun start() {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = look()
        }, IntentFilter().apply { CHANGES.forEach(::addAction) }, null, worker)
        adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) { worker.post { client = proxy; look() } }
            override fun onServiceDisconnected(profile: Int) { worker.post { client = null; look() } }
        }, HEADSET_CLIENT)
        book.start()
    }

    /** The owner set another phone. */
    fun chosenChanged() { worker.post { look() } }

    fun answer() = ask("answer") { hf, phone ->
        hf.javaClass.getMethod("acceptCall", BluetoothDevice::class.java, Int::class.javaPrimitiveType).invoke(hf, phone, 0)
    }

    fun decline() = ask("decline") { hf, phone -> hf.tell("rejectCall", phone) }

    /** Calls [digits]. The phone usually hands over the sound by itself; if not, it is asked for. */
    fun dial(digits: String) = ask("dial") { hf, phone ->
        // Only once it is made: [look] runs on this thread too, so it cannot see the call before this is set.
        placed = hf.javaClass.getMethod("dial", BluetoothDevice::class.java, String::class.java).invoke(hf, phone, digits) != null
        worker.removeCallbacks(fetchSound)
        if (placed) worker.postDelayed(fetchSound, SOUND_WAIT_MS)
        placed
    }

    /**
     * Ends the call the owner is in, and no other. Android asks the phone to end "the call", whichever is given,
     * so asking once for each took the one on hold or still ringing too.
     */
    fun hangUp() = ask("hang up") { hf, phone ->
        theOneToEnd(calls(hf, phone), ::stateOf)?.let { call ->
            hf.javaClass.getMethod("terminateCall", BluetoothDevice::class.java, call.javaClass).invoke(hf, phone, call)
        } ?: false
    }

    /** Moves the call's sound to the phone, or back here. */
    fun moveToPhone() = ask("move to the phone") { hf, phone ->
        // Where the owner wants it now.
        worker.removeCallbacks(fetchSound)
        hf.tell("disconnectAudio", phone)
    }
    fun moveHere() = ask("move here") { hf, phone -> hf.tell("connectAudio", phone) }

    private fun ask(what: String, step: (BluetoothProfile, BluetoothDevice) -> Any?) {
        worker.post {
            val hf = client
            val phone = hf?.connectedDevices?.let { theirs(it, chosen(), BluetoothDevice::getAddress) }
            if (hf == null || phone == null) { Log.w(TAG, "cannot $what: no phone"); return@post }
            runCatching { step(hf, phone) }
                .onSuccess { Log.i(TAG, "$what: ${if (it == false) "refused" else "asked"}") }
                .onFailure { Log.w(TAG, "cannot $what: ${reason(it)}") }
        }
    }

    /** Reads everything anew: the broadcasts only say that something changed. */
    private fun look() {
        val next = runCatching {
            val hf = client
            val phone = hf?.connectedDevices?.let { theirs(it, chosen(), BluetoothDevice::getAddress) }
            book.follow(phone)
            if (hf == null || phone == null) HandsFreeState().also { count = 0; placed = false } else {
                val calls = CallsNow(calls(hf, phone), ::stateOf)
                count = calls.count
                if (count == 0 && (state.dialing || state.active)) placed = false
                val number = calls.shown?.let(::numberOf).orEmpty()
                HandsFreeState(true, calls.incoming != null, calls.active != null, calls.dialing != null, placed, hf.tell("getAudioState", phone) == AUDIO_CONNECTED,
                    calls.active?.let { it.javaClass.getMethod("isOutgoing").invoke(it) } == true,
                    number, if (number == state.number && state.name.isNotEmpty()) state.name else book.nameOf(number))
            }
        }.getOrElse { Log.w(TAG, "cannot read the call: ${reason(it)}"); count = 0; HandsFreeState() }
        if (next == state) return
        state = next
        onChange(next)
    }

    private fun BluetoothProfile.tell(method: String, phone: BluetoothDevice): Any? =
        javaClass.getMethod(method, BluetoothDevice::class.java).invoke(this, phone)

    private fun calls(hf: BluetoothProfile, phone: BluetoothDevice): List<Any> =
        (hf.tell("getCurrentCalls", phone) as? List<*>).orEmpty().filterNotNull()

    private fun stateOf(call: Any) = call.javaClass.getMethod("getState").invoke(call) as Int

    private fun numberOf(call: Any) = CallerNumber.of(call.javaClass.getMethod("getNumber").invoke(call) as? String)

    private fun reason(e: Throwable) = ((e as? InvocationTargetException)?.targetException ?: e).javaClass.simpleName

    internal companion object {
        /** The call that goes on, else one being made: what the owner means by hanging up. */
        fun <T> theOneToEnd(calls: List<T>, state: (T) -> Int): T? =
            listOf(ACTIVE, DIALING, ALERTING).firstNotNullOfOrNull { wanted -> calls.firstOrNull { state(it) == wanted } }

        /**
         * The phone whose calls these are: the one the owner set, and no other, so nobody's phone is called from in its
         * place. Without one set, the first that is connected.
         */
        fun <T> theirs(connected: List<T>, chosen: String?, address: (T) -> String): T? =
            if (chosen == null) connected.firstOrNull() else connected.firstOrNull { address(it).equals(chosen, ignoreCase = true) }

        private const val TAG = "MuseRoomsCall"
        /** Hidden in the public SDK: BluetoothProfile.HEADSET_CLIENT, and names and values of BluetoothHeadsetClient. */
        private const val HEADSET_CLIENT = 16
        private const val AUDIO_CONNECTED = 2
        const val ACTIVE = 0
        const val HELD = 1
        const val DIALING = 2
        /** It rings at the other end. */
        const val ALERTING = 3
        const val INCOMING = 4
        const val ENDED = 7
        private const val SOUND_WAIT_MS = 2_000L
        private val CHANGES = listOf("AG_CALL_CHANGED", "AUDIO_STATE_CHANGED", "CONNECTION_STATE_CHANGED")
            .map { "android.bluetooth.headsetclient.profile.action.$it" }
    }
}
