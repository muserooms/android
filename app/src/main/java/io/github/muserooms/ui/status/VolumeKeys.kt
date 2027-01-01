package io.github.muserooms.ui.status

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.phone.PhoneControls

/** The volume keys and changes of the volume from elsewhere, shown on [hud] without Android's panel. */
internal class VolumeKeys(private val context: Context, private val hud: VolumeHud, private val phone: PhoneControls, private val volume: CallVolume) {
    private val changed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return
            // The call turning the music down or back up is not shown; a change from the phone is,
            // and Muse's voice follows it.
            if (volume.selfChange()) return
            if (!volume.ducked) volume.syncVoice()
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
        if (onCall == null && !volume.step(up)) {
            context.getSystemService(AudioManager::class.java)?.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
            volume.syncVoice()
        }
        show()
    }

    private fun show() {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        hud.show(phoneOnCall()?.loudness?.level ?: (volume.musicIndex(audio).toFloat() / CallVolume.top(audio)))
    }

    private fun phoneOnCall() = phone.echo?.takeIf { it.talking }
}
