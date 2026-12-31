package io.github.muserooms.music.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.SharedPreferences
import android.util.Log
import io.github.muserooms.base.MainSteps

/**
 * Connects the phone's music anew. After a phone call the iPhone can stop telling the track and whether it plays,
 * for good, though it still does as told: only a new connection brings that back. Phone calls have a connection of
 * their own, which stays. Everything runs on [main].
 */
internal class MusicLink(
    private val prefs: SharedPreferences,
    private val main: MainSteps,
    private val clock: () -> Long,
    private val sink: () -> Sink?,
) : MusicRenewal.Link {
    /** The connection that brings phones' music here (A2DP). */
    interface Sink {
        /** The address of the phone that is connected now. */
        fun phone(): String?
        /** One of [BluetoothProfile]'s states; null when it cannot be told. */
        fun state(phone: String): Int?
        fun connect(phone: String)
        fun disconnect(phone: String)
    }

    private var busy = false
    private var lastAt: Long? = null

    override val ready: Boolean get() = !busy && lastAt.let { it == null || clock() - it > AGAIN_MS }

    override fun renew(then: () -> Unit) {
        val music = sink()
        val phone = music?.phone()
        if (!ready || music == null || phone == null) return then()
        Log.i(TAG, "the phone no longer tells what it plays; connecting its music anew")
        prefs.edit().putString(KEY, phone).apply()
        music.disconnect(phone)
        // Android calls it disconnected at once, but ignores a connect until it really is.
        connect(music, phone, CLOSE_MS, then)
    }

    /** The app stopped between the two: the music must not stay disconnected. */
    fun recover() {
        val phone = prefs.getString(KEY, null) ?: return
        val music = sink() ?: return
        if (!busy) connect(music, phone, 0L) {}
    }

    private fun connect(music: Sink, phone: String, afterMs: Long, then: () -> Unit) {
        busy = true
        lastAt = clock()
        main.after(afterMs) { attempt(music, phone, TRIES, then) }
    }

    private fun attempt(music: Sink, phone: String, left: Int, then: () -> Unit) {
        val state = music.state(phone)
        if (state != BluetoothProfile.STATE_CONNECTED && left > 0) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) music.connect(phone)
            main.after(LOOK_MS) { attempt(music, phone, left - 1, then) }
            return
        }
        Log.i(TAG, if (left > 0) "music connected anew" else "the music did not connect again")
        prefs.edit().remove(KEY).apply()
        busy = false
        // The remote control comes up a moment after the sound.
        main.after(SETTLE_MS) { then() }
    }

    private companion object {
        const val TAG = "MuseRoomsMusic"
        const val KEY = "renewing"
        const val CLOSE_MS = 4_000L
        const val LOOK_MS = 3_000L
        const val TRIES = 10
        const val SETTLE_MS = 1_500L
        const val AGAIN_MS = 600_000L
    }
}

/** [MusicLink.Sink] on Android's profile. */
@SuppressLint("MissingPermission")
internal class BluetoothSink(private val profile: BluetoothProfile) : MusicLink.Sink {
    override fun phone() = runCatching { profile.connectedDevices.firstOrNull()?.address }.getOrNull()
    override fun state(phone: String) = runCatching { profile.getConnectionState(device(phone)) }.getOrNull()
    override fun connect(phone: String) = ask("connect", phone)
    override fun disconnect(phone: String) = ask("disconnect", phone)

    private fun device(address: String): BluetoothDevice = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address)

    /** Hidden in the public SDK. */
    private fun ask(what: String, phone: String) {
        runCatching { profile.javaClass.getMethod(what, BluetoothDevice::class.java).invoke(profile, device(phone)) }
            .onFailure { Log.w("MuseRoomsMusic", "cannot $what the music: ${(it.cause ?: it).javaClass.simpleName}") }
    }
}
