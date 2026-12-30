package io.github.muserooms.ui.status

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import io.github.muserooms.music.CallVolume
import io.github.muserooms.phone.PhoneControls

/** The volume keys and changes of the volume from elsewhere, shown on [hud] without Android's panel. */
internal class VolumeKeys(private val context: Context, private val hud: VolumeHud, private val phone: PhoneControls) {
    private val changed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return
            // The call turning the music down or back up is not shown; a change from the phone is,
            // and Muse's voice follows it.
            if (CallVolume.selfChange()) return
            if (!CallVolume.ducked) CallVolume.syncVoice(context)
            show()
        }
    }

    fun listen() { context.registerReceiver(changed, IntentFilter("android.media.VOLUME_CHANGED_ACTION")) }

    fun stopListening() { runCatching { context.unregisterReceiver(changed) } }

    /** A volume key: [up] or down. */
    fun press(up: Boolean) {
        // On the phone the keys are the caller's volume.
        val onCall = phoneOnCall()
        onCall?.loudness?.step(up)
        // While a call has the music down, the key moves the level it comes back to.
        if (onCall == null && !CallVolume.step(context, up)) {
            context.getSystemService(AudioManager::class.java)?.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
            CallVolume.syncVoice(context)
        }
        show()
    }

    private fun show() {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        hud.show(phoneOnCall()?.loudness?.level ?: (CallVolume.musicIndex(audio).toFloat() / CallVolume.top(audio)))
    }

    private fun phoneOnCall() = phone.echo?.takeIf { it.talking }
}
