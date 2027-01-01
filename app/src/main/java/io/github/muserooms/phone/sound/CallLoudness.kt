package io.github.muserooms.phone.sound

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import io.github.muserooms.audio.CallVolume

/**
 * How loud the caller is. The level is kept from call to call, apart from the music's; the first call starts as loud as Muse's
 * voice. The keys move it by the music's small steps. Android's Bluetooth sets the call volume to what the phone last had, at the
 * ring, just after the answer, and at times in the middle of a call, often close to nothing: the level here is put back each time.
 */
internal class CallLoudness(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = context.getSharedPreferences("phone_call_volume", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val settle = Runnable { CallVolume.syncVoice(context) }
    private var listening = false
    private var putBack = 0

    private val changed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_VOICE_CALL) return
            // A phone that insists must not be argued with for a whole call.
            if (!CallVolume.callerMoved(context) || putBack >= MOST_PUT_BACK) return
            putBack++
            main.removeCallbacks(settle)
            main.postDelayed(settle, PUT_BACK_MS)
        }
    }

    /** From 0 to 1. */
    val level: Float
        get() {
            return (CallVolume.callLevel ?: CallVolume.musicIndex(audio)).toFloat() / CallVolume.top(audio)
        }

    fun begin() {
        if (CallVolume.callLevel == null) set(prefs.getInt(KEY_LEVEL, CallVolume.musicIndex(audio)))
        settle.run()
        main.postDelayed(settle, AFTER_PHONE_MS)
        if (listening) return
        listening = true
        context.registerReceiver(changed, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
    }

    /** A volume key. */
    fun step(up: Boolean) {
        val now = CallVolume.callLevel ?: return
        set(now + if (up) 1 else -1)
        settle.run()
    }

    /** The call is over, answered or not: the volume is Muse's again. */
    fun end() {
        if (listening) context.unregisterReceiver(changed)
        listening = false
        main.removeCallbacks(settle)
        CallVolume.callLevel = null
        settle.run()
    }

    private fun set(level: Int) {
        val l = level.coerceIn(1, CallVolume.top(audio))
        putBack = 0
        CallVolume.callLevel = l
        prefs.edit().putInt(KEY_LEVEL, l).apply()
    }

    private companion object {
        const val KEY_LEVEL = "level"
        /** The phone's own volume came 0.3 s after the answer. */
        const val AFTER_PHONE_MS = 1_000L
        /** The phone may send several steps in a row. */
        const val PUT_BACK_MS = 300L
        const val MOST_PUT_BACK = 10
    }
}
