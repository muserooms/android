package io.github.muserooms.phone.nearby

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.util.Log
import java.lang.reflect.InvocationTargetException

/** Reaches out to the phone: an iPhone does not always come back to the Echo Show on its own. */
internal class PhoneReach(private val profiles: PhoneProfiles) {
    @Volatile private var lastFailure: String? = null
    /** Android refused the call itself (hidden API or permission); it will not change until a restart. */
    @Volatile private var refused = false

    /**
     * Asks for music (the A2DP sink profile) and, where HFP is on, phone calls (the HFP client profile), each by
     * its own connect(), which Android 11 keeps out of the public SDK. Not every enabled profile, as
     * Settings does: that would also join the phone's Bluetooth tethering (PAN), which then takes over
     * from Wi-Fi. Returns whether the music request was taken; the connection itself shows up later as
     * the profile's state change.
     */
    fun connect(address: String): Boolean {
        if (refused) return false
        profiles.ask(PhoneProfiles.A2DP_SINK)
        profiles.ask(PhoneProfiles.HEADSET_CLIENT)
        val music = profiles[PhoneProfiles.A2DP_SINK] ?: return false
        return try {
            val adapter = BluetoothAdapter.getDefaultAdapter()?.takeIf { it.isEnabled } ?: return false
            val device = adapter.getRemoteDevice(address.uppercase())
            val taken = ask(music, device)
            // Phone calls are extra: music works without them, so a refusal here changes nothing.
            profiles[PhoneProfiles.HEADSET_CLIENT]?.let { calls ->
                runCatching { ask(calls, device) }.onFailure { Log.w(TAG, "cannot ask for phone calls: ${it.javaClass.simpleName}") }
            }
            taken.also { lastFailure = null }
        } catch (e: Exception) {
            failed((e as? InvocationTargetException)?.targetException ?: e)
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun ask(profile: BluetoothProfile, device: BluetoothDevice): Boolean =
        profile.javaClass.getMethod("connect", BluetoothDevice::class.java).invoke(profile, device) == true

    private fun failed(cause: Throwable) {
        val why = "${cause.javaClass.simpleName}: ${cause.message}"
        // Every 30 s while the phone is away: say it once, not every time.
        if (why != lastFailure) Log.w(TAG, "cannot reach out to the phone: $why")
        lastFailure = why
        if (cause is NoSuchMethodException || cause is SecurityException) {
            refused = true
            Log.i(TAG, "reaching out needs a privileged install; the phone has to connect by itself")
        }
    }

    private companion object { const val TAG = "MuseRoomsPhone" }
}
